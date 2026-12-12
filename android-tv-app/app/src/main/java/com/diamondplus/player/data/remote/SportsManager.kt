package com.diamondplus.player.data.remote

import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.EpgProgramEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

enum class SportCategory(val labelEn: String, val labelFr: String) {
    FOOTBALL("Football", "Football"),
    NBA("NBA", "NBA"),
    TENNIS("Tennis", "Tennis"),
    COMBAT("Boxing & UFC", "Boxe & UFC")
}

data class SportsMatchItem(
    val id: String,
    val eventId: String,
    val sportCategory: SportCategory,
    val espnSportPath: String,
    val leagueName: String,
    val leagueSlug: String,
    val homeTeam: String,
    val homeShort: String,
    val homeLogoUrl: String,
    val homeScore: String,
    val homeRecord: String,
    val awayTeam: String,
    val awayShort: String,
    val awayLogoUrl: String,
    val awayScore: String,
    val awayRecord: String,
    val statusState: String, // "in", "pre", "post"
    val statusDetail: String,
    val startTimeUtcMs: Long,
    val venueName: String,
    val listedBroadcasters: List<String> = emptyList(),
    val keyHighlights: List<String> = emptyList()
) {
    val isLive: Boolean get() = statusState == "in"
    val isFinished: Boolean get() = statusState == "post"
}

data class SportsStatRow(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    val homeFraction: Float
)

data class SportsMatchDetail(
    val matchId: String,
    val venueFull: String = "",
    val broadcasters: List<String> = emptyList(),
    val eventsSummary: List<String> = emptyList(),
    val stats: List<SportsStatRow> = emptyList(),
    val extraNotes: List<String> = emptyList()
)

data class MatchedSportsChannel(
    val channel: ChannelEntity,
    val matchReason: String,
    val epgProgramTitle: String = "",
    val confidenceScore: Int = 0
)

private data class EspnFeedTarget(
    val sportCategory: SportCategory,
    val espnPath: String,
    val fallbackLeagueName: String,
    val leagueSlug: String
)

@Singleton
class SportsManager @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val feedTargets = listOf(
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/uefa.champions", "UEFA Champions League", "uefa.champions"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/eng.1", "Premier League", "eng.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/esp.1", "La Liga", "esp.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ita.1", "Serie A", "ita.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ger.1", "Bundesliga", "ger.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/fra.1", "Ligue 1", "fra.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/uefa.europa", "UEFA Europa League", "uefa.europa"),
        EspnFeedTarget(SportCategory.NBA, "basketball/nba", "NBA", "nba"),
        EspnFeedTarget(SportCategory.TENNIS, "tennis/atp", "ATP Tour", "atp"),
        EspnFeedTarget(SportCategory.TENNIS, "tennis/wta", "WTA Tour", "wta"),
        EspnFeedTarget(SportCategory.COMBAT, "mma/ufc", "UFC / MMA", "ufc")
    )

    suspend fun fetchLiveAndTodayMatches(): List<SportsMatchItem> = withContext(Dispatchers.IO) {
        val espnLists = coroutineScope {
            feedTargets.map { target ->
                async {
                    runCatching { fetchEspnScoreboard(target) }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }

        val boxingList = runCatching { fetchTheSportsDbBoxingToday() }.getOrDefault(emptyList())

        val combined = (espnLists.flatten() + boxingList)
            .distinctBy { it.id }
            .sortedWith(
                compareBy<SportsMatchItem>(
                    { when (it.statusState) { "in" -> 0; "pre" -> 1; else -> 2 } },
                    { it.startTimeUtcMs }
                )
            )
        combined
    }

    private fun fetchEspnScoreboard(target: EspnFeedTarget): List<SportsMatchItem> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/${target.espnPath}/scoreboard"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 DiamondPlus/2.6")
            .header("Accept", "application/json")
            .build()

        val bodyStr = okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (bodyStr.isBlank()) return emptyList()

        val root = JSONObject(bodyStr)
        val leaguesArr = root.optJSONArray("leagues")
        val leagueTitle = leaguesArr?.optJSONObject(0)?.optString("name")
            ?.takeIf { it.isNotBlank() } ?: target.fallbackLeagueName

        val events = root.optJSONArray("events") ?: return emptyList()
        val out = ArrayList<SportsMatchItem>(events.length())

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val eventId = ev.optString("id").ifBlank { "${target.leagueSlug}_$i" }
            val dateStr = ev.optString("date")
            val startMs = parseIsoDateUtcMs(dateStr)

            // Tennis events sometimes nest matches inside groupings[].competitions
            val groupings = ev.optJSONArray("groupings")
            if (groupings != null && groupings.length() > 0 && target.sportCategory == SportCategory.TENNIS) {
                for (g in 0 until groupings.length()) {
                    val grp = groupings.optJSONObject(g) ?: continue
                    val grpName = grp.optJSONObject("grouping")?.optString("displayName").orEmpty()
                    val comps = grp.optJSONArray("competitions") ?: continue
                    for (c in 0 until comps.length().coerceAtMost(12)) {
                        val comp = comps.optJSONObject(c) ?: continue
                        parseCompetitionToMatch(
                            comp = comp,
                            eventId = comp.optString("id").ifBlank { "${eventId}_$c" },
                            target = target,
                            leagueName = if (grpName.isNotBlank()) "$leagueTitle · $grpName" else leagueTitle,
                            fallbackDateMs = startMs
                        )?.let { out.add(it) }
                    }
                }
                continue
            }

            val competitions = ev.optJSONArray("competitions") ?: continue
            val comp = competitions.optJSONObject(0) ?: continue
            parseCompetitionToMatch(
                comp = comp,
                eventId = eventId,
                target = target,
                leagueName = leagueTitle,
                fallbackDateMs = startMs
            )?.let { out.add(it) }
        }
        return out
    }

    private fun parseCompetitionToMatch(
        comp: JSONObject,
        eventId: String,
        target: EspnFeedTarget,
        leagueName: String,
        fallbackDateMs: Long
    ): SportsMatchItem? {
        val competitors = comp.optJSONArray("competitors") ?: return null
        if (competitors.length() < 2) return null

        var homeObj = competitors.optJSONObject(0) ?: return null
        var awayObj = competitors.optJSONObject(1) ?: return null
        for (k in 0 until competitors.length()) {
            val item = competitors.optJSONObject(k) ?: continue
            when (item.optString("homeAway").lowercase()) {
                "home" -> homeObj = item
                "away" -> awayObj = item
            }
        }
        if (homeObj === awayObj && competitors.length() >= 2) {
            homeObj = competitors.optJSONObject(0) ?: return null
            awayObj = competitors.optJSONObject(1) ?: return null
        }

        val (homeName, homeShort, homeLogo) = extractCompetitorInfo(homeObj)
        val (awayName, awayShort, awayLogo) = extractCompetitorInfo(awayObj)
        if (homeName.isBlank() || awayName.isBlank()) return null

        val homeScore = extractCompetitorScore(homeObj)
        val awayScore = extractCompetitorScore(awayObj)
        val homeRecord = extractRecord(homeObj)
        val awayRecord = extractRecord(awayObj)

        val statusObj = comp.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val state = statusType?.optString("state")?.lowercase()?.takeIf { it in listOf("in", "pre", "post") } ?: "pre"
        val startMs = parseIsoDateUtcMs(comp.optString("date")).takeIf { it > 0L } ?: fallbackDateMs
        val shortDetail = statusType?.optString("shortDetail")?.takeIf { it.isNotBlank() }
            ?: statusType?.optString("description")?.takeIf { it.isNotBlank() }
            ?: formatLocalTimeLabel(startMs)

        val venueName = comp.optJSONObject("venue")?.let { v ->
            val full = v.optString("fullName")
            val city = v.optJSONObject("address")?.optString("city").orEmpty()
            listOf(full, city).filter { it.isNotBlank() }.joinToString(", ")
        }.orEmpty()

        val broadcasters = extractBroadcasters(comp)
        val highlights = extractInlineHighlights(comp, homeShort, awayShort)

        return SportsMatchItem(
            id = "${target.espnPath}:$eventId",
            eventId = eventId,
            sportCategory = target.sportCategory,
            espnSportPath = target.espnPath,
            leagueName = leagueName,
            leagueSlug = target.leagueSlug,
            homeTeam = homeName,
            homeShort = homeShort,
            homeLogoUrl = homeLogo,
            homeScore = homeScore,
            homeRecord = homeRecord,
            awayTeam = awayName,
            awayShort = awayShort,
            awayLogoUrl = awayLogo,
            awayScore = awayScore,
            awayRecord = awayRecord,
            statusState = state,
            statusDetail = shortDetail,
            startTimeUtcMs = startMs,
            venueName = venueName,
            listedBroadcasters = broadcasters,
            keyHighlights = highlights
        )
    }

    private fun fetchTheSportsDbBoxingToday(): List<SportsMatchItem> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val today = fmt.format(Date())
        val urls = listOf(
            "https://www.thesportsdb.com/api/v1/json/3/eventsday.php?d=$today&s=Fighting",
            "https://www.thesportsdb.com/api/v1/json/3/eventsday.php?d=$today&s=Boxing"
        )
        val out = ArrayList<SportsMatchItem>()
        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 DiamondPlus/2.6")
                .build()
            val body = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (body.isBlank()) continue
            val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val arr = root.optJSONArray("events") ?: continue
            for (i in 0 until arr.length()) {
                val ev = arr.optJSONObject(i) ?: continue
                val strEvent = ev.optString("strEvent")
                val idEvent = ev.optString("idEvent").ifBlank { "tsdb_$i" }
                val home = ev.optString("strHomeTeam").takeIf { it.isNotBlank() }
                    ?: strEvent.split(" vs ", " v ", ignoreCase = true).getOrNull(0)?.trim().orEmpty()
                val away = ev.optString("strAwayTeam").takeIf { it.isNotBlank() }
                    ?: strEvent.split(" vs ", " v ", ignoreCase = true).getOrNull(1)?.trim().orEmpty()
                if (home.isBlank() || away.isBlank()) continue

                val hScore = ev.optString("intHomeScore").takeIf { it != "null" && it.isNotBlank() } ?: "-"
                val aScore = ev.optString("intAwayScore").takeIf { it != "null" && it.isNotBlank() } ?: "-"
                val statusRaw = ev.optString("strStatus").lowercase()
                val state = when {
                    statusRaw.contains("live") || statusRaw.contains("in progress") -> "in"
                    statusRaw.contains("ft") || statusRaw.contains("finished") || (hScore != "-" && aScore != "-") -> "post"
                    else -> "pre"
                }
                val timeStr = ev.optString("strTime").take(5).ifBlank { "Main Card" }
                val league = ev.optString("strLeague").ifBlank { "Boxing / Combat" }
                val venue = ev.optString("strVenue").orEmpty()
                val tvStation = ev.optString("strTVStation").takeIf { it != "null" && it.isNotBlank() }

                out.add(
                    SportsMatchItem(
                        id = "tsdb:$idEvent",
                        eventId = idEvent,
                        sportCategory = SportCategory.COMBAT,
                        espnSportPath = "",
                        leagueName = league,
                        leagueSlug = "boxing",
                        homeTeam = home,
                        homeShort = home.take(10),
                        homeLogoUrl = ev.optString("strHomeTeamBadge").takeIf { it.startsWith("http") }.orEmpty(),
                        homeScore = hScore,
                        homeRecord = "",
                        awayTeam = away,
                        awayShort = away.take(10),
                        awayLogoUrl = ev.optString("strAwayTeamBadge").takeIf { it.startsWith("http") }.orEmpty(),
                        awayScore = aScore,
                        awayRecord = "",
                        statusState = state,
                        statusDetail = ev.optString("strStatus").takeIf { it.isNotBlank() && it != "null" } ?: timeStr,
                        startTimeUtcMs = System.currentTimeMillis(),
                        venueName = venue,
                        listedBroadcasters = listOfNotNull(tvStation)
                    )
                )
            }
        }
        return out
    }

    suspend fun fetchMatchDetail(match: SportsMatchItem): SportsMatchDetail = withContext(Dispatchers.IO) {
        if (match.espnSportPath.isBlank()) {
            return@withContext SportsMatchDetail(
                matchId = match.id,
                venueFull = match.venueName,
                broadcasters = match.listedBroadcasters,
                eventsSummary = match.keyHighlights
            )
        }
        val url = "https://site.api.espn.com/apis/site/v2/sports/${match.espnSportPath}/summary?event=${match.eventId}"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 DiamondPlus/2.6")
            .header("Accept", "application/json")
            .build()

        val body = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")

        if (body.isBlank()) {
            return@withContext SportsMatchDetail(
                matchId = match.id,
                venueFull = match.venueName,
                broadcasters = match.listedBroadcasters,
                eventsSummary = match.keyHighlights
            )
        }

        runCatching {
            val root = JSONObject(body)
            val broadcasters = ArrayList<String>(match.listedBroadcasters)
            val headerComp = root.optJSONObject("header")
                ?.optJSONArray("competitions")
                ?.optJSONObject(0)
            if (headerComp != null) {
                broadcasters.addAll(extractBroadcasters(headerComp))
            }

            val venue = root.optJSONObject("gameInfo")?.optJSONObject("venue")?.let { v ->
                val full = v.optString("fullName")
                val city = v.optJSONObject("address")?.optString("city").orEmpty()
                listOf(full, city).filter { it.isNotBlank() }.joinToString(", ")
            }.orEmpty().ifBlank { match.venueName }

            val eventsSummary = ArrayList<String>(match.keyHighlights)
            val scoringPlays = root.optJSONArray("scoringPlays")
            if (scoringPlays != null) {
                for (i in 0 until scoringPlays.length().coerceAtMost(10)) {
                    val sp = scoringPlays.optJSONObject(i) ?: continue
                    val clock = sp.optJSONObject("clock")?.optString("displayValue").orEmpty()
                    val text = sp.optString("text").ifBlank { sp.optString("shortText") }
                    if (text.isNotBlank()) {
                        eventsSummary.add(if (clock.isNotBlank()) "$clock · $text" else text)
                    }
                }
            }
            val keyEvents = root.optJSONArray("keyEvents")
            if (keyEvents != null && eventsSummary.isEmpty()) {
                for (i in 0 until keyEvents.length().coerceAtMost(10)) {
                    val ke = keyEvents.optJSONObject(i) ?: continue
                    val clock = ke.optJSONObject("clock")?.optString("displayValue").orEmpty()
                    val text = ke.optString("text").ifBlank { ke.optString("shortText") }
                    if (text.isNotBlank()) {
                        eventsSummary.add(if (clock.isNotBlank()) "$clock · $text" else text)
                    }
                }
            }

            // Boxscore team stats
            val stats = ArrayList<SportsStatRow>()
            val teamsArr = root.optJSONObject("boxscore")?.optJSONArray("teams")
            if (teamsArr != null && teamsArr.length() >= 2) {
                val t0 = teamsArr.optJSONObject(0)
                val t1 = teamsArr.optJSONObject(1)
                val t0IsHome = t0?.optString("homeAway")?.equals("home", ignoreCase = true) == true
                val homeStatsArr = (if (t0IsHome) t0 else t1)?.optJSONArray("statistics")
                val awayStatsArr = (if (t0IsHome) t1 else t0)?.optJSONArray("statistics")

                if (homeStatsArr != null && awayStatsArr != null) {
                    val awayMap = HashMap<String, String>()
                    for (j in 0 until awayStatsArr.length()) {
                        val st = awayStatsArr.optJSONObject(j) ?: continue
                        val lbl = st.optString("label").ifBlank { st.optString("name") }
                        val valStr = st.optString("displayValue")
                        if (lbl.isNotBlank() && valStr.isNotBlank()) {
                            awayMap[lbl] = valStr
                        }
                    }
                    for (j in 0 until homeStatsArr.length().coerceAtMost(14)) {
                        val st = homeStatsArr.optJSONObject(j) ?: continue
                        val lbl = st.optString("label").ifBlank { st.optString("name") }
                        val hVal = st.optString("displayValue")
                        val aVal = awayMap[lbl] ?: continue
                        if (lbl.isBlank() || hVal.isBlank()) continue
                        val hNum = hVal.replace("%", "").toFloatOrNull() ?: 0f
                        val aNum = aVal.replace("%", "").toFloatOrNull() ?: 0f
                        val sum = hNum + aNum
                        val frac = if (sum > 0f) (hNum / sum).coerceIn(0.05f, 0.95f) else 0.5f
                        stats.add(
                            SportsStatRow(
                                label = lbl,
                                homeValue = hVal,
                                awayValue = aVal,
                                homeFraction = frac
                            )
                        )
                    }
                }
            }

            // Standings / records / notes
            val extraNotes = ArrayList<String>()
            val h2h = root.optJSONArray("headToHeadGames")
            if (h2h != null) {
                for (i in 0 until h2h.length().coerceAtMost(4)) {
                    val g = h2h.optJSONObject(i) ?: continue
                    val summary = g.optString("summary").ifBlank { g.optString("name") }
                    if (summary.isNotBlank()) extraNotes.add(summary)
                }
            }

            SportsMatchDetail(
                matchId = match.id,
                venueFull = venue,
                broadcasters = broadcasters.distinct(),
                eventsSummary = eventsSummary.distinct(),
                stats = stats,
                extraNotes = extraNotes
            )
        }.getOrElse {
            SportsMatchDetail(
                matchId = match.id,
                venueFull = match.venueName,
                broadcasters = match.listedBroadcasters,
                eventsSummary = match.keyHighlights
            )
        }
    }

    /**
     * Scans all Live TV channels in the user's loaded IPTV playlist and their EPG programs
     * to surface every channel broadcasting (or likely broadcasting) the selected match.
     */
    suspend fun findMatchingChannelsForMatch(
        match: SportsMatchItem,
        detail: SportsMatchDetail?,
        allChannels: List<ChannelEntity>,
        categories: List<CategoryEntity>,
        epgPrograms: List<EpgProgramEntity>
    ): List<MatchedSportsChannel> = withContext(Dispatchers.Default) {
        if (allChannels.isEmpty()) return@withContext emptyList()

        val catNameById = categories.associate { it.id to normalizeText(it.name) }
        val teamTokensA = buildTeamTokens(match.homeTeam, match.homeShort)
        val teamTokensB = buildTeamTokens(match.awayTeam, match.awayShort)

        val officialBroadcasters = ((detail?.broadcasters.orEmpty() + match.listedBroadcasters)
            .map { normalizeText(it) }
            .filter { it.length >= 3 })
            .distinct()

        val leagueBroadcasters = leagueDefaultBroadcasters(match.sportCategory, match.leagueSlug)
        val sportKeywords = categoryKeywords(match.sportCategory)

        // Group Room EPG titles by channelId (or epgChannelId) for fast lookup
        val nowMs = System.currentTimeMillis()
        val epgByChannel = HashMap<String, String>()
        for (epg in epgPrograms) {
            val isRelevantTime = epg.endUtcMillis >= nowMs - 3600_000L && epg.startUtcMillis <= nowMs + 6 * 3600_000L
            if (!isRelevantTime) continue
            val existing = epgByChannel[epg.channelId]
            val combined = if (existing == null) epg.title else "$existing | ${epg.title}"
            epgByChannel[epg.channelId] = combined
        }

        val scored = ArrayList<MatchedSportsChannel>()

        for (ch in allChannels) {
            val normChannel = normalizeChannelName(ch.name)
            val normCategory = catNameById[ch.categoryId].orEmpty()
            val liveEpgRaw = listOfNotNull(
                ch.currentProgramTitle.takeIf { it.isNotBlank() },
                ch.nextProgramTitle.takeIf { it.isNotBlank() },
                epgByChannel[ch.id],
                epgByChannel[ch.epgChannelId]
            ).distinct().joinToString(" · ")
            val normEpg = normalizeText(liveEpgRaw)

            var score = 0
            var reason = ""

            // 1. Direct EPG program title match (highest accuracy)
            val epgMatchesA = normEpg.isNotBlank() && teamTokensA.any { it in normEpg }
            val epgMatchesB = normEpg.isNotBlank() && teamTokensB.any { it in normEpg }
            if (epgMatchesA && epgMatchesB) {
                score += 140
                reason = "EPG Direct"
            } else if (epgMatchesA || epgMatchesB) {
                score += 95
                reason = "EPG Live"
            }

            // 2. Channel name directly mentions team/event (common on PPV/Club TV/Special Event streams)
            val chMatchesA = teamTokensA.any { it.length >= 4 && it in normChannel }
            val chMatchesB = teamTokensB.any { it.length >= 4 && it in normChannel }
            if (chMatchesA || chMatchesB) {
                score += 90
                if (reason.isEmpty()) reason = "Event Channel"
            }

            // 3. Official broadcaster listed for this match
            val matchedOfficial = officialBroadcasters.firstOrNull { b ->
                val cleanB = cleanBroadcasterToken(b)
                cleanB.length >= 3 && (cleanB in normChannel || matchesBroadcasterAlias(cleanB, normChannel))
            }
            if (matchedOfficial != null) {
                score += 75
                if (reason.isEmpty()) reason = "Listed Broadcaster"
            }

            // 4. Known League / Sport broadcasters in playlist
            val isSportCategoryGroup = sportKeywords.any { it in normCategory } ||
                "sport" in normCategory || "ppv" in normCategory || "foot" in normCategory || "bein" in normCategory
            val matchedLeagueBroadcaster = leagueBroadcasters.firstOrNull { it in normChannel }
            if (matchedLeagueBroadcaster != null) {
                score += if (isSportCategoryGroup) 62 else 46
                if (reason.isEmpty()) reason = "Sports Broadcaster"
            }

            // 5. Fallback: strong sport-specific channels (e.g. "NBA", "UFC", "BOXING", "TENNIS")
            val sportSpecificInName = when (match.sportCategory) {
                SportCategory.NBA -> "nba" in normChannel || "basket" in normChannel
                SportCategory.TENNIS -> "tennis" in normChannel || "eurosport" in normChannel || "bein" in normChannel
                SportCategory.COMBAT -> "ufc" in normChannel || "box" in normChannel || "fight" in normChannel || "dazn" in normChannel || "ppv" in normChannel || "rmc" in normChannel
                SportCategory.FOOTBALL -> false
            }
            if (sportSpecificInName) {
                score += 48
                if (reason.isEmpty()) reason = "Sports Channel"
            }

            if (score >= 45) {
                // Quality bonus so 4K / FHD / HD float near top within same confidence tier
                val rawUpper = ch.name.uppercase()
                val qualityBonus = when {
                    "4K" in rawUpper || "UHD" in rawUpper -> 6
                    "FHD" in rawUpper || "1080" in rawUpper -> 4
                    "HD" in rawUpper -> 2
                    else -> 0
                }
                scored.add(
                    MatchedSportsChannel(
                        channel = ch,
                        matchReason = reason,
                        epgProgramTitle = liveEpgRaw.take(90),
                        confidenceScore = score + qualityBonus
                    )
                )
            }
        }

        scored
            .distinctBy { it.channel.id }
            .sortedByDescending { it.confidenceScore }
            .take(40)
    }

    private fun extractCompetitorInfo(comp: JSONObject): Triple<String, String, String> {
        val teamObj = comp.optJSONObject("team")
        val athleteObj = comp.optJSONObject("athlete")
        val fullName = teamObj?.optString("displayName")?.takeIf { it.isNotBlank() }
            ?: teamObj?.optString("name")?.takeIf { it.isNotBlank() }
            ?: athleteObj?.optString("displayName")?.takeIf { it.isNotBlank() }
            ?: comp.optString("displayName").orEmpty()
        val shortName = teamObj?.optString("shortDisplayName")?.takeIf { it.isNotBlank() }
            ?: teamObj?.optString("abbreviation")?.takeIf { it.isNotBlank() }
            ?: athleteObj?.optString("shortName")?.takeIf { it.isNotBlank() }
            ?: fullName
        val logo = teamObj?.optString("logo")?.takeIf { it.startsWith("http") }
            ?: athleteObj?.optJSONObject("flag")?.optString("href")?.takeIf { it.startsWith("http") }
            ?: ""
        return Triple(fullName, shortName, logo)
    }

    private fun extractCompetitorScore(comp: JSONObject): String {
        val raw = comp.opt("score") ?: return ""
        return when (raw) {
            is String -> raw.takeIf { it.isNotBlank() && it != "null" } ?: ""
            is Number -> raw.toString()
            is JSONObject -> raw.optString("displayValue").ifBlank { raw.optString("value") }
            else -> ""
        }
    }

    private fun extractRecord(comp: JSONObject): String {
        val records = comp.optJSONArray("records") ?: return ""
        return records.optJSONObject(0)?.optString("summary").orEmpty()
    }

    private fun extractBroadcasters(comp: JSONObject): List<String> {
        val set = LinkedHashSet<String>()
        val broadcasts = comp.optJSONArray("broadcasts")
        if (broadcasts != null) {
            for (i in 0 until broadcasts.length()) {
                val b = broadcasts.optJSONObject(i) ?: continue
                val names = b.optJSONArray("names")
                if (names != null) {
                    for (j in 0 until names.length()) {
                        val n = names.optString(j).trim()
                        if (n.isNotBlank()) set.add(n)
                    }
                }
                b.optJSONObject("media")?.optString("shortName")?.trim()?.takeIf { it.isNotBlank() }?.let { set.add(it) }
            }
        }
        val geoBroadcasts = comp.optJSONArray("geoBroadcasts")
        if (geoBroadcasts != null) {
            for (i in 0 until geoBroadcasts.length()) {
                val gb = geoBroadcasts.optJSONObject(i) ?: continue
                gb.optJSONObject("media")?.optString("shortName")?.trim()?.takeIf { it.isNotBlank() }?.let { set.add(it) }
                gb.optJSONObject("media")?.optString("name")?.trim()?.takeIf { it.isNotBlank() }?.let { set.add(it) }
            }
        }
        return set.toList()
    }

    private fun extractInlineHighlights(comp: JSONObject, homeShort: String, awayShort: String): List<String> {
        val details = comp.optJSONArray("details") ?: return emptyList()
        val list = ArrayList<String>()
        for (i in 0 until details.length().coerceAtMost(6)) {
            val d = details.optJSONObject(i) ?: continue
            val clock = d.optJSONObject("clock")?.optString("displayValue").orEmpty()
            val athletes = d.optJSONArray("athletesInvolved")
            val player = athletes?.optJSONObject(0)?.optString("shortName").orEmpty()
            val typeTxt = d.optJSONObject("type")?.optString("text").orEmpty()
            val icon = when {
                d.optBoolean("scoringPlay") -> "Goal"
                d.optBoolean("redCard") -> "Red Card"
                else -> typeTxt
            }
            val line = listOf(player, clock, icon).filter { it.isNotBlank() }.joinToString(" ")
            if (line.isNotBlank()) list.add(line)
        }
        return list
    }

    private fun parseIsoDateUtcMs(iso: String): Long {
        if (iso.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssX"
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(iso)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun formatLocalTimeLabel(utcMs: Long): String {
        if (utcMs <= 0L) return "Today"
        return runCatching {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(utcMs))
        }.getOrDefault("Today")
    }

    private fun normalizeText(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9+\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeChannelName(name: String): String {
        return normalizeText(name)
            .replace(Regex("\\b(4k|uhd|fhd|hd|sd|hevc|h265|raw|vip|backup)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun buildTeamTokens(full: String, short: String): List<String> {
        val set = LinkedHashSet<String>()
        val nFull = normalizeText(full)
        val nShort = normalizeText(short)
        if (nFull.length >= 3) set.add(nFull)
        if (nShort.length >= 3) set.add(nShort)

        val noiseWords = setOf("fc", "cf", "sc", "ac", "as", "rc", "cd", "ud", "club", "team", "united", "city", "real", "inter", "athletic", "sporting", "saint", "st")
        nFull.split(' ')
            .filter { it.length >= 4 && it !in noiseWords }
            .forEach { set.add(it) }

        // Common team aliases in international EPGs
        if ("manchester city" in nFull) set.addAll(listOf("man city", "mancity"))
        if ("manchester united" in nFull) set.addAll(listOf("man united", "man utd"))
        if ("paris saint" in nFull || "psg" in nShort) set.addAll(listOf("psg", "paris"))
        if ("barcelona" in nFull) set.addAll(listOf("barca", "barcelona"))
        if ("bayern" in nFull) set.addAll(listOf("bayern", "munich"))
        if ("atletico" in nFull) set.add("atletico")
        return set.toList()
    }

    private fun cleanBroadcasterToken(token: String): String {
        return token
            .replace("network", "")
            .replace("channel", "")
            .replace("streaming", "")
            .replace("app", "")
            .trim()
    }

    private fun matchesBroadcasterAlias(broadcaster: String, channelName: String): Boolean {
        return when {
            "sky" in broadcaster && "sky sport" in channelName -> true
            "bein" in broadcaster && "bein" in channelName -> true
            "canal" in broadcaster && "canal" in channelName -> true
            "tnt" in broadcaster && ("tnt" in channelName || "bt sport" in channelName) -> true
            "dazn" in broadcaster && "dazn" in channelName -> true
            "espn" in broadcaster && "espn" in channelName -> true
            "rmc" in broadcaster && "rmc" in channelName -> true
            "movistar" in broadcaster && ("movistar" in channelName || "m+" in channelName || "laliga" in channelName) -> true
            "peacock" in broadcaster && ("sky sport" in channelName || "usa" in channelName || "nbc" in channelName) -> true
            "paramount" in broadcaster && ("bein" in channelName || "tnt" in channelName || "cbs" in channelName) -> true
            else -> false
        }
    }

    private fun leagueDefaultBroadcasters(cat: SportCategory, slug: String): List<String> = when (cat) {
        SportCategory.FOOTBALL -> when (slug) {
            "eng.1" -> listOf("sky sport", "premier league", "tnt sport", "canal+", "canal+ foot", "bein sport", "usa network", "supersport", "optus", "dazn", "setanta", "ssc")
            "esp.1" -> listOf("bein sport", "dazn", "laliga", "movistar", "espn", "premier sports", "canal+")
            "ita.1" -> listOf("dazn", "sky sport", "bein sport", "tnt sport", "paramount", "arena sport")
            "ger.1" -> listOf("sky sport", "dazn", "bein sport", "espn", "sat 1")
            "fra.1" -> listOf("dazn", "bein sport", "ligue 1", "canal+")
            "uefa.champions", "uefa.europa" -> listOf("bein sport", "canal+", "tnt sport", "rmc sport", "movistar", "dazn", "sky sport", "rte", "virgin")
            else -> listOf("bein sport", "sky sport", "canal+", "dazn", "tnt sport", "espn", "eurosport", "ssc")
        }
        SportCategory.NBA -> listOf("nba tv", "espn", "tnt", "bein sport", "sky sports nba", "movistar", "dazn", "abc")
        SportCategory.TENNIS -> listOf("eurosport", "tennis", "sky sports tennis", "bein sport", "espn", "movistar")
        SportCategory.COMBAT -> listOf("dazn", "ufc", "ppv", "rmc sport", "tnt sport", "espn", "sky sports", "bein sport", "box")
    }

    private fun categoryKeywords(cat: SportCategory): List<String> = when (cat) {
        SportCategory.FOOTBALL -> listOf("sport", "foot", "soccer", "bein", "premier", "champions", "liga")
        SportCategory.NBA -> listOf("sport", "nba", "basket", "bein", "espn")
        SportCategory.TENNIS -> listOf("sport", "tennis", "eurosport", "bein")
        SportCategory.COMBAT -> listOf("sport", "ufc", "mma", "box", "fight", "ppv", "dazn")
    }
}
