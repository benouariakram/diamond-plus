package com.diamondplus.player.data.remote

import android.net.Uri
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

fun formatCompactCount(count: Int): String {
    return if (count >= 1000) {
        String.format(Locale.US, "%.1fk+", count / 1000.0)
    } else {
        count.toString()
    }
}

data class XtreamServerAccountInfo(
    val serverBaseUrl: String = "",
    val status: String = "",
    val expDateEpochSec: Long = 0L,
    val isTrial: Boolean = false,
    val activeConnections: Int = 1,
    val maxConnections: Int = 1,
    val expiresDisplay: String = "Unlimited",
    val username: String = "",
    val createdAtEpochSec: Long = 0L
)

data class CatalogBundle(
    val liveCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
    val firstLiveChannel: ChannelEntity?,
    val accountInfo: XtreamServerAccountInfo?,
    val summary: String,
    val detectedEpgUrl: String = ""
)

data class VodRichDetail(
    val title: String = "",
    val synopsis: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: String = "",
    val releaseYear: String = "",
    val duration: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val country: String = "",
    val qualityInfo: String = "",
    val trailerYoutubeId: String = "",
    val streamUrl: String = ""
)

data class SeriesRichDetail(
    val title: String = "",
    val synopsis: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: String = "",
    val releaseYear: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val trailerYoutubeId: String = "",
    val episodes: List<SeriesEpisodeItem> = emptyList()
)

data class CatalogImportSummary(
    val liveCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
    val detectedEpgUrl: String = "",
    val summary: String
)

data class SeriesEpisodeItem(
    val id: String,
    val seasonNumber: String,
    val episodeNum: String,
    val title: String,
    val thumbnailUrl: String = "",
    val duration: String = "",
    val plot: String = "",
    val streamUrl: String
)

data class SeriesFullDetails(
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val plot: String = "",
    val rating: String = "",
    val releaseYear: String = "",
    val duration: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val trailerUrl: String = "",
    val episodes: List<SeriesEpisodeItem> = emptyList()
)

@Singleton
class M3uParser @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val mediaDao: DiamondMediaDao,
    private val epgManager: EpgManager
) {
    private val epgSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var lastLoadedPlaylist: SavedPlaylistConfig? = null
    @Volatile private var lastTmdbKey: String = ""
    private val tvgIdRegex = Regex("""tvg-id=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val tvgLogoRegex = Regex("""tvg-logo=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val tvgNameRegex = Regex("""tvg-name=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val groupTitleRegex = Regex("""group-title=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val urlTvgRegex = Regex("""(?:url-tvg|x-tvg-url)=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val tvgRecRegex = Regex("""tvg-rec=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val catchupDaysRegex = Regex("""catchup-days=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val catchupSourceRegex = Regex("""catchup-source=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val catchupAttrRegex = Regex("""catchup=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val seriesEpisodeRegex = Regex("""(?i)(S\d{1,2}\s*E\d{1,2}|Season\s*\d+|Saison\s*\d+|Episode\s*\d+)""")
    private val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

    private val userAgents = listOf(
        "VLC/3.0.20 LibVLC/3.0.20",
        "IPTVSmartersPlayer",
        "Mozilla/5.0 (Linux; Android 13; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    )

    companion object {
        private const val BATCH_SIZE = 2000

        fun isAdultCategoryName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.contains("adult") ||
                lower.contains("xxx") ||
                lower.contains("18+") ||
                lower.contains("+18") ||
                lower.contains("porn") ||
                lower.contains("erotic") ||
                lower.contains("for adults")
        }
    }

    private fun normalizeUrlScheme(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun normalizeExtension(rawExt: String?): String {
        val cleaned = rawExt.orEmpty().trim().removePrefix(".").lowercase()
        return when (cleaned) {
            "mp4", "mkv", "avi", "ts", "mov", "m4v", "webm", "flv", "m3u8" -> cleaned
            else -> "mp4"
        }
    }

    private fun buildTrailerUrl(rawTrailer: String): String {
        val trimmed = rawTrailer.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        return "https://www.youtube.com/watch?v=$trimmed"
    }

    /**
     * Unlimited streaming ingestion directly into Room DB using batches of 2,000 rows.
     * Supports 50,000+ Live channels, Movies (VOD), and Series without OOM or UI freezes.
     */
    suspend fun syncPlaylistIntoRoom(
        config: SavedPlaylistConfig,
        preferredStreamFormat: String = "ts",
        favoriteChannelIds: Set<String> = emptySet(),
        favoriteVodIds: Set<String> = emptySet(),
        onProgress: (stepIndex: Int, progressPct: Int, message: String) -> Unit = { _, _, _ -> }
    ): CatalogImportSummary = withContext(Dispatchers.IO) {
        val liveExt = if (preferredStreamFormat.equals("m3u8", ignoreCase = true)) "m3u8" else "ts"

        if (config.type.equals("xtream", ignoreCase = true)) {
            return@withContext ingestXtreamIntoRoom(
                rawServerUrl = normalizeUrlScheme(config.serverUrl),
                username = config.username,
                password = config.password,
                playlistName = config.name,
                liveExt = liveExt,
                favoriteChannelIds = favoriteChannelIds,
                favoriteVodIds = favoriteVodIds,
                onProgress = onProgress
            )
        }

        val cleanUrl = normalizeUrlScheme(config.m3uUrl)
        if (cleanUrl.isBlank()) {
            throw IllegalArgumentException("URL M3U vide.")
        }

        // Smart Xtream detection: if user pasted an Xtream get.php M3U link, prefer streaming Xtream API first
        val extractedXtream = tryExtractXtreamFromM3uUrl(cleanUrl)
        if (extractedXtream != null) {
            val xtreamAttempt = runCatching {
                ingestXtreamIntoRoom(
                    rawServerUrl = extractedXtream.first,
                    username = extractedXtream.second,
                    password = extractedXtream.third,
                    playlistName = config.name,
                    liveExt = liveExt,
                    favoriteChannelIds = favoriteChannelIds,
                    favoriteVodIds = favoriteVodIds,
                    onProgress = onProgress
                )
            }.getOrNull()

            if (xtreamAttempt != null &&
                (xtreamAttempt.liveCount > 0 || xtreamAttempt.movieCount > 0 || xtreamAttempt.seriesCount > 0)
            ) {
                return@withContext xtreamAttempt
            }
        }

        ingestM3uStreamIntoRoom(
            m3uUrl = cleanUrl,
            explicitEpgUrl = config.epgUrl,
            playlistName = config.name,
            favoriteChannelIds = favoriteChannelIds,
            favoriteVodIds = favoriteVodIds,
            onProgress = onProgress
        )
    }

    /**
     * High-level playlist loader returning Room-backed counts, first channel,
     * Xtream server account metadata, and triggering XMLTV background EPG caching.
     * When [useCachedRoomIfAvailable] is true and Room already has the catalog for this playlist,
     * skips re-downloading 100,000+ items on every app launch so Mi Box TV opens in <1 second.
     */
    suspend fun loadPlaylistBundle(
        config: SavedPlaylistConfig,
        preferredStreamFormat: String = "ts",
        tmdbApiKey: String = "",
        favoriteChannelIds: Set<String> = emptySet(),
        favoriteVodIds: Set<String> = emptySet(),
        useCachedRoomIfAvailable: Boolean = false,
        onProgress: (stepIndex: Int, progressPct: Int) -> Unit = { _, _ -> }
    ): CatalogBundle = withContext(Dispatchers.IO) {
        lastLoadedPlaylist = config
        if (tmdbApiKey.isNotBlank()) lastTmdbKey = tmdbApiKey

        onProgress(1, 30)
        val accountInfo = fetchXtreamAccountInfo(config)

        if (useCachedRoomIfAvailable) {
            val cachedLive = mediaDao.getChannelsCount()
            val cachedMovies = mediaDao.getVodCount("movie")
            val cachedSeries = mediaDao.getVodCount("series")
            if (cachedLive > 0 || cachedMovies > 0 || cachedSeries > 0) {
                onProgress(4, 96)
                val firstChannel = mediaDao.getSampleChannels(1).firstOrNull()
                val summary = "$cachedLive chaînes · $cachedMovies films · $cachedSeries séries"
                return@withContext CatalogBundle(
                    liveCount = cachedLive,
                    movieCount = cachedMovies,
                    seriesCount = cachedSeries,
                    firstLiveChannel = firstChannel,
                    accountInfo = accountInfo,
                    summary = summary,
                    detectedEpgUrl = config.epgUrl
                )
            }
        }

        val importSummary = syncPlaylistIntoRoom(
            config = config,
            preferredStreamFormat = preferredStreamFormat,
            favoriteChannelIds = favoriteChannelIds,
            favoriteVodIds = favoriteVodIds,
            onProgress = { step, pct, _ -> onProgress(step, pct) }
        )

        val effectiveEpg = config.epgUrl.trim().ifBlank { importSummary.detectedEpgUrl }
        if (effectiveEpg.isNotBlank()) {
            epgSyncScope.launch {
                runCatching { epgManager.syncXmltvIntoRoom(effectiveEpg) }
            }
        }

        val firstChannel = mediaDao.getSampleChannels(1).firstOrNull()

        CatalogBundle(
            liveCount = importSummary.liveCount,
            movieCount = importSummary.movieCount,
            seriesCount = importSummary.seriesCount,
            firstLiveChannel = firstChannel,
            accountInfo = accountInfo,
            summary = importSummary.summary,
            detectedEpgUrl = effectiveEpg
        )
    }

    suspend fun fetchChannelEpg(
        channel: ChannelEntity,
        accountInfo: XtreamServerAccountInfo?,
        epgOffsetHours: Int,
        activePlaylist: SavedPlaylistConfig? = lastLoadedPlaylist
    ): EpgNowNext {
        val fallbackConfig = activePlaylist ?: accountInfo?.let { info ->
            SavedPlaylistConfig(
                id = "epg_tmp",
                name = "Live",
                type = "xtream",
                serverUrl = info.serverBaseUrl
            )
        }
        return epgManager.resolveNowNext(channel, fallbackConfig, epgOffsetHours)
    }

    suspend fun fetchXtreamVodDetail(
        vod: VodEntity,
        accountInfo: XtreamServerAccountInfo?,
        activePlaylist: SavedPlaylistConfig? = lastLoadedPlaylist,
        tmdbApiKey: String = lastTmdbKey
    ): VodRichDetail {
        val effectivePlaylist = activePlaylist ?: accountInfo?.let {
            SavedPlaylistConfig(id = "tmp", name = "Vod", type = "xtream", serverUrl = it.serverBaseUrl)
        }
        val enriched = fetchVodFullDetails(vod, effectivePlaylist, tmdbApiKey)
        return VodRichDetail(
            title = enriched.title,
            synopsis = enriched.synopsis,
            posterUrl = enriched.posterUrl,
            backdropUrl = enriched.backdropUrl,
            rating = enriched.rating,
            releaseYear = enriched.releaseYear,
            duration = enriched.duration,
            genre = enriched.genre,
            director = enriched.director,
            cast = enriched.cast,
            qualityInfo = enriched.containerExtension.uppercase(),
            trailerYoutubeId = enriched.trailerUrl,
            streamUrl = enriched.streamUrl
        )
    }

    suspend fun fetchXtreamSeriesDetail(
        vod: VodEntity,
        tmdbApiKey: String = lastTmdbKey
    ): SeriesRichDetail {
        val full = fetchSeriesFullDetails(vod, tmdbApiKey)
        return SeriesRichDetail(
            title = vod.title,
            synopsis = full.plot,
            posterUrl = full.posterUrl,
            backdropUrl = full.backdropUrl,
            rating = full.rating,
            releaseYear = full.releaseYear,
            genre = full.genre,
            director = full.director,
            cast = full.cast,
            trailerYoutubeId = full.trailerUrl,
            episodes = full.episodes
        )
    }

    suspend fun measureServerLatencyMs(rawUrl: String): Long = withContext(Dispatchers.IO) {
        val normalized = normalizeUrlScheme(rawUrl)
        if (normalized.isBlank()) return@withContext -1L
        val start = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url(normalized)
                .head()
                .header("User-Agent", userAgents.first())
                .build()
            okHttpClient.newCall(req).execute().use { _ ->
                (System.currentTimeMillis() - start).coerceAtLeast(1L)
            }
        }.getOrElse { -1L }
    }

    suspend fun refreshXtreamAccountInfo(config: SavedPlaylistConfig): XtreamServerAccountInfo? =
        withContext(Dispatchers.IO) {
            fetchXtreamAccountInfo(config)
        }

    private fun fetchXtreamAccountInfo(config: SavedPlaylistConfig): XtreamServerAccountInfo? {
        val creds = if (config.type.equals("xtream", ignoreCase = true)) {
            val base = normalizeUrlScheme(config.serverUrl).trimEnd('/')
            if (base.isBlank() || config.username.isBlank()) null
            else Triple(base, config.username.trim(), config.password.trim())
        } else {
            tryExtractXtreamFromM3uUrl(normalizeUrlScheme(config.m3uUrl))
        } ?: return null

        val url = "${creds.first}/player_api.php?username=${Uri.encode(creds.second)}&password=${Uri.encode(creds.third)}"
        return runCatching {
            okHttpClient.newCall(Request.Builder().url(url).header("User-Agent", userAgents.first()).build()).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string().orEmpty()
                val root = JsonParser.parseString(body).asJsonObject
                val userInfo = root.getAsJsonObject("user_info") ?: return@use null
                val status = userInfo.get("status")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val expEpoch = userInfo.get("exp_date")?.takeIf { !it.isJsonNull }?.asString?.toLongOrNull() ?: 0L
                val createdEpoch = userInfo.get("created_at")?.takeIf { !it.isJsonNull }?.asString?.toLongOrNull() ?: 0L
                val isTrial = userInfo.get("is_trial")?.takeIf { !it.isJsonNull }?.asString == "1"
                val activeConns = userInfo.get("active_cons")?.takeIf { !it.isJsonNull }?.asString?.toIntOrNull() ?: 0
                val maxConns = userInfo.get("max_connections")?.takeIf { !it.isJsonNull }?.asString?.toIntOrNull() ?: 1

                val expiresDisplay = if (expEpoch <= 0L) {
                    "Unlimited"
                } else {
                    val nowSec = System.currentTimeMillis() / 1000L
                    if (expEpoch <= nowSec) {
                        "Expired"
                    } else {
                        val remainingSec = expEpoch - nowSec
                        val days = remainingSec / 86400L
                        val hours = (remainingSec % 86400L) / 3600L
                        if (days > 0) "${days}d ${hours}h" else "${hours}h"
                    }
                }

                XtreamServerAccountInfo(
                    serverBaseUrl = creds.first,
                    status = status,
                    expDateEpochSec = expEpoch,
                    isTrial = isTrial,
                    activeConnections = activeConns,
                    maxConnections = maxConns.coerceAtLeast(1),
                    expiresDisplay = expiresDisplay,
                    username = creds.second,
                    createdAtEpochSec = createdEpoch
                )
            }
        }.getOrNull()
    }

    private fun tryExtractXtreamFromM3uUrl(url: String): Triple<String, String, String>? {
        return runCatching {
            val uri = Uri.parse(url)
            val path = uri.path.orEmpty().lowercase()
            if (!path.contains("get.php")) return null
            val user = uri.getQueryParameter("username")?.trim().orEmpty()
            val pass = uri.getQueryParameter("password")?.trim().orEmpty()
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            if (user.isBlank() || pass.isBlank()) return null
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            Triple("$scheme://$host$portPart", user, pass)
        }.getOrNull()
    }

    private suspend fun ingestM3uStreamIntoRoom(
        m3uUrl: String,
        explicitEpgUrl: String,
        playlistName: String,
        favoriteChannelIds: Set<String>,
        favoriteVodIds: Set<String>,
        onProgress: (Int, Int, String) -> Unit
    ): CatalogImportSummary {
        var lastError: Exception? = null
        for (ua in userAgents) {
            try {
                return streamParseM3uWithUa(
                    m3uUrl = m3uUrl,
                    explicitEpgUrl = explicitEpgUrl,
                    playlistName = playlistName,
                    userAgent = ua,
                    favoriteChannelIds = favoriteChannelIds,
                    favoriteVodIds = favoriteVodIds,
                    onProgress = onProgress
                )
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Impossible de lire le fichier M3U.")
    }

    private suspend fun streamParseM3uWithUa(
        m3uUrl: String,
        explicitEpgUrl: String,
        playlistName: String,
        userAgent: String,
        favoriteChannelIds: Set<String>,
        favoriteVodIds: Set<String>,
        onProgress: (Int, Int, String) -> Unit
    ): CatalogImportSummary {
        val request = Request.Builder()
            .url(m3uUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .build()

        mediaDao.clearCatalogTables()

        val liveBatch = ArrayList<ChannelEntity>(BATCH_SIZE)
        val vodBatch = ArrayList<VodEntity>(BATCH_SIZE)
        val liveGroups = LinkedHashSet<String>()
        val movieGroups = LinkedHashSet<String>()
        val seriesGroups = LinkedHashSet<String>()

        var liveCount = 0
        var movieCount = 0
        var seriesCount = 0
        var totalIndex = 0
        var detectedEpgUrl = explicitEpgUrl.trim()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erreur serveur M3U : HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream()
                ?: throw IllegalStateException("Réponse M3U vide.")

            BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8), 128 * 1024).use { reader ->
                var pendingTvgId = ""
                var pendingLogo = ""
                var pendingGroup = "Général"
                var pendingName = ""
                var pendingHasCatchup = false
                var pendingCatchupDays = 0
                var pendingCatchupSource = ""
                var hasExtInf = false

                var line: String? = reader.readLine()
                while (line != null) {
                    val trimmed = line.replace("\uFEFF", "").trim()
                    when {
                        trimmed.startsWith("#EXTM3U", ignoreCase = true) -> {
                            if (detectedEpgUrl.isBlank()) {
                                detectedEpgUrl = urlTvgRegex.find(trimmed)?.groupValues?.get(1).orEmpty().trim()
                            }
                        }
                        trimmed.startsWith("#EXTINF", ignoreCase = true) -> {
                            pendingTvgId = tvgIdRegex.find(trimmed)?.groupValues?.get(1).orEmpty().trim()
                            pendingLogo = tvgLogoRegex.find(trimmed)?.groupValues?.get(1).orEmpty().trim()
                            pendingGroup = groupTitleRegex.find(trimmed)?.groupValues?.get(1)
                                ?.trim()
                                ?.takeIf { it.isNotBlank() } ?: "Général"
                            val recVal = tvgRecRegex.find(trimmed)?.groupValues?.get(1)?.trim()?.toIntOrNull() ?: 0
                            val daysVal = catchupDaysRegex.find(trimmed)?.groupValues?.get(1)?.trim()?.toIntOrNull() ?: 0
                            val catchupAttr = catchupAttrRegex.find(trimmed)?.groupValues?.get(1)?.trim().orEmpty()
                            pendingCatchupSource = catchupSourceRegex.find(trimmed)?.groupValues?.get(1)?.trim().orEmpty()
                            pendingCatchupDays = maxOf(recVal, daysVal).coerceIn(0, 30)
                            pendingHasCatchup = pendingCatchupDays > 0 ||
                                pendingCatchupSource.isNotBlank() ||
                                (catchupAttr.isNotBlank() && !catchupAttr.equals("none", ignoreCase = true) && catchupAttr != "0")
                            val afterComma = trimmed.substringAfterLast(",", "").trim()
                            val tvgName = tvgNameRegex.find(trimmed)?.groupValues?.get(1).orEmpty().trim()
                            pendingName = afterComma.ifBlank { tvgName.ifBlank { "Chaîne sans nom" } }
                            hasExtInf = true
                        }
                        trimmed.startsWith("#EXTGRP:", ignoreCase = true) -> {
                            val extGrp = trimmed.substringAfter(":").trim()
                            if (extGrp.isNotBlank()) pendingGroup = extGrp
                        }
                        hasExtInf && trimmed.isNotEmpty() && !trimmed.startsWith("#") -> {
                            if (trimmed.startsWith("http://", ignoreCase = true) ||
                                trimmed.startsWith("https://", ignoreCase = true) ||
                                trimmed.startsWith("rtmp://", ignoreCase = true) ||
                                trimmed.startsWith("rtsp://", ignoreCase = true)
                            ) {
                                val lowerUrl = trimmed.lowercase()
                                val lowerGroup = pendingGroup.lowercase()
                                val urlNoQuery = lowerUrl.substringBefore("?")

                                val isSeries = lowerUrl.contains("/series/") ||
                                    seriesEpisodeRegex.containsMatchIn(pendingName) ||
                                    lowerGroup.contains("series") ||
                                    lowerGroup.contains("séries") ||
                                    lowerGroup.contains("série") ||
                                    lowerGroup.contains("مسلسلات")

                                val hasVideoExt = urlNoQuery.endsWith(".mp4") ||
                                    urlNoQuery.endsWith(".mkv") ||
                                    urlNoQuery.endsWith(".avi") ||
                                    urlNoQuery.endsWith(".mov") ||
                                    urlNoQuery.endsWith(".m4v") ||
                                    urlNoQuery.endsWith(".webm") ||
                                    urlNoQuery.endsWith(".flv")

                                val isMovieGroup = lowerUrl.contains("/movie/") ||
                                    lowerGroup.contains("vod") ||
                                    lowerGroup.contains("movie") ||
                                    lowerGroup.contains("film") ||
                                    lowerGroup.contains("cinema") ||
                                    lowerGroup.contains("cinéma") ||
                                    lowerGroup.contains("أفلام")

                                val isMovie = !isSeries && (hasVideoExt || isMovieGroup)
                                val extractedYear = yearRegex.find(pendingName)?.groupValues?.get(1).orEmpty()

                                when {
                                    isSeries -> {
                                        val serId = "m3u_ser_$totalIndex"
                                        seriesGroups.add(pendingGroup)
                                        vodBatch.add(
                                            VodEntity(
                                                id = serId,
                                                title = pendingName,
                                                mediaType = "series",
                                                categoryId = pendingGroup,
                                                posterUrl = pendingLogo,
                                                backdropUrl = pendingLogo,
                                                synopsis = "Catégorie : $pendingGroup",
                                                rating = "8.4",
                                                releaseYear = extractedYear,
                                                genre = pendingGroup,
                                                cast = playlistName,
                                                streamUrl = trimmed,
                                                isFavorite = serId in favoriteVodIds,
                                                containerExtension = normalizeExtension(urlNoQuery.substringAfterLast(".", "mp4"))
                                            )
                                        )
                                        seriesCount++
                                    }
                                    isMovie -> {
                                        val movId = "m3u_mov_$totalIndex"
                                        movieGroups.add(pendingGroup)
                                        vodBatch.add(
                                            VodEntity(
                                                id = movId,
                                                title = pendingName,
                                                mediaType = "movie",
                                                categoryId = pendingGroup,
                                                posterUrl = pendingLogo,
                                                backdropUrl = pendingLogo,
                                                synopsis = "Catégorie : $pendingGroup",
                                                rating = "8.2",
                                                releaseYear = extractedYear,
                                                genre = pendingGroup,
                                                cast = playlistName,
                                                streamUrl = trimmed,
                                                isFavorite = movId in favoriteVodIds,
                                                containerExtension = normalizeExtension(urlNoQuery.substringAfterLast(".", "mp4"))
                                            )
                                        )
                                        movieCount++
                                    }
                                    else -> {
                                        val chId = "m3u_live_$totalIndex"
                                        liveGroups.add(pendingGroup)
                                        liveBatch.add(
                                            ChannelEntity(
                                                id = chId,
                                                name = pendingName,
                                                categoryId = pendingGroup,
                                                logoUrl = pendingLogo,
                                                streamUrl = trimmed,
                                                epgChannelId = pendingTvgId,
                                                currentProgramTitle = pendingGroup,
                                                nextProgramTitle = playlistName,
                                                isFavorite = chId in favoriteChannelIds,
                                                hasCatchup = pendingHasCatchup,
                                                catchupDays = if (pendingHasCatchup) pendingCatchupDays.coerceAtLeast(7) else 0,
                                                catchupSource = pendingCatchupSource
                                            )
                                        )
                                        liveCount++
                                    }
                                }

                                totalIndex++
                                if (liveBatch.size >= BATCH_SIZE) {
                                    mediaDao.upsertChannels(liveBatch.toList())
                                    liveBatch.clear()
                                    onProgress(2, 62, "$liveCount chaînes · $movieCount films · $seriesCount séries...")
                                }
                                if (vodBatch.size >= BATCH_SIZE) {
                                    mediaDao.upsertVodItems(vodBatch.toList())
                                    vodBatch.clear()
                                    onProgress(3, 78, "$liveCount chaînes · $movieCount films · $seriesCount séries...")
                                }
                            }
                            hasExtInf = false
                        }
                    }
                    line = reader.readLine()
                }
            }
        }

        if (liveBatch.isNotEmpty()) mediaDao.upsertChannels(liveBatch)
        if (vodBatch.isNotEmpty()) mediaDao.upsertVodItems(vodBatch)

        if (liveCount == 0 && movieCount == 0 && seriesCount == 0) {
            throw IllegalStateException("Aucune chaîne ni VOD trouvée dans ce lien M3U.")
        }

        val cleanCats = ArrayList<CategoryEntity>()
        if (liveCount > 0) {
            cleanCats.add(CategoryEntity("ALL", "Toutes ($liveCount)", "live", false))
            cleanCats.add(CategoryEntity("FAV", "★ Favoris", "live", false))
            liveGroups.forEach { g -> cleanCats.add(CategoryEntity(g, g, "live", isAdultCategoryName(g))) }
        }
        if (movieCount > 0) {
            cleanCats.add(CategoryEntity("VOD_ALL", "Tous les Films ($movieCount)", "vod", false))
            cleanCats.add(CategoryEntity("VOD_FAV", "★ Favoris", "vod", false))
            movieGroups.forEach { g -> cleanCats.add(CategoryEntity(g, g, "vod", isAdultCategoryName(g))) }
        }
        if (seriesCount > 0) {
            cleanCats.add(CategoryEntity("SER_ALL", "Toutes les Séries ($seriesCount)", "series", false))
            cleanCats.add(CategoryEntity("SER_FAV", "★ Favoris", "series", false))
            seriesGroups.forEach { g -> cleanCats.add(CategoryEntity(g, g, "series", isAdultCategoryName(g))) }
        }
        mediaDao.upsertCategories(cleanCats)

        val summary = "$liveCount chaînes · $movieCount films · $seriesCount séries"
        onProgress(4, 92, summary)
        return CatalogImportSummary(
            liveCount = liveCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            detectedEpgUrl = detectedEpgUrl,
            summary = summary
        )
    }

    /**
     * Streaming Xtream Codes API importer using Gson JsonReader so even 100,000+ Live / Movies / Series
     * never exceed RAM and commit in batches of 2,000 rows directly into Room.
     */
    private suspend fun ingestXtreamIntoRoom(
        rawServerUrl: String,
        username: String,
        password: String,
        playlistName: String,
        liveExt: String,
        favoriteChannelIds: Set<String>,
        favoriteVodIds: Set<String>,
        onProgress: (Int, Int, String) -> Unit
    ): CatalogImportSummary {
        val baseUrl = normalizeUrlScheme(rawServerUrl).trimEnd('/')
        val encodedUser = Uri.encode(username.trim())
        val encodedPass = Uri.encode(password.trim())
        val apiBase = "$baseUrl/player_api.php?username=$encodedUser&password=$encodedPass"

        mediaDao.clearCatalogTables()

        fun readObjectAsMap(reader: JsonReader): Map<String, String> {
            val map = HashMap<String, String>(16)
            reader.beginObject()
            while (reader.hasNext()) {
                val key = reader.nextName()
                when (reader.peek()) {
                    JsonToken.STRING -> map[key] = reader.nextString()
                    JsonToken.NUMBER -> map[key] = reader.nextString()
                    JsonToken.BOOLEAN -> map[key] = reader.nextBoolean().toString()
                    JsonToken.NULL -> reader.nextNull()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            return map
        }

        suspend fun streamJsonArrayAction(
            action: String,
            onItem: suspend (Map<String, String>) -> Unit
        ) {
            val req = Request.Builder()
                .url("$apiBase&action=$action")
                .header("User-Agent", userAgents.first())
                .build()
            runCatching {
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return
                    val stream = res.body?.byteStream() ?: return
                    JsonReader(BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024)).use { jr ->
                        jr.isLenient = true
                        if (jr.peek() != JsonToken.BEGIN_ARRAY) return
                        jr.beginArray()
                        while (jr.hasNext()) {
                            if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                onItem(readObjectAsMap(jr))
                            } else {
                                jr.skipValue()
                            }
                        }
                        jr.endArray()
                    }
                }
            }
        }

        // 1. Live Categories + Unlimited Live Streams
        onProgress(2, 42, "Chargement des chaînes Live TV...")
        val liveCatMap = LinkedHashMap<String, String>()
        streamJsonArrayAction("get_live_categories") { obj ->
            val id = obj["category_id"].orEmpty().trim()
            val name = obj["category_name"].orEmpty().trim().ifBlank { "Live TV" }
            if (id.isNotBlank()) liveCatMap[id] = name
        }

        val liveBatch = ArrayList<ChannelEntity>(BATCH_SIZE)
        var liveCount = 0
        streamJsonArrayAction("get_live_streams") { obj ->
            val streamId = obj["stream_id"].orEmpty().trim()
            if (streamId.isNotBlank()) {
                val catId = obj["category_id"].orEmpty().trim().ifBlank { "GENERAL" }
                val catName = liveCatMap[catId] ?: "Live TV"
                val chId = "xt_live_${streamId}_$liveCount"
                val tvArchive = obj["tv_archive"]?.trim()?.toIntOrNull() ?: 0
                val tvArchiveDuration = obj["tv_archive_duration"]?.trim()?.toIntOrNull() ?: 0
                val hasCatchup = tvArchive > 0 || tvArchiveDuration > 0
                val catchupDays = when {
                    tvArchiveDuration > 0 -> tvArchiveDuration.coerceIn(1, 30)
                    tvArchive > 0 -> 7
                    else -> 0
                }
                liveBatch.add(
                    ChannelEntity(
                        id = chId,
                        name = obj["name"].orEmpty().ifBlank { "Channel $streamId" },
                        categoryId = catId,
                        logoUrl = obj["stream_icon"].orEmpty(),
                        streamUrl = "$baseUrl/live/$encodedUser/$encodedPass/$streamId.$liveExt",
                        epgChannelId = obj["epg_channel_id"].orEmpty().ifBlank { streamId },
                        currentProgramTitle = catName,
                        nextProgramTitle = playlistName,
                        isFavorite = chId in favoriteChannelIds,
                        hasCatchup = hasCatchup,
                        catchupDays = catchupDays,
                        catchupSource = ""
                    )
                )
                liveCount++
                if (liveBatch.size >= BATCH_SIZE) {
                    mediaDao.upsertChannels(liveBatch.toList())
                    liveBatch.clear()
                    onProgress(2, 55, "$liveCount chaînes Live importées...")
                }
            }
        }
        if (liveBatch.isNotEmpty()) {
            mediaDao.upsertChannels(liveBatch)
            liveBatch.clear()
        }

        // 2. Movies (VOD) Categories + Unlimited Movies
        onProgress(3, 66, "Chargement des Films (VOD)...")
        val vodCatMap = LinkedHashMap<String, String>()
        streamJsonArrayAction("get_vod_categories") { obj ->
            val id = obj["category_id"].orEmpty().trim()
            val name = obj["category_name"].orEmpty().trim().ifBlank { "Films" }
            if (id.isNotBlank()) vodCatMap[id] = name
        }

        val vodBatch = ArrayList<VodEntity>(BATCH_SIZE)
        var movieCount = 0
        streamJsonArrayAction("get_vod_streams") { obj ->
            val streamId = obj["stream_id"].orEmpty().trim()
            if (streamId.isNotBlank()) {
                val ext = normalizeExtension(obj["container_extension"])
                val catId = obj["category_id"].orEmpty().trim().ifBlank { "VOD" }
                val catName = vodCatMap[catId] ?: "Films"
                val title = obj["name"].orEmpty().ifBlank { "Film $streamId" }
                val year = obj["year"].orEmpty().ifBlank {
                    yearRegex.find(title)?.groupValues?.get(1).orEmpty()
                }
                val rating = obj["rating"].orEmpty().ifBlank { obj["rating_5based"].orEmpty() }.ifBlank { "8.0" }
                val poster = obj["stream_icon"].orEmpty()
                val vodId = "xt_vod_${streamId}_$movieCount"
                vodBatch.add(
                    VodEntity(
                        id = vodId,
                        title = title,
                        mediaType = "movie",
                        categoryId = catId,
                        posterUrl = poster,
                        backdropUrl = poster,
                        synopsis = catName,
                        rating = rating,
                        releaseYear = year,
                        genre = catName,
                        cast = playlistName,
                        streamUrl = "$baseUrl/movie/$encodedUser/$encodedPass/$streamId.$ext",
                        isFavorite = vodId in favoriteVodIds,
                        streamId = streamId,
                        containerExtension = ext
                    )
                )
                movieCount++
                if (vodBatch.size >= BATCH_SIZE) {
                    mediaDao.upsertVodItems(vodBatch.toList())
                    vodBatch.clear()
                    onProgress(3, 76, "$liveCount chaînes · $movieCount films importés...")
                }
            }
        }
        if (vodBatch.isNotEmpty()) {
            mediaDao.upsertVodItems(vodBatch)
            vodBatch.clear()
        }

        // 3. Series Categories + Unlimited Series
        onProgress(4, 84, "Chargement des Séries...")
        val seriesCatMap = LinkedHashMap<String, String>()
        streamJsonArrayAction("get_series_categories") { obj ->
            val id = obj["category_id"].orEmpty().trim()
            val name = obj["category_name"].orEmpty().trim().ifBlank { "Séries" }
            if (id.isNotBlank()) seriesCatMap[id] = name
        }

        val seriesBatch = ArrayList<VodEntity>(BATCH_SIZE)
        var seriesCount = 0
        streamJsonArrayAction("get_series") { obj ->
            val seriesId = obj["series_id"].orEmpty().trim()
            if (seriesId.isNotBlank()) {
                val catId = obj["category_id"].orEmpty().trim().ifBlank { "SERIES" }
                val catName = seriesCatMap[catId] ?: "Séries"
                val title = obj["name"].orEmpty().ifBlank { "Série $seriesId" }
                val year = obj["releaseDate"].orEmpty().take(4).ifBlank {
                    yearRegex.find(title)?.groupValues?.get(1).orEmpty()
                }
                val serEntityId = "xt_ser_${seriesId}_$seriesCount"
                seriesBatch.add(
                    VodEntity(
                        id = serEntityId,
                        title = title,
                        mediaType = "series",
                        categoryId = catId,
                        posterUrl = obj["cover"].orEmpty(),
                        backdropUrl = obj["cover"].orEmpty(),
                        synopsis = obj["plot"].orEmpty().ifBlank { catName },
                        rating = obj["rating"].orEmpty().ifBlank { "8.5" },
                        releaseYear = year,
                        genre = obj["genre"].orEmpty().ifBlank { catName },
                        director = obj["director"].orEmpty(),
                        cast = obj["cast"].orEmpty(),
                        trailerUrl = buildTrailerUrl(obj["youtube_trailer"].orEmpty()),
                        streamUrl = "xtream_series://$baseUrl|$encodedUser|$encodedPass|$seriesId",
                        isFavorite = serEntityId in favoriteVodIds,
                        streamId = seriesId
                    )
                )
                seriesCount++
                if (seriesBatch.size >= BATCH_SIZE) {
                    mediaDao.upsertVodItems(seriesBatch.toList())
                    seriesBatch.clear()
                    onProgress(4, 92, "$liveCount ch. · $movieCount films · $seriesCount séries...")
                }
            }
        }
        if (seriesBatch.isNotEmpty()) {
            mediaDao.upsertVodItems(seriesBatch)
            seriesBatch.clear()
        }

        if (liveCount == 0 && movieCount == 0 && seriesCount == 0) {
            throw IllegalStateException("Identifiants Xtream invalides ou serveur inaccessible.")
        }

        // Persist categories cleanly
        val categories = ArrayList<CategoryEntity>()
        if (liveCount > 0) {
            categories.add(CategoryEntity("ALL", "Toutes ($liveCount)", "live", false))
            categories.add(CategoryEntity("FAV", "★ Favoris", "live", false))
            liveCatMap.forEach { (id, name) ->
                categories.add(CategoryEntity(id, name, "live", isAdultCategoryName(name)))
            }
        }
        if (movieCount > 0) {
            categories.add(CategoryEntity("VOD_ALL", "Tous les Films ($movieCount)", "vod", false))
            categories.add(CategoryEntity("VOD_FAV", "★ Favoris", "vod", false))
            vodCatMap.forEach { (id, name) ->
                categories.add(CategoryEntity(id, name, "vod", isAdultCategoryName(name)))
            }
        }
        if (seriesCount > 0) {
            categories.add(CategoryEntity("SER_ALL", "Toutes les Séries ($seriesCount)", "series", false))
            categories.add(CategoryEntity("SER_FAV", "★ Favoris", "series", false))
            seriesCatMap.forEach { (id, name) ->
                categories.add(CategoryEntity(id, name, "series", isAdultCategoryName(name)))
            }
        }
        mediaDao.upsertCategories(categories)

        val autoXmltvUrl = "$baseUrl/xmltv.php?username=$encodedUser&password=$encodedPass"
        val summary = "$liveCount chaînes · $movieCount films · $seriesCount séries"
        onProgress(4, 96, summary)
        return CatalogImportSummary(
            liveCount = liveCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            detectedEpgUrl = autoXmltvUrl,
            summary = summary
        )
    }

    private fun readJsonScalarOrFirstString(jr: JsonReader): String {
        return when (jr.peek()) {
            JsonToken.STRING -> jr.nextString().trim()
            JsonToken.NUMBER -> jr.nextString().trim()
            JsonToken.BOOLEAN -> jr.nextBoolean().toString()
            JsonToken.NULL -> {
                jr.nextNull()
                ""
            }
            JsonToken.BEGIN_ARRAY -> {
                var first = ""
                jr.beginArray()
                while (jr.hasNext()) {
                    val item = readJsonScalarOrFirstString(jr)
                    if (first.isBlank() && item.isNotBlank()) {
                        first = item
                    }
                }
                jr.endArray()
                first
            }
            else -> {
                jr.skipValue()
                ""
            }
        }
    }

    /**
     * Fetches full HD movie metadata via streaming Xtream `get_vod_info` AND optional TMDB API fallback.
     */
    suspend fun fetchVodFullDetails(
        vod: VodEntity,
        activePlaylist: SavedPlaylistConfig?,
        tmdbApiKey: String = ""
    ): VodEntity = withContext(Dispatchers.IO) {
        var enriched = vod

        // 1. Try Xtream get_vod_info when streamId is available using streaming JsonReader
        if (vod.streamId.isNotBlank() && activePlaylist != null) {
            val xtreamCreds = if (activePlaylist.type.equals("xtream", ignoreCase = true)) {
                Triple(
                    normalizeUrlScheme(activePlaylist.serverUrl).trimEnd('/'),
                    Uri.encode(activePlaylist.username.trim()),
                    Uri.encode(activePlaylist.password.trim())
                )
            } else {
                tryExtractXtreamFromM3uUrl(normalizeUrlScheme(activePlaylist.m3uUrl))
            }

            if (xtreamCreds != null) {
                runCatching {
                    val url = "${xtreamCreds.first}/player_api.php?username=${xtreamCreds.second}&password=${xtreamCreds.third}&action=get_vod_info&vod_id=${vod.streamId}"
                    val req = Request.Builder().url(url).header("User-Agent", userAgents.first()).build()
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val stream = res.body?.byteStream() ?: return@use
                        JsonReader(BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 32 * 1024)).use { jr ->
                            jr.isLenient = true
                            if (jr.peek() != JsonToken.BEGIN_OBJECT) return@use

                            var movieImage = ""
                            var backdropPath = ""
                            var plot = ""
                            var description = ""
                            var rating = ""
                            var releaseDate = ""
                            var duration = ""
                            var genre = ""
                            var director = ""
                            var cast = ""
                            var actors = ""
                            var youtubeTrailer = ""
                            var containerExt = ""

                            jr.beginObject()
                            while (jr.hasNext()) {
                                when (jr.nextName()) {
                                    "info" -> {
                                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                            jr.beginObject()
                                            while (jr.hasNext()) {
                                                when (jr.nextName()) {
                                                    "movie_image", "cover_big" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (movieImage.isBlank()) movieImage = v
                                                    }
                                                    "backdrop_path" -> backdropPath = readJsonScalarOrFirstString(jr)
                                                    "plot" -> plot = readJsonScalarOrFirstString(jr)
                                                    "description" -> description = readJsonScalarOrFirstString(jr)
                                                    "rating" -> rating = readJsonScalarOrFirstString(jr)
                                                    "releasedate", "releaseDate" -> releaseDate = readJsonScalarOrFirstString(jr)
                                                    "duration" -> duration = readJsonScalarOrFirstString(jr)
                                                    "genre" -> genre = readJsonScalarOrFirstString(jr)
                                                    "director" -> director = readJsonScalarOrFirstString(jr)
                                                    "cast" -> cast = readJsonScalarOrFirstString(jr)
                                                    "actors" -> actors = readJsonScalarOrFirstString(jr)
                                                    "youtube_trailer" -> youtubeTrailer = readJsonScalarOrFirstString(jr)
                                                    else -> jr.skipValue()
                                                }
                                            }
                                            jr.endObject()
                                        } else {
                                            jr.skipValue()
                                        }
                                    }
                                    "movie_data" -> {
                                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                            jr.beginObject()
                                            while (jr.hasNext()) {
                                                when (jr.nextName()) {
                                                    "container_extension" -> containerExt = readJsonScalarOrFirstString(jr)
                                                    else -> jr.skipValue()
                                                }
                                            }
                                            jr.endObject()
                                        } else {
                                            jr.skipValue()
                                        }
                                    }
                                    else -> jr.skipValue()
                                }
                            }
                            jr.endObject()

                            val backdrop = backdropPath.ifBlank { movieImage }
                            val ext = normalizeExtension(containerExt.ifBlank { vod.containerExtension })
                            val rebuiltStreamUrl = if (vod.streamUrl.isBlank()) {
                                "${xtreamCreds.first}/movie/${xtreamCreds.second}/${xtreamCreds.third}/${vod.streamId}.$ext"
                            } else {
                                vod.streamUrl
                            }

                            enriched = enriched.copy(
                                posterUrl = movieImage.ifBlank { enriched.posterUrl },
                                backdropUrl = backdrop.ifBlank { enriched.backdropUrl.ifBlank { enriched.posterUrl } },
                                synopsis = plot.ifBlank { description }.ifBlank { enriched.synopsis },
                                rating = rating.ifBlank { enriched.rating },
                                releaseYear = releaseDate.take(4).ifBlank { enriched.releaseYear },
                                duration = duration.ifBlank { enriched.duration },
                                genre = genre.ifBlank { enriched.genre },
                                director = director.ifBlank { enriched.director },
                                cast = cast.ifBlank { actors }.ifBlank { enriched.cast },
                                trailerUrl = buildTrailerUrl(youtubeTrailer).ifBlank { enriched.trailerUrl },
                                containerExtension = ext,
                                streamUrl = rebuiltStreamUrl
                            )
                        }
                    }
                }
            }
        }

        // 2. Fallback to TMDB API if synopsis/backdrop/director is still sparse and key is configured
        if (tmdbApiKey.isNotBlank() && (enriched.director.isBlank() || enriched.synopsis.length < 30)) {
            enriched = enrichFromTmdb(enriched, tmdbApiKey, isTv = enriched.mediaType == "series")
        }

        runCatching { mediaDao.updateVodItem(enriched) }
        enriched
    }

    /**
     * Fetches full Series metadata + seasons & episodes (with episode thumbnails, duration, plot)
     * via streaming Xtream `get_series_info` (supports both OBJECT and ARRAY `episodes` payloads)
     * + optional TMDB API fallback.
     */
    suspend fun fetchSeriesFullDetails(
        series: VodEntity,
        tmdbApiKey: String = ""
    ): SeriesFullDetails = withContext(Dispatchers.IO) {
        var poster = series.posterUrl
        var backdrop = series.backdropUrl.ifBlank { series.posterUrl }
        var plot = series.synopsis
        var rating = series.rating
        var releaseYear = series.releaseYear
        var duration = series.duration
        var genre = series.genre
        var director = series.director
        var cast = series.cast
        var trailerUrl = series.trailerUrl
        val episodes = ArrayList<SeriesEpisodeItem>()

        fun parseEpisodeObject(
            jr: JsonReader,
            defaultSeasonKey: String,
            baseUrl: String,
            user: String,
            pass: String,
            fallbackPoster: String
        ) {
            if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                jr.skipValue()
                return
            }
            var epId = ""
            var epNum = "1"
            var seasonNum = defaultSeasonKey
            var epTitle = ""
            var ext = "mp4"
            var epThumb = ""
            var epDuration = ""
            var epPlot = ""

            jr.beginObject()
            while (jr.hasNext()) {
                when (jr.nextName()) {
                    "id" -> epId = readJsonScalarOrFirstString(jr)
                    "episode_num", "episode" -> {
                        val v = readJsonScalarOrFirstString(jr)
                        if (v.isNotBlank()) epNum = v
                    }
                    "season" -> {
                        val v = readJsonScalarOrFirstString(jr)
                        if (v.isNotBlank()) seasonNum = v
                    }
                    "title" -> epTitle = readJsonScalarOrFirstString(jr)
                    "container_extension" -> ext = normalizeExtension(readJsonScalarOrFirstString(jr))
                    "info" -> {
                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                            jr.beginObject()
                            while (jr.hasNext()) {
                                when (jr.nextName()) {
                                    "movie_image", "cover_big" -> {
                                        val v = readJsonScalarOrFirstString(jr)
                                        if (epThumb.isBlank()) epThumb = v
                                    }
                                    "duration" -> epDuration = readJsonScalarOrFirstString(jr)
                                    "plot", "overview" -> {
                                        val v = readJsonScalarOrFirstString(jr)
                                        if (epPlot.isBlank()) epPlot = v
                                    }
                                    else -> jr.skipValue()
                                }
                            }
                            jr.endObject()
                        } else {
                            jr.skipValue()
                        }
                    }
                    else -> jr.skipValue()
                }
            }
            jr.endObject()

            if (epId.isNotBlank()) {
                val cleanSeason = seasonNum.ifBlank { "1" }
                episodes.add(
                    SeriesEpisodeItem(
                        id = epId,
                        seasonNumber = cleanSeason,
                        episodeNum = epNum,
                        title = epTitle.ifBlank { "S$cleanSeason E$epNum" },
                        thumbnailUrl = epThumb.ifBlank { fallbackPoster },
                        duration = epDuration,
                        plot = epPlot,
                        streamUrl = "$baseUrl/series/$user/$pass/$epId.$ext"
                    )
                )
            }
        }

        if (series.streamUrl.startsWith("xtream_series://")) {
            val parts = series.streamUrl.removePrefix("xtream_series://").split("|")
            if (parts.size >= 4) {
                val baseUrl = parts[0]
                val user = parts[1]
                val pass = parts[2]
                val seriesId = parts[3]

                val req = Request.Builder()
                    .url("$baseUrl/player_api.php?username=$user&password=$pass&action=get_series_info&series_id=$seriesId")
                    .header("User-Agent", userAgents.first())
                    .build()

                runCatching {
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val stream = res.body?.byteStream() ?: return@use
                        JsonReader(BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024)).use { jr ->
                            jr.isLenient = true
                            if (jr.peek() != JsonToken.BEGIN_OBJECT) return@use

                            jr.beginObject()
                            while (jr.hasNext()) {
                                when (jr.nextName()) {
                                    "info" -> {
                                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                            jr.beginObject()
                                            while (jr.hasNext()) {
                                                when (jr.nextName()) {
                                                    "cover", "cover_big" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) poster = v
                                                    }
                                                    "backdrop_path" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) backdrop = v
                                                    }
                                                    "plot" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) plot = v
                                                    }
                                                    "rating" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) rating = v
                                                    }
                                                    "releaseDate", "releasedate" -> {
                                                        val v = readJsonScalarOrFirstString(jr).take(4)
                                                        if (v.isNotBlank()) releaseYear = v
                                                    }
                                                    "episode_run_time" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) duration = "$v min"
                                                    }
                                                    "genre" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) genre = v
                                                    }
                                                    "director" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) director = v
                                                    }
                                                    "cast" -> {
                                                        val v = readJsonScalarOrFirstString(jr)
                                                        if (v.isNotBlank()) cast = v
                                                    }
                                                    "youtube_trailer" -> {
                                                        val v = buildTrailerUrl(readJsonScalarOrFirstString(jr))
                                                        if (v.isNotBlank()) trailerUrl = v
                                                    }
                                                    else -> jr.skipValue()
                                                }
                                            }
                                            jr.endObject()
                                        } else {
                                            jr.skipValue()
                                        }
                                    }
                                    "episodes" -> {
                                        when (jr.peek()) {
                                            JsonToken.BEGIN_OBJECT -> {
                                                jr.beginObject()
                                                while (jr.hasNext()) {
                                                    val seasonKey = jr.nextName()
                                                    if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                                                        jr.beginArray()
                                                        while (jr.hasNext()) {
                                                            parseEpisodeObject(jr, seasonKey, baseUrl, user, pass, poster)
                                                        }
                                                        jr.endArray()
                                                    } else {
                                                        jr.skipValue()
                                                    }
                                                }
                                                jr.endObject()
                                            }
                                            JsonToken.BEGIN_ARRAY -> {
                                                jr.beginArray()
                                                var seasonIdx = 1
                                                while (jr.hasNext()) {
                                                    when (jr.peek()) {
                                                        JsonToken.BEGIN_ARRAY -> {
                                                            jr.beginArray()
                                                            while (jr.hasNext()) {
                                                                parseEpisodeObject(jr, seasonIdx.toString(), baseUrl, user, pass, poster)
                                                            }
                                                            jr.endArray()
                                                            seasonIdx++
                                                        }
                                                        JsonToken.BEGIN_OBJECT -> {
                                                            parseEpisodeObject(jr, "1", baseUrl, user, pass, poster)
                                                        }
                                                        else -> jr.skipValue()
                                                    }
                                                }
                                                jr.endArray()
                                            }
                                            else -> jr.skipValue()
                                        }
                                    }
                                    else -> jr.skipValue()
                                }
                            }
                            jr.endObject()
                        }
                    }
                }
            }
        } else if (series.streamUrl.isNotBlank()) {
            // M3U single-stream series item fallback so user can always play it directly
            episodes.add(
                SeriesEpisodeItem(
                    id = series.id,
                    seasonNumber = "1",
                    episodeNum = "1",
                    title = series.title,
                    thumbnailUrl = poster,
                    duration = duration,
                    plot = plot,
                    streamUrl = series.streamUrl
                )
            )
        }

        if (tmdbApiKey.isNotBlank() && (plot.length < 30 || director.isBlank())) {
            val enriched = enrichFromTmdb(series, tmdbApiKey, isTv = true)
            poster = poster.ifBlank { enriched.posterUrl }
            backdrop = backdrop.ifBlank { enriched.backdropUrl }
            if (plot.length < 30 && enriched.synopsis.isNotBlank()) plot = enriched.synopsis
            rating = rating.ifBlank { enriched.rating }
            releaseYear = releaseYear.ifBlank { enriched.releaseYear }
            genre = genre.ifBlank { enriched.genre }
            director = director.ifBlank { enriched.director }
            cast = cast.ifBlank { enriched.cast }
            trailerUrl = trailerUrl.ifBlank { enriched.trailerUrl }
        }

        if (backdrop.isBlank()) backdrop = poster

        SeriesFullDetails(
            posterUrl = poster,
            backdropUrl = backdrop,
            plot = plot,
            rating = rating,
            releaseYear = releaseYear,
            duration = duration,
            genre = genre,
            director = director,
            cast = cast,
            trailerUrl = trailerUrl,
            episodes = episodes.sortedWith(
                compareBy(
                    { it.seasonNumber.toIntOrNull() ?: 999 },
                    { it.episodeNum.toIntOrNull() ?: 999 }
                )
            )
        )
    }

    private fun extractBackdrop(el: JsonElement?): String {
        if (el == null || el.isJsonNull) return ""
        return when {
            el.isJsonPrimitive -> el.asString.trim()
            el.isJsonArray && el.asJsonArray.size() > 0 ->
                el.asJsonArray.get(0)?.takeIf { !it.isJsonNull }?.asString.orEmpty().trim()
            else -> ""
        }
    }

    private fun enrichFromTmdb(vod: VodEntity, apiKey: String, isTv: Boolean): VodEntity {
        return runCatching {
            val cleanQuery = vod.title
                .replace(Regex("""\[[^\]]*]|\([^)]*\)"""), "")
                .replace(Regex("""(?i)\b(4K|FHD|HD|UHD|FR|EN|MULTI|VOSTFR|HDR|HEVC|1080p|720p)\b"""), "")
                .trim()
            if (cleanQuery.isBlank()) return vod

            val endpoint = if (isTv) "tv" else "movie"
            val searchUrl = "https://api.themoviedb.org/3/search/$endpoint?api_key=${Uri.encode(apiKey)}&language=fr-FR&query=${Uri.encode(cleanQuery)}"
            val searchReq = Request.Builder().url(searchUrl).build()

            var tmdbId: Int? = null
            var overview = ""
            var voteAvg = ""
            var year = ""
            var posterPath = ""
            var backdropPath = ""

            okHttpClient.newCall(searchReq).execute().use { res ->
                if (!res.isSuccessful) return vod
                val root = JsonParser.parseString(res.body?.string().orEmpty()).asJsonObject
                val results = root.getAsJsonArray("results") ?: return vod
                if (results.size() == 0) return vod
                val first = results.get(0).asJsonObject
                tmdbId = first.get("id")?.asInt
                overview = first.get("overview")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                voteAvg = first.get("vote_average")?.takeIf { !it.isJsonNull }?.asDouble?.let { String.format("%.1f", it) }.orEmpty()
                year = (first.get("release_date") ?: first.get("first_air_date"))?.takeIf { !it.isJsonNull }?.asString.orEmpty().take(4)
                posterPath = first.get("poster_path")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                backdropPath = first.get("backdrop_path")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            }

            var genres = vod.genre
            var runtime = vod.duration
            var director = vod.director
            var castStr = vod.cast
            var trailer = vod.trailerUrl

            if (tmdbId != null) {
                val detailUrl = "https://api.themoviedb.org/3/$endpoint/$tmdbId?api_key=${Uri.encode(apiKey)}&language=fr-FR&append_to_response=credits,videos"
                okHttpClient.newCall(Request.Builder().url(detailUrl).build()).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val d = JsonParser.parseString(res.body?.string().orEmpty()).asJsonObject
                    d.getAsJsonArray("genres")?.let { arr ->
                        val g = arr.mapNotNull { it.asJsonObject.get("name")?.asString }.joinToString(", ")
                        if (g.isNotBlank()) genres = g
                    }
                    d.get("runtime")?.takeIf { !it.isJsonNull }?.asInt?.let { mins ->
                        if (mins > 0) runtime = "${mins / 60}h ${mins % 60}min"
                    }
                    d.getAsJsonObject("credits")?.let { credits ->
                        credits.getAsJsonArray("crew")?.firstOrNull {
                            it.asJsonObject.get("job")?.asString.equals("Director", ignoreCase = true)
                        }?.asJsonObject?.get("name")?.asString?.let { director = it }
                        credits.getAsJsonArray("cast")?.take(6)
                            ?.mapNotNull { it.asJsonObject.get("name")?.asString }
                            ?.joinToString(", ")
                            ?.takeIf { it.isNotBlank() }
                            ?.let { castStr = it }
                    }
                    d.getAsJsonObject("videos")?.getAsJsonArray("results")?.firstOrNull {
                        it.asJsonObject.get("site")?.asString.equals("YouTube", ignoreCase = true)
                    }?.asJsonObject?.get("key")?.asString?.let { ytKey ->
                        trailer = "https://www.youtube.com/watch?v=$ytKey"
                    }
                }
            }

            vod.copy(
                posterUrl = if (posterPath.isNotBlank()) "https://image.tmdb.org/t/p/w500$posterPath" else vod.posterUrl,
                backdropUrl = if (backdropPath.isNotBlank()) "https://image.tmdb.org/t/p/w1280$backdropPath" else vod.backdropUrl,
                synopsis = overview.ifBlank { vod.synopsis },
                rating = voteAvg.ifBlank { vod.rating },
                releaseYear = year.ifBlank { vod.releaseYear },
                duration = runtime,
                genre = genres,
                director = director,
                cast = castStr,
                trailerUrl = trailer
            )
        }.getOrDefault(vod)
    }
}
