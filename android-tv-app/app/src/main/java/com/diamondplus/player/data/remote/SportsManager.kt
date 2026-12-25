package com.diamondplus.player.data.remote

import android.util.Base64
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.EpgProgramEntity
import com.diamondplus.player.data.local.SavedFavoriteClub
import com.diamondplus.player.data.local.SavedPlaylistConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class SportCategory(val labelEn: String, val labelFr: String) {
    FOOTBALL("Football", "Football"),
    NBA("NBA", "NBA"),
    TENNIS("Tennis", "Tennis"),
    COMBAT("Boxing & UFC", "Boxe & UFC"),
    US_PRO("NFL & NHL", "NFL & NHL")
}

enum class AudioLanguagePriority(
    val rank: Int,
    val code: String,
    val labelEn: String,
    val labelFr: String
) {
    ENGLISH(1, "EN", "English Audio", "Audio Anglais"),
    ARABIC(2, "AR", "Arabic Audio", "Audio Arabe"),
    FRENCH(3, "FR", "French Audio", "Audio Français"),
    SPANISH(4, "ES", "Spanish Audio", "Audio Espagnol"),
    OTHER(5, "INTL", "Other Audio", "Autre Audio")
}

data class SportsDayOption(
    val offsetDays: Int,
    val espnDateParam: String, // YYYYMMDD
    val dayShort: String,      // Mon, Tue, Today
    val dateShort: String      // Dec 12
)

data class SportsLeagueSummary(
    val leagueKey: String,
    val leagueName: String,
    val sportCategory: SportCategory,
    val matchCount: Int,
    val liveCount: Int
)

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
    val confidenceScore: Int = 0,
    val audioLanguage: AudioLanguagePriority = AudioLanguagePriority.OTHER,
    val isPpv: Boolean = false
)

data class FavoriteClubMatchResult(
    val club: SavedFavoriteClub,
    val match: SportsMatchItem?,
    val detail: SportsMatchDetail?,
    val officialBroadcasters: List<String>,
    val tvChannels: List<MatchedSportsChannel>,
    val ppvChannels: List<MatchedSportsChannel>
)

private data class EspnFeedTarget(
    val sportCategory: SportCategory,
    val espnPath: String,
    val fallbackLeagueName: String,
    val leagueSlug: String,
    val limit: Int = 100,
    val expandAllCompetitions: Boolean = false
)

@Singleton
class SportsManager @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val fastProbeClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private val priorityTargets = listOf(
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/uefa.champions", "UEFA Champions League", "uefa.champions"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/eng.1", "Premier League", "eng.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/esp.1", "La Liga", "esp.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ita.1", "Serie A", "ita.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ger.1", "Bundesliga", "ger.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/fra.1", "Ligue 1", "fra.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/uefa.europa", "UEFA Europa League", "uefa.europa"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/uefa.europa.conf", "UEFA Conference League", "uefa.europa.conf"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ksa.1", "Saudi Pro League", "ksa.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/por.1", "Liga Portugal", "por.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/ned.1", "Eredivisie", "ned.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/tur.1", "Turkish Super Lig", "tur.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/eng.2", "EFL Championship", "eng.2"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/usa.1", "MLS", "usa.1"),
        EspnFeedTarget(SportCategory.FOOTBALL, "soccer/all", "World Football", "all", limit = 300),
        EspnFeedTarget(SportCategory.NBA, "basketball/nba", "NBA", "nba"),
        EspnFeedTarget(SportCategory.TENNIS, "tennis/atp", "ATP Tour", "atp"),
        EspnFeedTarget(SportCategory.TENNIS, "tennis/wta", "WTA Tour", "wta"),
        EspnFeedTarget(SportCategory.COMBAT, "mma/ufc", "UFC / MMA", "ufc", expandAllCompetitions = true),
        EspnFeedTarget(SportCategory.US_PRO, "football/nfl", "NFL", "nfl"),
        EspnFeedTarget(SportCategory.US_PRO, "hockey/nhl", "NHL", "nhl")
    )

    fun buildCalendarDays(daysBefore: Int = 3, daysAfter: Int = 5): List<SportsDayOption> {
        val out = ArrayList<SportsDayOption>()
        val paramFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val dateFmt = SimpleDateFormat("dd MMM", Locale.getDefault())

        for (offset in -daysBefore..daysAfter) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, offset)
            val dateObj = cal.time
            val dayLabel = when (offset) {
                -1 -> "Yesterday"
                0 -> "Today"
                1 -> "Tomorrow"
                else -> dayFmt.format(dateObj)
            }
            out.add(
                SportsDayOption(
                    offsetDays = offset,
                    espnDateParam = paramFmt.format(dateObj),
                    dayShort = dayLabel,
                    dateShort = dateFmt.format(dateObj)
                )
            )
        }
        return out
    }

    suspend fun fetchMatchesForDate(
        espnDateParam: String,
        isToday: Boolean = false
    ): List<SportsMatchItem> = withContext(Dispatchers.IO) {
        val espnLists = coroutineScope {
            priorityTargets.map { target ->
                async {
                    runCatching {
                        fetchEspnScoreboard(
                            target = target,
                            espnDateParam = espnDateParam,
                            allowDefaultIfEmpty = isToday && (target.sportCategory == SportCategory.TENNIS || target.sportCategory == SportCategory.COMBAT)
                        )
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }

        espnLists.flatten()
            .distinctBy { it.eventId }
            .sortedWith(
                compareBy<SportsMatchItem>(
                    { when (it.statusState) { "in" -> 0; "pre" -> 1; else -> 2 } },
                    { it.startTimeUtcMs }
                )
            )
    }

    /**
     * Fast focused fetch of Premier League (eng.1) and La Liga (esp.1) matches for the Home screen.
     * Queries both today's date and ESPN's active matchweek scoreboard so matches are always displayed
     * (live matches first, then upcoming fixtures, then recent scores).
     */
    suspend fun fetchFeaturedHomeFootballMatches(): List<SportsMatchItem> = withContext(Dispatchers.IO) {
        val homeTargets = listOf(
            EspnFeedTarget(SportCategory.FOOTBALL, "soccer/eng.1", "Premier League", "eng.1", limit = 30),
            EspnFeedTarget(SportCategory.FOOTBALL, "soccer/esp.1", "La Liga", "esp.1", limit = 30)
        )
        val todayParam = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val lists = coroutineScope {
            homeTargets.map { target ->
                async {
                    val todayList = runCatching {
                        fetchEspnScoreboard(target, todayParam, allowDefaultIfEmpty = false)
                    }.getOrDefault(emptyList())
                    val matchweekList = runCatching {
                        val url = "https://site.api.espn.com/apis/site/v2/sports/${target.espnPath}/scoreboard?limit=${target.limit}"
                        requestAndParseScoreboard(url, target)
                    }.getOrDefault(emptyList())
                    (todayList + matchweekList).distinctBy { it.eventId }
                }
            }.awaitAll()
        }
        lists.flatten()
            .distinctBy { it.eventId }
            .sortedWith(
                compareBy<SportsMatchItem>(
                    { when (it.statusState) { "in" -> 0; "pre" -> 1; else -> 2 } },
                    { it.startTimeUtcMs }
                )
            )
            .take(18)
    }

    private fun fetchEspnScoreboard(
        target: EspnFeedTarget,
        espnDateParam: String,
        allowDefaultIfEmpty: Boolean
    ): List<SportsMatchItem> {
        val firstUrl = buildString {
            append("https://site.api.espn.com/apis/site/v2/sports/${target.espnPath}/scoreboard")
            append("?dates=$espnDateParam&limit=${target.limit}")
        }
        var parsed = requestAndParseScoreboard(firstUrl, target)
        if (parsed.isEmpty() && allowDefaultIfEmpty) {
            val fallbackUrl = "https://site.api.espn.com/apis/site/v2/sports/${target.espnPath}/scoreboard?limit=${target.limit}"
            parsed = requestAndParseScoreboard(fallbackUrl, target)
        }
        return parsed
    }

    private fun requestAndParseScoreboard(url: String, target: EspnFeedTarget): List<SportsMatchItem> {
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
        val headerLeagueName = if (target.leagueSlug != "all") {
            leaguesArr?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
                ?: target.fallbackLeagueName
        } else {
            ""
        }

        val events = root.optJSONArray("events") ?: return emptyList()
        val out = ArrayList<SportsMatchItem>(events.length())

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val eventId = ev.optString("id").ifBlank { "${target.leagueSlug}_$i" }
            val dateStr = ev.optString("date")
            val startMs = parseIsoDateUtcMs(dateStr)

            val resolvedLeagueName: String
            val resolvedLeagueSlug: String
            if (target.leagueSlug == "all") {
                val inferred = inferLeagueFromAllEvent(ev)
                resolvedLeagueName = inferred.first
                resolvedLeagueSlug = inferred.second
            } else {
                resolvedLeagueName = headerLeagueName
                resolvedLeagueSlug = target.leagueSlug
            }

            val groupings = ev.optJSONArray("groupings")
            if (groupings != null && groupings.length() > 0 && target.sportCategory == SportCategory.TENNIS) {
                for (g in 0 until groupings.length()) {
                    val grp = groupings.optJSONObject(g) ?: continue
                    val grpName = grp.optJSONObject("grouping")?.optString("displayName").orEmpty()
                    val comps = grp.optJSONArray("competitions") ?: continue
                    for (c in 0 until comps.length().coerceAtMost(24)) {
                        val comp = comps.optJSONObject(c) ?: continue
                        parseCompetitionToMatch(
                            comp = comp,
                            eventId = comp.optString("id").ifBlank { "${eventId}_$c" },
                            target = target,
                            leagueName = if (grpName.isNotBlank()) "$resolvedLeagueName · $grpName" else resolvedLeagueName,
                            leagueSlug = resolvedLeagueSlug,
                            fallbackDateMs = startMs
                        )?.let { out.add(it) }
                    }
                }
                continue
            }

            val competitions = ev.optJSONArray("competitions") ?: continue
            val count = if (target.expandAllCompetitions) competitions.length() else 1
            for (cIdx in 0 until count.coerceAtMost(competitions.length())) {
                val comp = competitions.optJSONObject(cIdx) ?: continue
                val compId = if (count > 1) {
                    comp.optString("id").ifBlank { "${eventId}_$cIdx" }
                } else {
                    eventId
                }
                val subLeagueName = if (count > 1) {
                    val evShort = ev.optString("shortName").ifBlank { resolvedLeagueName }
                    val wc = comp.optJSONObject("type")?.optString("abbreviation").orEmpty()
                    if (wc.isNotBlank()) "$evShort · $wc" else evShort
                } else {
                    resolvedLeagueName
                }
                parseCompetitionToMatch(
                    comp = comp,
                    eventId = compId,
                    target = target,
                    leagueName = subLeagueName,
                    leagueSlug = resolvedLeagueSlug,
                    fallbackDateMs = startMs
                )?.let { out.add(it) }
            }
        }
        return out
    }

    private fun inferLeagueFromAllEvent(ev: JSONObject): Pair<String, String> {
        val seasonSlug = ev.optJSONObject("season")?.optString("slug").orEmpty()
        val uid = ev.optString("uid")
        val leagueNumId = Regex("""~l:(\d+)""").find(uid)?.groupValues?.getOrNull(1).orEmpty()

        val knownById = when (leagueNumId) {
            "700" -> "Premier League"
            "740" -> "La Liga"
            "720" -> "Bundesliga"
            "730" -> "Serie A"
            "710" -> "Ligue 1"
            "715" -> "Liga Portugal"
            "725" -> "Eredivisie"
            "735" -> "Scottish Premiership"
            "750" -> "J1 League"
            "760" -> "Liga MX"
            "600" -> "EFL Championship"
            "620" -> "Bolivian Liga Profesional"
            "650" -> "Colombian Primera A"
            "660" -> "Ecuadorian LigaPro"
            "670" -> "Peruvian Liga 1"
            "23" -> "UEFA Champions League"
            "2310" -> "UEFA Europa League"
            "21849" -> "Saudi Pro League"
            "3901" -> "Belgian Pro League"
            "3906" -> "A-League Men"
            "3907" -> "Austrian Bundesliga"
            "3914" -> "EFL League One"
            "3921" -> "La Liga 2"
            "3922" -> "International Friendly"
            "3927" -> "2. Bundesliga"
            "3931" -> "Serie B"
            "3946" -> "Turkish Super Lig"
            "3955" -> "Greek Super League"
            "3960" -> "Eliteserien"
            "5330" -> "Scottish League Cup"
            "8097" -> "Women's Super League"
            "8312" -> "Chilean Primera"
            "8316" -> "Indian Super League"
            "18992" -> "A-League Women"
            "20115" -> "KNVB Cup"
            "20226" -> "FA Cup"
            "20956" -> "Spanish Liga F"
            else -> null
        }

        val cleanedSlug = seasonSlug
            .replace(Regex("""^\d{4}(-\d{2,4})?-"""), "")
            .trim()
        val genericSlugs = setOf(
            "", "regular-season", "final", "finals", "final-stage", "third-round",
            "second-round", "first-round", "round-of-16", "quarterfinals", "semifinals",
            "round-2", "first-phase", "second-phase", "group-stage", "bronze-final",
            "apertura---finals", "apertura---semifinals", "apertura-playoffs---semifinals",
            "clausura---finals", "playoffs---finals", "playoff-finals---2nd-stage",
            "promotion-playoffs---finals", "torneo-reducido---finals",
            "eastern-conference-playoffs---final", "western-conference-playoffs---final"
        )

        val readable = knownById ?: if (
            cleanedSlug !in genericSlugs &&
            cleanedSlug.length >= 4 &&
            !cleanedSlug.contains("---")
        ) {
            cleanedSlug
                .replace("-", " ")
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { w ->
                    when (w.lowercase()) {
                        "uefa" -> "UEFA"
                        "mls" -> "MLS"
                        "efl" -> "EFL"
                        "fa" -> "FA"
                        "f" -> "F"
                        "ncaa" -> "NCAA"
                        "laliga" -> "La Liga"
                        else -> w.replaceFirstChar { it.uppercaseChar() }
                    }
                }
        } else {
            "World Football"
        }
        val slugKey = leagueNumId.ifBlank { cleanedSlug.ifBlank { "world" } }
        return readable to slugKey
    }

    private fun parseCompetitionToMatch(
        comp: JSONObject,
        eventId: String,
        target: EspnFeedTarget,
        leagueName: String,
        leagueSlug: String,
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
        val highlights = extractInlineHighlights(comp)

        return SportsMatchItem(
            id = "${target.espnPath}:$eventId",
            eventId = eventId,
            sportCategory = target.sportCategory,
            espnSportPath = target.espnPath,
            leagueName = leagueName,
            leagueSlug = leagueSlug,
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

    fun extractLeaguesSummary(matches: List<SportsMatchItem>): List<SportsLeagueSummary> {
        return matches
            .groupBy { it.leagueName }
            .map { (name, items) ->
                SportsLeagueSummary(
                    leagueKey = name,
                    leagueName = name,
                    sportCategory = items.first().sportCategory,
                    matchCount = items.size,
                    liveCount = items.count { it.isLive }
                )
            }
            .sortedWith(
                compareByDescending<SportsLeagueSummary> { it.liveCount }
                    .thenByDescending { it.matchCount }
                    .thenBy { it.leagueName }
            )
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

            SportsMatchDetail(
                matchId = match.id,
                venueFull = venue,
                broadcasters = broadcasters.distinct(),
                eventsSummary = eventsSummary.distinct(),
                stats = stats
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
     * Strictly finds ONLY real channels broadcasting this exact match by searching:
     * 1) Local EPG TV Guide (Room XMLTV EPG programs around the match window + current/next program titles)
     * 2) PPV & Live Event channels whose channel title carries the match/teams
     * 3) Live Xtream Server EPG Guide probe (`get_short_epg`) on sports & PPV channels when Room EPG is sparse
     *
     * Never selects random unrelated sports channels.
     * Results are strictly ordered by Audio Language Priority:
     *   1st: English Audio (EN)
     *   2nd: Arabic Audio (AR)
     *   3rd: French Audio (FR)
     *   4th: Spanish Audio (ES)
     *   5th: Other Languages
     * Within each audio language, sorted by match verification confidence & resolution (4K > FHD > HD).
     */
    suspend fun findMatchingChannelsForMatch(
        match: SportsMatchItem,
        detail: SportsMatchDetail?,
        allChannels: List<ChannelEntity>,
        categories: List<CategoryEntity>,
        epgPrograms: List<EpgProgramEntity>,
        activePlaylist: SavedPlaylistConfig? = null,
        allowLiveEpgProbe: Boolean = false
    ): List<MatchedSportsChannel> = withContext(Dispatchers.Default) {
        if (allChannels.isEmpty()) return@withContext emptyList()

        val catNameById = categories.associate { it.id to it.name }
        val normCatById = categories.associate { it.id to normalizeText(it.name) }
        val teamTokensA = buildTeamTokens(match.homeTeam, match.homeShort, match.sportCategory)
        val teamTokensB = buildTeamTokens(match.awayTeam, match.awayShort, match.sportCategory)
        val normLeague = normalizeText(match.leagueName)

        // Match time window for EPG guide entries
        val nowMs = System.currentTimeMillis()
        val windowStartMs = if (match.startTimeUtcMs > 0L) match.startTimeUtcMs - 4 * 3600_000L else nowMs - 4 * 3600_000L
        val windowEndMs = if (match.startTimeUtcMs > 0L) match.startTimeUtcMs + 6 * 3600_000L else nowMs + 14 * 3600_000L

        val epgByChannel = HashMap<String, MutableList<String>>()
        for (epg in epgPrograms) {
            if (epg.endUtcMillis < windowStartMs || epg.startUtcMillis > windowEndMs) continue
            val entryText = listOf(epg.title, epg.description)
                .filter { it.isNotBlank() }
                .joinToString(" — ")
            if (entryText.isBlank()) continue
            epgByChannel.getOrPut(epg.channelId) { ArrayList() }.add(entryText)
        }

        val matchedById = LinkedHashMap<String, MatchedSportsChannel>()
        val probeCandidates = ArrayList<Pair<ChannelEntity, AudioLanguagePriority>>()

        for (ch in allChannels) {
            val rawCategory = catNameById[ch.categoryId].orEmpty()
            val normCategory = normCatById[ch.categoryId].orEmpty()
            val normChannel = normalizeChannelName(ch.name)
            val audioLang = detectAudioLanguage(ch.name, rawCategory)
            val isPpv = isPpvOrEventChannel(normChannel, normCategory)
            val isSports = isPpv || isSportsChannelOrCategory(normChannel, normCategory)

            val epgEntries = buildList {
                if (ch.currentProgramTitle.isNotBlank()) add(ch.currentProgramTitle)
                if (ch.nextProgramTitle.isNotBlank()) add(ch.nextProgramTitle)
                epgByChannel[ch.id]?.let { addAll(it) }
                if (ch.epgChannelId.isNotBlank() && ch.epgChannelId != ch.id) {
                    epgByChannel[ch.epgChannelId]?.let { addAll(it) }
                }
            }.distinct()

            // 1. Check TV Guide (EPG) entries for actual match mention
            var bestEpgScore = 0
            var bestEpgTitle = ""
            for (epgRaw in epgEntries) {
                val normEpg = normalizeText(epgRaw)
                if (normEpg.isBlank()) continue
                val hasA = matchesAnyToken(normEpg, teamTokensA)
                val hasB = matchesAnyToken(normEpg, teamTokensB)
                val entryScore = when {
                    hasA && hasB -> 240
                    (hasA || hasB) && (hasMatchSeparator(epgRaw, normEpg) || (isSports && matchesStrongToken(normEpg, teamTokensA, teamTokensB))) -> 165
                    else -> 0
                }
                if (entryScore > bestEpgScore) {
                    bestEpgScore = entryScore
                    bestEpgTitle = epgRaw.substringBefore(" — ").take(95)
                }
            }

            // 2. Check PPV / Event channel names directly (many IPTV servers put "PPV 1: Team A vs Team B" right in the channel name)
            val chHasA = matchesStrongChannelToken(normChannel, teamTokensA)
            val chHasB = matchesStrongChannelToken(normChannel, teamTokensB)
            val ppvScore = when {
                chHasA && chHasB -> if (isPpv) 235 else 220
                (chHasA || chHasB) && isPpv -> 170
                (chHasA || chHasB) && hasMatchSeparator(ch.name, normChannel) -> 160
                else -> 0
            }

            val topScore = maxOf(bestEpgScore, ppvScore)
            if (topScore > 0) {
                val reason = when {
                    bestEpgScore >= 240 -> if (isPpv) "PPV · EPG Guide Verified" else "EPG Guide · Verified Match"
                    ppvScore >= 220 -> "PPV / Event Channel · Verified"
                    bestEpgScore >= 165 -> if (isPpv) "PPV · EPG Guide" else "EPG Guide"
                    else -> "PPV / Event Channel"
                }
                val bonus = resolutionQualityBonus(ch.name) + if (isPpv) 4 else 0
                matchedById[ch.id] = MatchedSportsChannel(
                    channel = ch,
                    matchReason = reason,
                    epgProgramTitle = bestEpgTitle,
                    confidenceScore = topScore + bonus,
                    audioLanguage = audioLang,
                    isPpv = isPpv
                )
            } else if (allowLiveEpgProbe && isSports && epgEntries.isEmpty()) {
                // Candidate for live Xtream EPG guide probe
                val isHighPriorityChannel = isPpv ||
                    isKnownSportsBroadcasterForMatch(normChannel, match, detail, normLeague)
                if (isHighPriorityChannel && audioLang.rank <= 4) {
                    probeCandidates.add(ch to audioLang)
                }
            }
        }

        // 3. Live Xtream EPG Guide Probe if local XMLTV cache didn't already yield broad coverage across audio languages
        if (allowLiveEpgProbe &&
            activePlaylist != null &&
            activePlaylist.type.equals("xtream", ignoreCase = true) &&
            activePlaylist.serverUrl.isNotBlank() &&
            activePlaylist.username.isNotBlank() &&
            probeCandidates.isNotEmpty()
        ) {
            val languagesCovered = matchedById.values.map { it.audioLanguage }.toSet()
            val needsMoreCoverage = matchedById.size < 10 ||
                (AudioLanguagePriority.ENGLISH !in languagesCovered) ||
                (AudioLanguagePriority.ARABIC !in languagesCovered) ||
                (AudioLanguagePriority.FRENCH !in languagesCovered)

            if (needsMoreCoverage) {
                // Pick a balanced set across EN (12), AR (10), FR (8), ES (6) prioritizing PPV & official broadcasters
                val selectedToProbe = ArrayList<Pair<ChannelEntity, AudioLanguagePriority>>()
                val quotas = listOf(
                    AudioLanguagePriority.ENGLISH to 12,
                    AudioLanguagePriority.ARABIC to 10,
                    AudioLanguagePriority.FRENCH to 8,
                    AudioLanguagePriority.SPANISH to 6
                )
                for ((lang, limit) in quotas) {
                    val bucket = probeCandidates
                        .filter { it.second == lang }
                        .sortedByDescending { (ch, _) ->
                            val nc = normalizeChannelName(ch.name)
                            val cat = normCatById[ch.categoryId].orEmpty()
                            (if (isPpvOrEventChannel(nc, cat)) 20 else 0) + resolutionQualityBonus(ch.name)
                        }
                        .take(limit)
                    selectedToProbe.addAll(bucket)
                }

                val liveMatches = withContext(Dispatchers.IO) {
                    coroutineScope {
                        selectedToProbe.map { (ch, audioLang) ->
                            async {
                                probeXtreamChannelGuideForMatch(
                                    channel = ch,
                                    audioLang = audioLang,
                                    isPpv = isPpvOrEventChannel(
                                        normalizeChannelName(ch.name),
                                        normCatById[ch.categoryId].orEmpty()
                                    ),
                                    activePlaylist = activePlaylist,
                                    teamTokensA = teamTokensA,
                                    teamTokensB = teamTokensB,
                                    windowStartMs = windowStartMs,
                                    windowEndMs = windowEndMs
                                )
                            }
                        }.awaitAll().filterNotNull()
                    }
                }
                for (lm in liveMatches) {
                    val existing = matchedById[lm.channel.id]
                    if (existing == null || lm.confidenceScore > existing.confidenceScore) {
                        matchedById[lm.channel.id] = lm
                    }
                }
            }
        }

        // Strict ordering:
        // 1st: English Audio (rank 1)
        // 2nd: Arabic Audio (rank 2)
        // 3rd: French Audio (rank 3)
        // 4th: Spanish Audio (rank 4)
        // 5th: Other Audio (rank 5)
        // Within each language: highest verification confidence & stream quality first
        matchedById.values
            .sortedWith(
                compareBy<MatchedSportsChannel>({ it.audioLanguage.rank })
                    .thenByDescending { it.confidenceScore }
                    .thenBy { it.channel.name }
            )
            .take(50)
    }

    private fun probeXtreamChannelGuideForMatch(
        channel: ChannelEntity,
        audioLang: AudioLanguagePriority,
        isPpv: Boolean,
        activePlaylist: SavedPlaylistConfig,
        teamTokensA: List<String>,
        teamTokensB: List<String>,
        windowStartMs: Long,
        windowEndMs: Long
    ): MatchedSportsChannel? {
        val streamId = extractXtreamStreamId(channel) ?: return null
        val base = activePlaylist.serverUrl.trim().trimEnd('/')
        val user = URLEncoder.encode(activePlaylist.username.trim(), "UTF-8")
        val pass = URLEncoder.encode(activePlaylist.password.trim(), "UTF-8")
        val url = "$base/player_api.php?username=$user&password=$pass&action=get_short_epg&stream_id=$streamId&limit=8"

        val body = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 DiamondPlus/2.6")
                .build()
            fastProbeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return null

        if (body.isBlank()) return null

        val listings = runCatching {
            JSONObject(body).optJSONArray("epg_listings")
        }.getOrNull() ?: return null

        var bestScore = 0
        var bestTitle = ""

        for (i in 0 until listings.length()) {
            val item = listings.optJSONObject(i) ?: continue
            val startSec = item.optString("start_timestamp").toLongOrNull() ?: 0L
            val stopSec = item.optString("stop_timestamp").toLongOrNull() ?: 0L
            if (startSec > 0L && stopSec > 0L) {
                val startMs = startSec * 1000L
                val stopMs = stopSec * 1000L
                if (stopMs < windowStartMs || startMs > windowEndMs) continue
            }

            val title = decodeMaybeBase64(item.optString("title"))
            val desc = decodeMaybeBase64(item.optString("description"))
            val combinedRaw = listOf(title, desc).filter { it.isNotBlank() }.joinToString(" — ")
            val normEpg = normalizeText(combinedRaw)
            if (normEpg.isBlank()) continue

            val hasA = matchesAnyToken(normEpg, teamTokensA)
            val hasB = matchesAnyToken(normEpg, teamTokensB)
            val sc = when {
                hasA && hasB -> 240
                (hasA || hasB) && (hasMatchSeparator(combinedRaw, normEpg) || matchesStrongToken(normEpg, teamTokensA, teamTokensB)) -> 165
                else -> 0
            }
            if (sc > bestScore) {
                bestScore = sc
                bestTitle = title.ifBlank { desc }.take(95)
            }
        }

        if (bestScore <= 0) return null
        val reason = if (bestScore >= 240) {
            if (isPpv) "PPV · Live TV Guide Verified" else "Live TV Guide · Verified"
        } else {
            if (isPpv) "PPV · Live TV Guide" else "Live TV Guide"
        }
        return MatchedSportsChannel(
            channel = channel,
            matchReason = reason,
            epgProgramTitle = bestTitle,
            confidenceScore = bestScore + resolutionQualityBonus(channel.name) + if (isPpv) 4 else 0,
            audioLanguage = audioLang,
            isPpv = isPpv
        )
    }

    private fun extractXtreamStreamId(channel: ChannelEntity): String? {
        val fromId = Regex("""(?:xtream_live_|live_)?(\d+)$""").find(channel.id.trim())?.groupValues?.getOrNull(1)
        if (!fromId.isNullOrBlank()) return fromId
        val fromUrl = Regex("""/(\d+)\.(?:ts|m3u8|mp4|mkv)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
            .find(channel.streamUrl.trim())?.groupValues?.getOrNull(1)
        if (!fromUrl.isNullOrBlank()) return fromUrl
        return Regex("""/live/[^/]+/[^/]+/(\d+)""").find(channel.streamUrl.trim())?.groupValues?.getOrNull(1)
    }

    private fun decodeMaybeBase64(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val looksBase64 = trimmed.length >= 4 &&
            trimmed.length % 4 == 0 &&
            trimmed.matches(Regex("^[A-Za-z0-9+/=\\r\\n]+$"))
        if (!looksBase64) return trimmed
        return runCatching {
            val decoded = String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8).trim()
            if (decoded.isNotEmpty() && decoded.none { it.code in 0..8 }) decoded else trimmed
        }.getOrDefault(trimmed)
    }

    fun detectAudioLanguage(channelName: String, categoryName: String): AudioLanguagePriority {
        val rawCombined = "$categoryName | $channelName"
        // 1. Arabic Unicode script anywhere in channel or category name -> Arabic Audio
        if (rawCombined.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }) {
            return AudioLanguagePriority.ARABIC
        }

        val chNorm = normalizeText(channelName)
        val catNorm = normalizeText(categoryName)
        val chPrefix = extractCountryPrefix(channelName)
        val catPrefix = extractCountryPrefix(categoryName)

        // 2. Explicit channel prefix takes highest priority, then category prefix
        classifyByCode(chPrefix)?.let { return it }
        classifyByCode(catPrefix)?.let { return it }

        val combined = "$catNorm $chNorm"

        // 3. Explicit language words in channel or category
        if (Regex("""\b(english|eng|uk|usa|us|canada|australia|ireland|british)\b""").containsMatchIn(combined)) {
            return AudioLanguagePriority.ENGLISH
        }
        if (Regex("""\b(arabic|arab|ar|mena|ksa|saudi|uae|qatar|egypt|morocco|maroc|algeria|tunisia|kuwait|bein\s*ar|bein\s*mena)\b""").containsMatchIn(combined)) {
            return AudioLanguagePriority.ARABIC
        }
        if (Regex("""\b(french|francais|france|fr|quebec|qc|suisse\s*fr|belgique\s*fr)\b""").containsMatchIn(combined)) {
            return AudioLanguagePriority.FRENCH
        }
        if (Regex("""\b(spanish|espanol|espana|es|esp|latino|latam|mexico|mx|deportes|colombia|argentina|chile)\b""").containsMatchIn(combined)) {
            return AudioLanguagePriority.SPANISH
        }

        // 4. Broadcaster-specific audio heuristics
        if (listOf("sky sport", "tnt sport", "bt sport", "nbc", "peacock", "espn", "cbs sport", "fox sport", "optus", "supersport", "premier sport", "astro", "hub premier", "stan sport", "nba tv", "nfl network", "nhl network", "abc", "tsn", "sportsnet").any { it in chNorm }) {
            if ("deportes" in chNorm) return AudioLanguagePriority.SPANISH
            if ("fr" in chNorm || "france" in chNorm) return AudioLanguagePriority.FRENCH
            return AudioLanguagePriority.ENGLISH
        }
        if (listOf("ssc", "alkass", "al kass", "ad sport", "abu dhabi sport", "shahid", "dubai sport", "on time", "arryadia", "mbc", "bein sports premium", "bein sports max", "bein sports xtra").any { it in chNorm }) {
            return AudioLanguagePriority.ARABIC
        }
        if (listOf("canal+", "canal plus", "rmc sport", "l equipe", "lequipe", "tf1", "m6", "france 2", "france 3", "voosport", "eleven fr").any { it in chNorm }) {
            return AudioLanguagePriority.FRENCH
        }
        if (listOf("movistar", "m+ ", "laliga", "la liga", "tudn", "universo", "telemundo", "tyc sport", "gol play", "win sport", "directv sport").any { it in chNorm }) {
            return AudioLanguagePriority.SPANISH
        }
        if ("bein" in chNorm) {
            return AudioLanguagePriority.ARABIC
        }

        return AudioLanguagePriority.OTHER
    }

    private fun extractCountryPrefix(raw: String): String {
        val m = Regex("""^\s*[\[\(]?([A-Za-z]{2,4})[\]\)]?\s*[:|\-/•]""").find(raw)
        return m?.groupValues?.getOrNull(1)?.uppercase(Locale.US).orEmpty()
    }

    private fun classifyByCode(code: String): AudioLanguagePriority? = when (code) {
        "EN", "ENG", "UK", "GB", "US", "USA", "CA", "CAN", "AU", "AUS", "IE", "NZ", "ZA" -> AudioLanguagePriority.ENGLISH
        "AR", "ARB", "ARA", "MENA", "KSA", "SA", "AE", "UAE", "QA", "EG", "MA", "DZ", "TN", "KW", "BH", "OM", "JO", "LB", "IQ" -> AudioLanguagePriority.ARABIC
        "FR", "FRA", "QC", "CHFR", "BEFR" -> AudioLanguagePriority.FRENCH
        "ES", "ESP", "SP", "LAT", "MX", "MEX", "CO", "COL", "CL", "ARG", "PE", "UY", "VE", "EC" -> AudioLanguagePriority.SPANISH
        else -> null
    }

    private fun isPpvOrEventChannel(normChannel: String, normCategory: String): Boolean {
        val ppvKeys = listOf(
            "ppv", "pay per view", "live event", "events", "event ", "matchday", "match day",
            "box office", "epl", "ucl", "ufc", "boxing", "fight night", "match ", "game ",
            "fixture", "viaplay", "peacock", "espn+", "espn plus", "amazon prime", "prime video",
            "paramount", "dazn ppv", "bein xtra", "hub premier", "optus", "stan sport",
            "now sport", "dazn event", "sky event", "live sport"
        )
        return ppvKeys.any { it in normCategory || it in normChannel }
    }

    private fun isSportsChannelOrCategory(normChannel: String, normCategory: String): Boolean {
        val keys = listOf(
            "sport", "foot", "soccer", "bein", "sky", "tnt", "bt ", "dazn", "canal", "rmc",
            "espn", "nba", "nfl", "nhl", "tennis", "eurosport", "movistar", "laliga", "ssc",
            "alkass", "premier", "champions", "arena", "tudn", "fox", "nbc", "cbs", "tsn",
            "sportsnet", "supersport", "optus", "setanta", "ufc", "box", "fight", "ppv"
        )
        return keys.any { it in normCategory || it in normChannel }
    }

    private fun isKnownSportsBroadcasterForMatch(
        normChannel: String,
        match: SportsMatchItem,
        detail: SportsMatchDetail?,
        normLeague: String
    ): Boolean {
        val official = (detail?.broadcasters.orEmpty() + match.listedBroadcasters)
            .map { cleanBroadcasterToken(normalizeText(it)) }
            .filter { it.length >= 3 }
        if (official.any { b -> b in normChannel || matchesBroadcasterAlias(b, normChannel) }) {
            return true
        }
        val leagueBroadcasters = leagueDefaultBroadcasters(match.sportCategory, match.leagueSlug, normLeague)
        return leagueBroadcasters.any { it in normChannel }
    }

    private fun hasMatchSeparator(raw: String, norm: String): Boolean {
        if (Regex("""\b(vs|v|x|at|live|direct|match|game|fight|bout|ppv)\b""").containsMatchIn(norm)) return true
        if (" - " in raw || " – " in raw || " — " in raw || " : " in raw || " ضد " in raw || " أمام " in raw) return true
        return false
    }

    private fun matchesAnyToken(haystack: String, tokens: List<String>): Boolean {
        return tokens.any { tok -> containsTokenWord(haystack, tok) }
    }

    private fun matchesStrongToken(haystack: String, tokensA: List<String>, tokensB: List<String>): Boolean {
        val strongA = tokensA.filter { it.length >= 5 }
        val strongB = tokensB.filter { it.length >= 5 }
        return strongA.any { containsTokenWord(haystack, it) } || strongB.any { containsTokenWord(haystack, it) }
    }

    private fun matchesStrongChannelToken(normChannel: String, tokens: List<String>): Boolean {
        return tokens.filter { it.length >= 4 }.any { tok -> containsTokenWord(normChannel, tok) }
    }

    private fun containsTokenWord(haystack: String, token: String): Boolean {
        if (token.isBlank() || haystack.isBlank()) return false
        val idx = haystack.indexOf(token)
        if (idx < 0) return false
        val beforeOk = idx == 0 || haystack[idx - 1] == ' '
        val endIdx = idx + token.length
        val afterOk = endIdx == haystack.length || haystack[endIdx] == ' '
        return beforeOk && afterOk
    }

    private fun resolutionQualityBonus(rawName: String): Int {
        val upper = rawName.uppercase(Locale.US)
        return when {
            "4K" in upper || "UHD" in upper || "2160" in upper -> 8
            "RAW" in upper || "50FPS" in upper || "60FPS" in upper -> 6
            "FHD" in upper || "1080" in upper -> 4
            "HD" in upper -> 2
            else -> 0
        }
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

    private fun extractInlineHighlights(comp: JSONObject): List<String> {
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
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .lowercase(Locale.US)
            .replace(Regex("[^\\p{L}\\p{N}+\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeChannelName(name: String): String {
        return normalizeText(name)
            .replace(Regex("\\b(4k|uhd|fhd|hd|sd|hevc|h265|raw|vip|backup|50fps|60fps)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun buildTeamTokens(full: String, short: String, sport: SportCategory): List<String> {
        val set = LinkedHashSet<String>()
        val nFull = normalizeText(full)
        val nShort = normalizeText(short)
        if (nFull.length >= 3) set.add(nFull)
        if (nShort.length >= 3) set.add(nShort)

        val noiseWords = setOf(
            "fc", "cf", "sc", "ac", "as", "rc", "cd", "ud", "club", "team", "united", "city",
            "real", "inter", "athletic", "sporting", "saint", "st", "new", "los", "las", "san",
            "de", "la", "el", "al", "afc", "bfc", "cfc", "sv", "tsg", "vfb", "vfl", "rb"
        )
        val parts = nFull.split(' ').filter { it.isNotBlank() }
        parts.filter { it.length >= 4 && it !in noiseWords }.forEach { set.add(it) }

        // For individual sports (Tennis, Boxing, UFC), fighter/player surname is the primary guide identifier
        if ((sport == SportCategory.TENNIS || sport == SportCategory.COMBAT) && parts.size >= 2) {
            val last = parts.last()
            if (last.length >= 4) set.add(last)
        }

        // Multilingual aliases (English / French / Spanish / Arabic) for top teams
        val aliasRules = listOf(
            "manchester city" to listOf("man city", "mancity", "مانشستر سيتي"),
            "manchester united" to listOf("man united", "man utd", "man u", "مانشستر يونايتد"),
            "paris saint" to listOf("psg", "paris sg", "باريس سان جيرمان", "باريس"),
            "real madrid" to listOf("real madrid", "ريال مدريد"),
            "barcelona" to listOf("barca", "fc barcelona", "برشلونه"),
            "atletico" to listOf("atletico", "atleti", "اتلتيكو"),
            "liverpool" to listOf("liverpool", "ليفربول"),
            "arsenal" to listOf("arsenal", "ارسنال"),
            "chelsea" to listOf("chelsea", "تشيلسي"),
            "tottenham" to listOf("spurs", "tottenham", "توتنهام"),
            "newcastle" to listOf("newcastle", "نيوكاسل"),
            "aston villa" to listOf("aston villa", "استون فيلا"),
            "bayern" to listOf("bayern", "munich", "بايرن"),
            "dortmund" to listOf("bvb", "dortmund", "دورتموند"),
            "juventus" to listOf("juve", "juventus", "يوفنتوس"),
            "ac milan" to listOf("milan", "ميلان"),
            "inter milan" to listOf("inter", "internazionale", "انتر"),
            "napoli" to listOf("napoli", "نابولي"),
            "roma" to listOf("as roma", "روما"),
            "marseille" to listOf("om", "marseille", "مارسيليا"),
            "lyon" to listOf("ol", "lyon", "ليون"),
            "al hilal" to listOf("al hilal", "الهلال"),
            "al nassr" to listOf("al nassr", "النصر"),
            "al ittihad" to listOf("al ittihad", "الاتحاد"),
            "al ahli" to listOf("al ahli", "الاهلي"),
            "lakers" to listOf("lakers", "ليكرز"),
            "celtics" to listOf("celtics", "سيلتيكس"),
            "warriors" to listOf("warriors", "واريورز")
        )
        for ((key, aliases) in aliasRules) {
            if (key in nFull || key in nShort) {
                aliases.forEach { set.add(normalizeText(it)) }
            }
        }
        return set.filter { it.length >= 3 }.toList()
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
            "peacock" in broadcaster && ("sky sport" in channelName || "usa" in channelName || "nbc" in channelName || "peacock" in channelName) -> true
            "paramount" in broadcaster && ("bein" in channelName || "tnt" in channelName || "cbs" in channelName || "paramount" in channelName) -> true
            else -> false
        }
    }

    val popularClubs: List<SavedFavoriteClub> = listOf(
        SavedFavoriteClub("86", "Real Madrid", "RMA", "https://a.espncdn.com/i/teamlogos/soccer/500/86.png", "soccer/esp.1", "La Liga", "FOOTBALL"),
        SavedFavoriteClub("83", "Barcelona", "BAR", "https://a.espncdn.com/i/teamlogos/soccer/500/83.png", "soccer/esp.1", "La Liga", "FOOTBALL"),
        SavedFavoriteClub("1068", "Atlético Madrid", "ATM", "https://a.espncdn.com/i/teamlogos/soccer/500/1068.png", "soccer/esp.1", "La Liga", "FOOTBALL"),
        SavedFavoriteClub("160", "Paris Saint-Germain", "PSG", "https://a.espncdn.com/i/teamlogos/soccer/500/160.png", "soccer/fra.1", "Ligue 1", "FOOTBALL"),
        SavedFavoriteClub("176", "Marseille", "OM", "https://a.espncdn.com/i/teamlogos/soccer/500/176.png", "soccer/fra.1", "Ligue 1", "FOOTBALL"),
        SavedFavoriteClub("167", "Lyon", "OL", "https://a.espncdn.com/i/teamlogos/soccer/500/167.png", "soccer/fra.1", "Ligue 1", "FOOTBALL"),
        SavedFavoriteClub("174", "AS Monaco", "ASM", "https://a.espncdn.com/i/teamlogos/soccer/500/174.png", "soccer/fra.1", "Ligue 1", "FOOTBALL"),
        SavedFavoriteClub("359", "Arsenal", "ARS", "https://a.espncdn.com/i/teamlogos/soccer/500/359.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("382", "Manchester City", "MCI", "https://a.espncdn.com/i/teamlogos/soccer/500/382.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("364", "Liverpool", "LIV", "https://a.espncdn.com/i/teamlogos/soccer/500/364.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("360", "Manchester United", "MUN", "https://a.espncdn.com/i/teamlogos/soccer/500/360.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("363", "Chelsea", "CHE", "https://a.espncdn.com/i/teamlogos/soccer/500/363.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("367", "Tottenham Hotspur", "TOT", "https://a.espncdn.com/i/teamlogos/soccer/500/367.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("361", "Newcastle United", "NEW", "https://a.espncdn.com/i/teamlogos/soccer/500/361.png", "soccer/eng.1", "Premier League", "FOOTBALL"),
        SavedFavoriteClub("132", "Bayern Munich", "BAY", "https://a.espncdn.com/i/teamlogos/soccer/500/132.png", "soccer/ger.1", "Bundesliga", "FOOTBALL"),
        SavedFavoriteClub("124", "Borussia Dortmund", "BVB", "https://a.espncdn.com/i/teamlogos/soccer/500/124.png", "soccer/ger.1", "Bundesliga", "FOOTBALL"),
        SavedFavoriteClub("111", "Juventus", "JUV", "https://a.espncdn.com/i/teamlogos/soccer/500/111.png", "soccer/ita.1", "Serie A", "FOOTBALL"),
        SavedFavoriteClub("103", "AC Milan", "MIL", "https://a.espncdn.com/i/teamlogos/soccer/500/103.png", "soccer/ita.1", "Serie A", "FOOTBALL"),
        SavedFavoriteClub("110", "Inter Milan", "INT", "https://a.espncdn.com/i/teamlogos/soccer/500/110.png", "soccer/ita.1", "Serie A", "FOOTBALL"),
        SavedFavoriteClub("114", "Napoli", "NAP", "https://a.espncdn.com/i/teamlogos/soccer/500/114.png", "soccer/ita.1", "Serie A", "FOOTBALL"),
        SavedFavoriteClub("104", "AS Roma", "ROM", "https://a.espncdn.com/i/teamlogos/soccer/500/104.png", "soccer/ita.1", "Serie A", "FOOTBALL"),
        SavedFavoriteClub("1929", "Benfica", "BEN", "https://a.espncdn.com/i/teamlogos/soccer/500/1929.png", "soccer/por.1", "Liga Portugal", "FOOTBALL"),
        SavedFavoriteClub("437", "FC Porto", "POR", "https://a.espncdn.com/i/teamlogos/soccer/500/437.png", "soccer/por.1", "Liga Portugal", "FOOTBALL"),
        SavedFavoriteClub("929", "Al-Hilal", "HIL", "https://a.espncdn.com/i/teamlogos/soccer/500/929.png", "soccer/ksa.1", "Saudi Pro League", "FOOTBALL"),
        SavedFavoriteClub("817", "Al-Nassr", "NAS", "https://a.espncdn.com/i/teamlogos/soccer/500/817.png", "soccer/ksa.1", "Saudi Pro League", "FOOTBALL"),
        SavedFavoriteClub("20232", "Inter Miami CF", "MIA", "https://a.espncdn.com/i/teamlogos/soccer/500/20232.png", "soccer/usa.1", "MLS", "FOOTBALL"),
        SavedFavoriteClub("13", "Los Angeles Lakers", "LAL", "https://a.espncdn.com/i/teamlogos/nba/500/lal.png", "basketball/nba", "NBA", "NBA"),
        SavedFavoriteClub("2", "Boston Celtics", "BOS", "https://a.espncdn.com/i/teamlogos/nba/500/bos.png", "basketball/nba", "NBA", "NBA")
    )

    suspend fun searchClubsOnline(query: String): List<SavedFavoriteClub> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        val normQ = normalizeText(cleanQ)
        if (normQ.isBlank()) return@withContext popularClubs

        val localHits = popularClubs.filter { club ->
            normalizeText(club.name).contains(normQ) ||
                normalizeText(club.shortName).contains(normQ) ||
                normalizeText(club.leagueName).contains(normQ)
        }

        if (cleanQ.length < 2) return@withContext localHits

        val encoded = URLEncoder.encode(cleanQ, "UTF-8")
        val url = "https://site.web.api.espn.com/apis/common/v3/search?query=$encoded&type=team&limit=20"
        val remoteHits = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 DiamondsPlus/2.6")
                .header("Accept", "application/json")
                .build()
            val body = fastProbeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching emptyList<SavedFavoriteClub>()

            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: return@runCatching emptyList<SavedFavoriteClub>()
            val parsed = ArrayList<SavedFavoriteClub>()
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val id = it.optString("id").trim()
                val displayName = it.optString("displayName").trim()
                val sport = it.optString("sport").trim().lowercase(Locale.US)
                val league = it.optString("league").trim().lowercase(Locale.US)
                if (id.isBlank() || displayName.isBlank() || sport.isBlank() || league.isBlank()) continue
                if (sport !in setOf("soccer", "basketball", "football", "hockey")) continue
                if (league.contains(".w.") || league.contains("u19") || league.contains("u20") || league == "club.friendly") continue

                val logo = it.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                val sportType = when (sport) {
                    "basketball" -> "NBA"
                    "football", "hockey" -> "US_PRO"
                    else -> "FOOTBALL"
                }
                val prettyLeague = readableLeagueFromSlug(league)
                parsed.add(
                    SavedFavoriteClub(
                        teamId = id,
                        name = displayName,
                        shortName = displayName.take(3).uppercase(Locale.US),
                        logoUrl = logo,
                        espnSportPath = "$sport/$league",
                        leagueName = prettyLeague,
                        sportType = sportType
                    )
                )
            }
            parsed
        }.getOrDefault(emptyList())

        (localHits + remoteHits)
            .distinctBy { "${it.espnSportPath}:${it.teamId}" }
            .take(24)
    }

    private fun readableLeagueFromSlug(slug: String): String = when (slug.lowercase(Locale.US)) {
        "eng.1" -> "Premier League"
        "eng.2" -> "EFL Championship"
        "esp.1" -> "La Liga"
        "fra.1" -> "Ligue 1"
        "ita.1" -> "Serie A"
        "ger.1" -> "Bundesliga"
        "por.1" -> "Liga Portugal"
        "ned.1" -> "Eredivisie"
        "tur.1" -> "Turkish Super Lig"
        "ksa.1" -> "Saudi Pro League"
        "usa.1" -> "MLS"
        "mex.1" -> "Liga MX"
        "bra.1" -> "Brasileirão"
        "arg.1" -> "Liga Profesional"
        "sco.1" -> "Scottish Premiership"
        "bel.1" -> "Belgian Pro League"
        "nba" -> "NBA"
        "nfl" -> "NFL"
        "nhl" -> "NHL"
        else -> slug.replace(".", " ").uppercase(Locale.US)
    }

    /**
     * Fetches the live or next upcoming match for the user's Favorite Club from ESPN,
     * retrieves official TV broadcasters, and runs the smart IPTV playlist engine:
     * 1) Deeply cleans playlist channel names (strips country prefixes, 4K/FHD/HEVC, symbols, case)
     *    and matches them against official TV broadcasters & EPG guide entries -> `tvChannels`
     * 2) Searches PPV & Live Event categories/channels whose title or EPG mentions the favorite club
     *    or its opponent -> `ppvChannels`
     */
    suspend fun fetchFavoriteClubMatchAndChannels(
        club: SavedFavoriteClub,
        loadedMatches: List<SportsMatchItem>,
        allChannels: List<ChannelEntity>,
        categories: List<CategoryEntity>,
        epgPrograms: List<EpgProgramEntity>,
        activePlaylist: SavedPlaylistConfig? = null
    ): FavoriteClubMatchResult = withContext(Dispatchers.IO) {
        val sportCat = when (club.sportType) {
            "NBA" -> SportCategory.NBA
            "US_PRO" -> SportCategory.US_PRO
            else -> SportCategory.FOOTBALL
        }
        val clubTokens = buildTeamTokens(club.name, club.shortName, sportCat)

        // 1. Check already loaded matches for an active LIVE match of this club first
        val liveFromLoaded = loadedMatches.firstOrNull { m ->
            m.isLive && (matchesAnyToken(normalizeText(m.homeTeam), clubTokens) || matchesAnyToken(normalizeText(m.awayTeam), clubTokens))
        }

        // 2. Fetch live or next upcoming fixture directly from ESPN Team API
        val clubMatch = liveFromLoaded
            ?: fetchTeamNextFixtureFromEspn(club, sportCat)
            ?: loadedMatches.firstOrNull { m ->
                !m.isFinished && (matchesAnyToken(normalizeText(m.homeTeam), clubTokens) || matchesAnyToken(normalizeText(m.awayTeam), clubTokens))
            }
            ?: loadedMatches.firstOrNull { m ->
                matchesAnyToken(normalizeText(m.homeTeam), clubTokens) || matchesAnyToken(normalizeText(m.awayTeam), clubTokens)
            }

        if (clubMatch == null) {
            return@withContext FavoriteClubMatchResult(
                club = club,
                match = null,
                detail = null,
                officialBroadcasters = emptyList(),
                tvChannels = emptyList(),
                ppvChannels = emptyList()
            )
        }

        // 3. Fetch full match detail (extra broadcasters, venue, stats)
        val detail = runCatching { fetchMatchDetail(clubMatch) }.getOrNull()

        val apiBroadcasters = (detail?.broadcasters.orEmpty() + clubMatch.listedBroadcasters)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val competitionBroadcasters = officialDisplayBroadcastersForLeague(
            cat = clubMatch.sportCategory,
            slug = clubMatch.leagueSlug,
            leagueName = clubMatch.leagueName
        )

        val officialBroadcasters = (apiBroadcasters + competitionBroadcasters)
            .distinctBy { normalizeText(it) }

        // 4. Smart Playlist Search: Classic TV channels (cleaned name vs official broadcasters + EPG) & PPV streams
        val (tvChannels, ppvChannels) = findFavoriteClubSmartChannels(
            match = clubMatch,
            detail = detail,
            officialBroadcasters = officialBroadcasters,
            allChannels = allChannels,
            categories = categories,
            epgPrograms = epgPrograms,
            activePlaylist = activePlaylist
        )

        FavoriteClubMatchResult(
            club = club,
            match = clubMatch,
            detail = detail,
            officialBroadcasters = officialBroadcasters,
            tvChannels = tvChannels,
            ppvChannels = ppvChannels
        )
    }

    private fun fetchTeamNextFixtureFromEspn(
        club: SavedFavoriteClub,
        sportCat: SportCategory
    ): SportsMatchItem? {
        val sportPath = club.espnSportPath.ifBlank { "soccer/eng.1" }
        val leagueSlug = sportPath.substringAfter("/", "eng.1")
        val target = EspnFeedTarget(
            sportCategory = sportCat,
            espnPath = sportPath,
            fallbackLeagueName = club.leagueName.ifBlank { readableLeagueFromSlug(leagueSlug) },
            leagueSlug = leagueSlug
        )

        // Attempt 1: Team details endpoint (`team.nextEvent`)
        val teamUrl = "https://site.api.espn.com/apis/site/v2/sports/$sportPath/teams/${club.teamId}"
        val fromNextEvent = runCatching {
            val req = Request.Builder()
                .url(teamUrl)
                .header("User-Agent", "Mozilla/5.0 DiamondsPlus/2.6")
                .header("Accept", "application/json")
                .build()
            val body = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching null
            val teamObj = JSONObject(body).optJSONObject("team") ?: return@runCatching null
            val nextEvents = teamObj.optJSONArray("nextEvent") ?: return@runCatching null
            val parsed = ArrayList<SportsMatchItem>()
            for (i in 0 until nextEvents.length()) {
                val ev = nextEvents.optJSONObject(i) ?: continue
                parseTeamEventToMatch(ev, target)?.let { parsed.add(it) }
            }
            parsed.firstOrNull { it.isLive }
                ?: parsed.firstOrNull { !it.isFinished }
                ?: parsed.firstOrNull()
        }.getOrNull()

        if (fromNextEvent != null) return fromNextEvent

        // Attempt 2: Team schedule fixtures endpoint
        val schedUrl = "https://site.api.espn.com/apis/site/v2/sports/$sportPath/teams/${club.teamId}/schedule?fixture=true"
        return runCatching {
            val req = Request.Builder()
                .url(schedUrl)
                .header("User-Agent", "Mozilla/5.0 DiamondsPlus/2.6")
                .header("Accept", "application/json")
                .build()
            val body = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching null
            val events = JSONObject(body).optJSONArray("events") ?: return@runCatching null
            val parsed = ArrayList<SportsMatchItem>()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                parseTeamEventToMatch(ev, target)?.let { parsed.add(it) }
            }
            parsed.firstOrNull { it.isLive }
                ?: parsed.filter { !it.isFinished }.minByOrNull { it.startTimeUtcMs }
                ?: parsed.lastOrNull()
        }.getOrNull()
    }

    private fun parseTeamEventToMatch(ev: JSONObject, target: EspnFeedTarget): SportsMatchItem? {
        val eventId = ev.optString("id").trim()
        if (eventId.isBlank()) return null
        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val startMs = parseIsoDateUtcMs(ev.optString("date"))
        val leagueObj = ev.optJSONObject("league")
        val leagueName = leagueObj?.optString("name")?.takeIf { it.isNotBlank() }
            ?: ev.optJSONObject("seasonType")?.optString("name")?.takeIf { it.isNotBlank() && !it.equals("Regular Season", ignoreCase = true) }
            ?: target.fallbackLeagueName
        val leagueSlug = leagueObj?.optString("slug")?.takeIf { it.isNotBlank() } ?: target.leagueSlug
        val effectiveTarget = if (leagueSlug != target.leagueSlug && target.sportCategory == SportCategory.FOOTBALL) {
            target.copy(espnPath = "soccer/$leagueSlug", leagueSlug = leagueSlug, fallbackLeagueName = leagueName)
        } else {
            target
        }
        return parseCompetitionToMatch(
            comp = comp,
            eventId = eventId,
            target = effectiveTarget,
            leagueName = leagueName,
            leagueSlug = leagueSlug,
            fallbackDateMs = startMs
        )
    }

    /**
     * Deeply cleans a raw IPTV playlist channel name so it can be reliably matched against
     * official TV broadcaster names retrieved from the Internet:
     * - Removes country/region prefixes (FR|, UK:, [EN], (AR), ES -, US •, etc.)
     * - Removes quality/codec/FPS/VIP tags (4K, UHD, FHD, HD, SD, HEVC, H265, RAW, 50FPS, VIP, etc.)
     * - Removes punctuation & symbols, normalizes accents, and converts to lowercase.
     */
    fun cleanPlaylistChannelName(rawName: String): String {
        var s = rawName.trim()
        // Strip leading country/region/VIP prefix blocks repeatedly (e.g. "FR | VIP | FHD : Canal+ Foot 4K", "[UK] Sky Sports", "(AR) beIN Sports 1")
        val prefixRegex = Regex(
            """^\s*(?:[\[\(]\s*(?:EN|ENG|UK|GB|US|USA|CA|CAN|AU|AUS|IE|NZ|ZA|AR|ARB|ARA|MENA|KSA|SA|AE|UAE|QA|EG|MA|DZ|TN|FR|FRA|QC|BE|CH|ES|ESP|SP|LAT|MX|PT|IT|DE|NL|TR|GR|RU|PL|VIP|RAW|4K|UHD|FHD|HD|SD|HEVC)\s*[\]\)]\s*[:|\-/•┃★✦]*\s*|(?:EN|ENG|UK|GB|US|USA|CA|CAN|AU|AUS|IE|NZ|ZA|AR|ARB|ARA|MENA|KSA|SA|AE|UAE|QA|EG|MA|DZ|TN|FR|FRA|QC|BE|CH|ES|ESP|SP|LAT|MX|PT|IT|DE|NL|TR|GR|RU|PL|VIP|RAW|4K|UHD|FHD|HD|SD|HEVC)\s*[:|\-/•┃★✦]+\s*|(?:EN|UK|GB|US|CA|AU|IE|NZ|ZA|AR|SA|AE|QA|EG|MA|DZ|TN|FR|BE|CH|ES|SP|MX|PT|IT|DE|NL|TR|GR|RU|PL|VIP|RAW|4K|UHD|FHD|HD|SD|HEVC)\s+)""",
            RegexOption.IGNORE_CASE
        )
        repeat(3) {
            s = s.replace(prefixRegex, "")
        }
        return normalizeText(s)
            .replace(
                Regex("""\b(4k|uhd|fhd|full\s*hd|hd|sd|hevc|h265|h\s*265|h264|h\s*264|raw|vip|backup|bak|50fps|60fps|50f|60f|1080p|720p|2160p|hdr|dolby|atmos|ultra|low|high|hq|direct|live)\b"""),
                " "
            )
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private suspend fun findFavoriteClubSmartChannels(
        match: SportsMatchItem,
        detail: SportsMatchDetail?,
        officialBroadcasters: List<String>,
        allChannels: List<ChannelEntity>,
        categories: List<CategoryEntity>,
        epgPrograms: List<EpgProgramEntity>,
        activePlaylist: SavedPlaylistConfig?
    ): Pair<List<MatchedSportsChannel>, List<MatchedSportsChannel>> = withContext(Dispatchers.Default) {
        if (allChannels.isEmpty()) return@withContext emptyList<MatchedSportsChannel>() to emptyList()

        // Step 1: Run our strict EPG + PPV + Live Xtream EPG probe engine first
        val verifiedMatches = runCatching {
            findMatchingChannelsForMatch(
                match = match,
                detail = detail,
                allChannels = allChannels,
                categories = categories,
                epgPrograms = epgPrograms,
                activePlaylist = activePlaylist,
                allowLiveEpgProbe = true
            )
        }.getOrDefault(emptyList())

        val tvMap = LinkedHashMap<String, MatchedSportsChannel>()
        val ppvMap = LinkedHashMap<String, MatchedSportsChannel>()

        for (vm in verifiedMatches) {
            if (vm.isPpv) {
                ppvMap[vm.channel.id] = vm
            } else {
                tvMap[vm.channel.id] = vm
            }
        }

        val catNameById = categories.associate { it.id to it.name }
        val normCatById = categories.associate { it.id to normalizeText(it.name) }
        val teamTokensA = buildTeamTokens(match.homeTeam, match.homeShort, match.sportCategory)
        val teamTokensB = buildTeamTokens(match.awayTeam, match.awayShort, match.sportCategory)

        val cleanedBroadcasters = officialBroadcasters.mapNotNull { rawB ->
            val clean = cleanBroadcasterToken(normalizeText(rawB))
            if (clean.length >= 3) rawB to clean else null
        }

        // Step 2: Scan full IPTV playlist (M3U / Xtream) with deep name cleaning + PPV club/opponent search
        for (ch in allChannels) {
            val rawCat = catNameById[ch.categoryId].orEmpty()
            val normCat = normCatById[ch.categoryId].orEmpty()
            val cleanedCh = cleanPlaylistChannelName(ch.name)
            if (cleanedCh.isBlank()) continue

            val audioLang = detectAudioLanguage(ch.name, rawCat)
            val isPpv = isPpvOrEventChannel(cleanedCh, normCat)
            val qualityBonus = resolutionQualityBonus(ch.name)

            // 2a) PPV / Live Event search: if PPV/Event channel title or EPG mentions favorite club OR opponent
            if (isPpv) {
                val combinedPpv = "$cleanedCh ${normalizeText(ch.currentProgramTitle)} ${normalizeText(ch.nextProgramTitle)}".trim()
                val hasA = matchesStrongChannelToken(combinedPpv, teamTokensA)
                val hasB = matchesStrongChannelToken(combinedPpv, teamTokensB)
                if (hasA || hasB) {
                    val ppvScore = when {
                        hasA && hasB -> 245 + qualityBonus
                        else -> 185 + qualityBonus
                    }
                    val existing = ppvMap[ch.id]
                    if (existing == null || ppvScore > existing.confidenceScore) {
                        ppvMap[ch.id] = MatchedSportsChannel(
                            channel = ch,
                            matchReason = if (hasA && hasB) "PPV Event · Both Teams" else "PPV / Live Event",
                            epgProgramTitle = ch.currentProgramTitle,
                            confidenceScore = ppvScore,
                            audioLanguage = audioLang,
                            isPpv = true
                        )
                    }
                }
                continue
            }

            // 2b) Non-PPV dedicated event channel carrying both teams in title -> include in PPV/Events bucket
            val titleHasA = matchesStrongChannelToken(cleanedCh, teamTokensA)
            val titleHasB = matchesStrongChannelToken(cleanedCh, teamTokensB)
            if (titleHasA && titleHasB) {
                val evScore = 230 + qualityBonus
                val existing = ppvMap[ch.id]
                if (existing == null || evScore > existing.confidenceScore) {
                    ppvMap[ch.id] = MatchedSportsChannel(
                        channel = ch,
                        matchReason = "Live Event Stream",
                        epgProgramTitle = ch.currentProgramTitle,
                        confidenceScore = evScore,
                        audioLanguage = audioLang,
                        isPpv = true
                    )
                }
                continue
            }

            // 2c) Classic TV channel matching against official broadcasters retrieved from Internet
            if (ch.id !in tvMap && cleanedBroadcasters.isNotEmpty()) {
                val matchedBroadcaster = matchCleanedChannelToBroadcaster(cleanedCh, normCat, cleanedBroadcasters)
                if (matchedBroadcaster != null) {
                    val (officialLabel, matchPoints) = matchedBroadcaster
                    val isSportsCat = isSportsChannelOrCategory(cleanedCh, normCat)
                    val score = matchPoints + (if (isSportsCat) 15 else 0) + qualityBonus
                    tvMap[ch.id] = MatchedSportsChannel(
                        channel = ch,
                        matchReason = "Official TV · $officialLabel",
                        epgProgramTitle = ch.currentProgramTitle,
                        confidenceScore = score,
                        audioLanguage = audioLang,
                        isPpv = false
                    )
                }
            }
        }

        val comparator = compareBy<MatchedSportsChannel>({ it.audioLanguage.rank })
            .thenByDescending { it.confidenceScore }
            .thenBy { it.channel.name }

        val sortedTv = tvMap.values.sortedWith(comparator).take(35)
        val sortedPpv = ppvMap.values.sortedWith(comparator).take(25)
        sortedTv to sortedPpv
    }

    private fun matchCleanedChannelToBroadcaster(
        cleanedChannelName: String,
        normCategory: String,
        officialBroadcasters: List<Pair<String, String>>
    ): Pair<String, Int>? {
        var best: Pair<String, Int>? = null
        for ((displayLabel, cleanB) in officialBroadcasters) {
            val score = when {
                cleanedChannelName == cleanB -> 150
                containsTokenWord(cleanedChannelName, cleanB) -> 135
                cleanB.length >= 4 && cleanB in cleanedChannelName -> 125
                matchesBroadcasterAlias(cleanB, cleanedChannelName) -> 110
                else -> 0
            }
            if (score > 0) {
                // Exclude non-sports news/kids/cinema channels that happen to share "sky" or "canal"
                if (isNonSportsFalsePositive(cleanedChannelName, normCategory)) continue
                if (best == null || score > best.second) {
                    best = displayLabel to score
                }
            }
        }
        return best
    }

    private fun isNonSportsFalsePositive(cleanedCh: String, normCat: String): Boolean {
        val badTokens = listOf(
            "cinema", "movie", "film", "kids", "junior", "cartoon", "disney", "news", "meteo",
            "music", "comedy", "crime", "documentary", "nature", "history", "series", "drama", "cooking"
        )
        return badTokens.any { it in cleanedCh || it in normCat }
    }

    private fun officialDisplayBroadcastersForLeague(
        cat: SportCategory,
        slug: String,
        leagueName: String
    ): List<String> {
        val normLeague = leagueName.lowercase(Locale.US)
        return when (cat) {
            SportCategory.FOOTBALL -> when {
                slug == "eng.1" || "premier league" in normLeague ->
                    listOf("Sky Sports", "TNT Sports", "beIN Sports", "Canal+", "Peacock", "USA Network", "SuperSport", "Optus Sport", "DAZN")
                slug == "esp.1" || "laliga" in normLeague || "la liga" in normLeague ->
                    listOf("Movistar LaLiga", "DAZN", "beIN Sports", "ESPN+", "ESPN Deportes", "Premier Sports", "Canal+")
                slug == "ita.1" || "serie a" in normLeague ->
                    listOf("DAZN", "Sky Sport", "beIN Sports", "TNT Sports", "Paramount+", "Arena Sport")
                slug == "ger.1" || "bundesliga" in normLeague ->
                    listOf("Sky Sport", "DAZN", "beIN Sports", "ESPN+")
                slug == "fra.1" || "ligue 1" in normLeague ->
                    listOf("DAZN", "beIN Sports", "Ligue 1", "Canal+")
                slug == "ksa.1" || "saudi" in normLeague ->
                    listOf("SSC", "Canal+", "DAZN", "Fox Sports")
                slug == "por.1" || "portugal" in normLeague ->
                    listOf("Sport TV", "beIN Sports")
                "champions" in normLeague || "europa" in normLeague || "conference" in normLeague ->
                    listOf("beIN Sports", "Canal+", "TNT Sports", "Movistar", "DAZN", "Sky Sport", "Paramount+", "RMC Sport")
                else ->
                    listOf("beIN Sports", "Sky Sports", "Canal+", "DAZN", "TNT Sports", "ESPN", "SSC")
            }
            SportCategory.NBA -> listOf("NBA TV", "ESPN", "TNT", "beIN Sports", "Sky Sports NBA", "Movistar", "ABC")
            SportCategory.TENNIS -> listOf("Eurosport", "Sky Sports Tennis", "beIN Sports", "ESPN", "Tennis Channel")
            SportCategory.COMBAT -> listOf("DAZN", "TNT Sports", "ESPN+", "RMC Sport", "Sky Sports", "beIN Sports")
            SportCategory.US_PRO -> listOf("NFL Network", "NHL Network", "ESPN", "Fox Sports", "CBS Sports", "NBC", "Sky Sports")
        }
    }

    private fun leagueDefaultBroadcasters(cat: SportCategory, slug: String, leagueName: String): List<String> {
        val normLeague = leagueName.lowercase()
        return when (cat) {
            SportCategory.FOOTBALL -> when {
                slug == "eng.1" || "premier league" in normLeague ->
                    listOf("sky sport", "premier league", "tnt sport", "canal+", "bein sport", "usa network", "supersport", "optus", "dazn", "peacock", "ssc")
                slug == "esp.1" || "laliga" in normLeague || "la liga" in normLeague ->
                    listOf("bein sport", "dazn", "laliga", "movistar", "espn", "premier sports", "canal+")
                slug == "ita.1" || "serie a" in normLeague ->
                    listOf("dazn", "sky sport", "bein sport", "tnt sport", "paramount", "arena sport")
                slug == "ger.1" || "bundesliga" in normLeague ->
                    listOf("sky sport", "dazn", "bein sport", "espn")
                slug == "fra.1" || "ligue 1" in normLeague ->
                    listOf("dazn", "bein sport", "ligue 1", "canal+")
                slug == "ksa.1" || "saudi" in normLeague ->
                    listOf("ssc", "canal+", "dazn", "fox")
                slug == "por.1" || "portugal" in normLeague ->
                    listOf("sport tv", "bein sport")
                "champions" in normLeague || "europa" in normLeague ->
                    listOf("bein sport", "canal+", "tnt sport", "rmc sport", "movistar", "dazn", "sky sport", "paramount")
                else -> listOf("bein sport", "sky sport", "canal+", "dazn", "tnt sport", "espn", "eurosport", "ssc", "sport tv")
            }
            SportCategory.NBA -> listOf("nba tv", "espn", "tnt", "bein sport", "sky sports nba", "movistar", "dazn", "abc")
            SportCategory.TENNIS -> listOf("eurosport", "tennis", "sky sports tennis", "bein sport", "espn", "movistar")
            SportCategory.COMBAT -> listOf("dazn", "ufc", "ppv", "rmc sport", "tnt sport", "espn", "sky sports", "bein sport", "box")
            SportCategory.US_PRO -> listOf("nfl", "nhl", "espn", "fox", "cbs", "nbc", "sky sports", "tnt")
        }
    }
}
