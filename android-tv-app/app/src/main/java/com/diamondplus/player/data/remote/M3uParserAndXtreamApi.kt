package com.diamondplus.player.data.remote

import android.net.Uri
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedM3uChannel(
    val tvgId: String,
    val name: String,
    val logoUrl: String,
    val groupTitle: String,
    val streamUrl: String
)

data class ParsedPlaylistBundle(
    val liveCategories: List<CategoryEntity>,
    val liveChannels: List<ChannelEntity>,
    val movieCategories: List<CategoryEntity>,
    val movies: List<VodEntity>,
    val seriesCategories: List<CategoryEntity>,
    val series: List<VodEntity>,
    val summary: String
)

data class SeriesEpisodeItem(
    val id: String,
    val seasonNumber: String,
    val episodeNum: String,
    val title: String,
    val streamUrl: String
)

@Singleton
class M3uParser @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val tvgIdRegex = Regex("""tvg-id=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val tvgLogoRegex = Regex("""tvg-logo=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val tvgNameRegex = Regex("""tvg-name=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val groupTitleRegex = Regex("""group-title=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val seriesEpisodeRegex = Regex("""(?i)(S\d{1,2}\s*E\d{1,2}|Season\s*\d+|Episode\s*\d+)""")

    private val userAgents = listOf(
        "VLC/3.0.20 LibVLC/3.0.20",
        "IPTVSmartersPlayer",
        "Mozilla/5.0 (Linux; Android 13; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    )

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

    suspend fun loadPlaylistBundle(
        config: SavedPlaylistConfig,
        preferredStreamFormat: String = "ts"
    ): ParsedPlaylistBundle =
        withContext(Dispatchers.IO) {
            val liveExt = if (preferredStreamFormat.equals("m3u8", ignoreCase = true)) "m3u8" else "ts"
            if (config.type.equals("xtream", ignoreCase = true)) {
                return@withContext loadXtreamBundle(
                    rawServerUrl = normalizeUrlScheme(config.serverUrl),
                    username = config.username,
                    password = config.password,
                    playlistName = config.name,
                    liveExt = liveExt
                )
            }

            val cleanUrl = normalizeUrlScheme(config.m3uUrl)
            if (cleanUrl.isBlank()) {
                throw IllegalArgumentException("URL M3U vide.")
            }

            // Smart Xtream M3U auto-detection: if URL is an Xtream get.php link, try fast Xtream JSON API first
            val extractedXtream = tryExtractXtreamFromM3uUrl(cleanUrl)
            if (extractedXtream != null) {
                val xtreamAttempt = runCatching {
                    loadXtreamBundle(
                        rawServerUrl = extractedXtream.first,
                        username = extractedXtream.second,
                        password = extractedXtream.third,
                        playlistName = config.name,
                        liveExt = liveExt
                    )
                }.getOrNull()

                if (xtreamAttempt != null &&
                    (xtreamAttempt.liveChannels.isNotEmpty() ||
                        xtreamAttempt.movies.isNotEmpty() ||
                        xtreamAttempt.series.isNotEmpty())
                ) {
                    return@withContext xtreamAttempt
                }
            }

            val parsedItems = fetchAndParse(cleanUrl)
            if (parsedItems.isEmpty()) {
                throw IllegalStateException("Aucune chaîne trouvée dans ce lien M3U.")
            }
            classifyM3uItems(parsedItems, config.name)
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

    suspend fun fetchAndParse(m3uUrl: String): List<ParsedM3uChannel> = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (ua in userAgents) {
            try {
                val items = fetchAndParseWithUa(m3uUrl, ua)
                if (items.isNotEmpty()) return@withContext items
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Impossible de lire le fichier M3U.")
    }

    private fun fetchAndParseWithUa(m3uUrl: String, userAgent: String): List<ParsedM3uChannel> {
        val request = Request.Builder()
            .url(m3uUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .build()

        val channels = ArrayList<ParsedM3uChannel>(4096)

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erreur serveur M3U: HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream() ?: return emptyList()
            BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8), 64 * 1024).use { reader ->
                var pendingTvgId = ""
                var pendingLogo = ""
                var pendingGroup = "Général"
                var pendingName = ""
                var hasExtInf = false

                var line: String? = reader.readLine()
                while (line != null && channels.size < 35000) {
                    val trimmed = line.replace("\uFEFF", "").trim()
                    when {
                        trimmed.startsWith("#EXTINF", ignoreCase = true) -> {
                            pendingTvgId = tvgIdRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingLogo = tvgLogoRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingGroup = groupTitleRegex.find(trimmed)?.groupValues?.get(1)
                                ?.takeIf { it.isNotBlank() } ?: "Général"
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
                                channels.add(
                                    ParsedM3uChannel(
                                        tvgId = pendingTvgId,
                                        name = pendingName,
                                        logoUrl = pendingLogo,
                                        groupTitle = pendingGroup,
                                        streamUrl = trimmed
                                    )
                                )
                            }
                            hasExtInf = false
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        return channels
    }

    private fun classifyM3uItems(
        items: List<ParsedM3uChannel>,
        playlistName: String
    ): ParsedPlaylistBundle {
        val liveList = ArrayList<ChannelEntity>()
        val movieList = ArrayList<VodEntity>()
        val seriesList = ArrayList<VodEntity>()

        items.forEachIndexed { idx, item ->
            val lowerUrl = item.streamUrl.lowercase()
            val lowerGroup = item.groupTitle.lowercase()
            val isSeries = lowerUrl.contains("/series/") ||
                seriesEpisodeRegex.containsMatchIn(item.name) ||
                lowerGroup.contains("series") ||
                lowerGroup.contains("séries") ||
                lowerGroup.contains("série") ||
                lowerGroup.contains("مسلسلات")

            val isMovie = !isSeries && (
                lowerUrl.contains("/movie/") ||
                    lowerUrl.endsWith(".mp4") ||
                    lowerUrl.endsWith(".mkv") ||
                    lowerUrl.endsWith(".avi") ||
                    lowerUrl.endsWith(".mov") ||
                    lowerUrl.endsWith(".m4v") ||
                    lowerGroup.contains("vod") ||
                    lowerGroup.contains("movie") ||
                    lowerGroup.contains("film") ||
                    lowerGroup.contains("cinema") ||
                    lowerGroup.contains("cinéma") ||
                    lowerGroup.contains("أفلام")
                )

            when {
                isSeries && seriesList.size < 10000 -> {
                    seriesList.add(
                        VodEntity(
                            id = "m3u_ser_$idx",
                            title = item.name,
                            mediaType = "series",
                            categoryId = item.groupTitle,
                            posterUrl = item.logoUrl,
                            synopsis = item.groupTitle,
                            rating = "8.5",
                            cast = playlistName,
                            streamUrl = item.streamUrl
                        )
                    )
                }
                isMovie && movieList.size < 10000 -> {
                    movieList.add(
                        VodEntity(
                            id = "m3u_mov_$idx",
                            title = item.name,
                            mediaType = "movie",
                            categoryId = item.groupTitle,
                            posterUrl = item.logoUrl,
                            synopsis = item.groupTitle,
                            rating = "8.4",
                            cast = playlistName,
                            streamUrl = item.streamUrl
                        )
                    )
                }
                liveList.size < 15000 -> {
                    liveList.add(
                        ChannelEntity(
                            id = "m3u_live_$idx",
                            name = item.name,
                            categoryId = item.groupTitle,
                            logoUrl = item.logoUrl,
                            streamUrl = item.streamUrl,
                            epgChannelId = item.tvgId,
                            currentProgramTitle = item.groupTitle,
                            nextProgramTitle = playlistName
                        )
                    )
                }
            }
        }

        val liveGroups = liveList.map { it.categoryId }.distinct()
        val liveCats = if (liveList.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Channels (${liveList.size})", "live")) +
                liveGroups.map { g -> CategoryEntity(g, g, "live") }
        }

        val movieGroups = movieList.map { it.categoryId }.distinct()
        val movieCats = if (movieList.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Movies (${movieList.size})", "vod")) +
                movieGroups.map { g -> CategoryEntity(g, g, "vod") }
        }

        val seriesGroups = seriesList.map { it.categoryId }.distinct()
        val seriesCats = if (seriesList.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Series (${seriesList.size})", "series")) +
                seriesGroups.map { g -> CategoryEntity(g, g, "series") }
        }

        return ParsedPlaylistBundle(
            liveCategories = liveCats,
            liveChannels = liveList,
            movieCategories = movieCats,
            movies = movieList,
            seriesCategories = seriesCats,
            series = seriesList,
            summary = "${liveList.size} chaînes · ${movieList.size} films · ${seriesList.size} séries"
        )
    }

    private fun loadXtreamBundle(
        rawServerUrl: String,
        username: String,
        password: String,
        playlistName: String,
        liveExt: String = "ts"
    ): ParsedPlaylistBundle {
        val baseUrl = normalizeUrlScheme(rawServerUrl).trimEnd('/')
        val encodedUser = Uri.encode(username.trim())
        val encodedPass = Uri.encode(password.trim())
        val apiBase = "$baseUrl/player_api.php?username=$encodedUser&password=$encodedPass"

        fun fetchJsonArray(action: String): JsonArray {
            val req = Request.Builder()
                .url("$apiBase&action=$action")
                .header("User-Agent", userAgents.first())
                .build()
            return runCatching {
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return JsonArray()
                    val body = res.body?.string().orEmpty().trim()
                    if (body.isBlank()) return JsonArray()
                    val parsed = JsonParser.parseString(body)
                    if (parsed.isJsonArray) parsed.asJsonArray else JsonArray()
                }
            }.getOrDefault(JsonArray())
        }

        fun JsonObject.str(key: String, fallback: String = ""): String {
            val el = this.get(key) ?: return fallback
            if (el.isJsonNull) return fallback
            return runCatching { el.asString }.getOrDefault(fallback)
        }

        // 1. Live TV categories & streams
        val liveCatMap = LinkedHashMap<String, String>()
        fetchJsonArray("get_live_categories").forEach { el ->
            if (el.isJsonObject) {
                val obj = el.asJsonObject
                val id = obj.str("category_id")
                val name = obj.str("category_name").ifBlank { "Live" }
                if (id.isNotBlank()) liveCatMap[id] = name
            }
        }

        val liveChannels = ArrayList<ChannelEntity>()
        fetchJsonArray("get_live_streams").forEachIndexed { idx, el ->
            if (el.isJsonObject && liveChannels.size < 15000) {
                val obj = el.asJsonObject
                val streamId = obj.str("stream_id")
                if (streamId.isNotBlank()) {
                    val catId = obj.str("category_id", "GENERAL")
                    val catName = liveCatMap[catId] ?: "Live TV"
                    liveChannels.add(
                        ChannelEntity(
                            id = "xt_live_${streamId}_$idx",
                            name = obj.str("name", "Channel $streamId"),
                            categoryId = catId,
                            logoUrl = obj.str("stream_icon"),
                            streamUrl = "$baseUrl/live/$encodedUser/$encodedPass/$streamId.$liveExt",
                            epgChannelId = obj.str("epg_channel_id"),
                            currentProgramTitle = catName,
                            nextProgramTitle = playlistName
                        )
                    )
                }
            }
        }

        val liveCategories = if (liveChannels.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Channels (${liveChannels.size})", "live")) +
                liveCatMap.entries.map { (id, name) -> CategoryEntity(id, name, "live") }
        }

        // 2. Movies (VOD) categories & streams
        val vodCatMap = LinkedHashMap<String, String>()
        fetchJsonArray("get_vod_categories").forEach { el ->
            if (el.isJsonObject) {
                val obj = el.asJsonObject
                val id = obj.str("category_id")
                val name = obj.str("category_name").ifBlank { "Movies" }
                if (id.isNotBlank()) vodCatMap[id] = name
            }
        }

        val movies = ArrayList<VodEntity>()
        fetchJsonArray("get_vod_streams").forEachIndexed { idx, el ->
            if (el.isJsonObject && movies.size < 10000) {
                val obj = el.asJsonObject
                val streamId = obj.str("stream_id")
                if (streamId.isNotBlank()) {
                    val ext = obj.str("container_extension", "mp4").ifBlank { "mp4" }
                    val catId = obj.str("category_id", "VOD")
                    movies.add(
                        VodEntity(
                            id = "xt_vod_${streamId}_$idx",
                            title = obj.str("name", "Movie $streamId"),
                            mediaType = "movie",
                            categoryId = catId,
                            posterUrl = obj.str("stream_icon"),
                            synopsis = vodCatMap[catId] ?: "VOD Movie",
                            rating = obj.str("rating", "8.2").ifBlank { "8.2" },
                            cast = playlistName,
                            streamUrl = "$baseUrl/movie/$encodedUser/$encodedPass/$streamId.$ext"
                        )
                    )
                }
            }
        }

        val movieCategories = if (movies.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Movies (${movies.size})", "vod")) +
                vodCatMap.entries.map { (id, name) -> CategoryEntity(id, name, "vod") }
        }

        // 3. Series categories & catalog
        val seriesCatMap = LinkedHashMap<String, String>()
        fetchJsonArray("get_series_categories").forEach { el ->
            if (el.isJsonObject) {
                val obj = el.asJsonObject
                val id = obj.str("category_id")
                val name = obj.str("category_name").ifBlank { "Series" }
                if (id.isNotBlank()) seriesCatMap[id] = name
            }
        }

        val seriesList = ArrayList<VodEntity>()
        fetchJsonArray("get_series").forEachIndexed { idx, el ->
            if (el.isJsonObject && seriesList.size < 8000) {
                val obj = el.asJsonObject
                val seriesId = obj.str("series_id")
                if (seriesId.isNotBlank()) {
                    val catId = obj.str("category_id", "SERIES")
                    seriesList.add(
                        VodEntity(
                            id = "xt_ser_${seriesId}_$idx",
                            title = obj.str("name", "Series $seriesId"),
                            mediaType = "series",
                            categoryId = catId,
                            posterUrl = obj.str("cover"),
                            synopsis = obj.str("plot").ifBlank { seriesCatMap[catId] ?: "Series" },
                            rating = obj.str("rating", "8.6").ifBlank { "8.6" },
                            cast = obj.str("cast"),
                            streamUrl = "xtream_series://$baseUrl|$encodedUser|$encodedPass|$seriesId"
                        )
                    )
                }
            }
        }

        val seriesCategories = if (seriesList.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryEntity("ALL", "All Series (${seriesList.size})", "series")) +
                seriesCatMap.entries.map { (id, name) -> CategoryEntity(id, name, "series") }
        }

        if (liveChannels.isEmpty() && movies.isEmpty() && seriesList.isEmpty()) {
            throw IllegalStateException("Identifiants Xtream invalides ou serveur inaccessible.")
        }

        return ParsedPlaylistBundle(
            liveCategories = liveCategories,
            liveChannels = liveChannels,
            movieCategories = movieCategories,
            movies = movies,
            seriesCategories = seriesCategories,
            series = seriesList,
            summary = "${liveChannels.size} chaînes · ${movies.size} films · ${seriesList.size} séries"
        )
    }

    suspend fun fetchXtreamSeriesEpisodes(xtreamSeriesUri: String): List<SeriesEpisodeItem> =
        withContext(Dispatchers.IO) {
            if (!xtreamSeriesUri.startsWith("xtream_series://")) return@withContext emptyList()
            val parts = xtreamSeriesUri.removePrefix("xtream_series://").split("|")
            if (parts.size < 4) return@withContext emptyList()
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
                    if (!res.isSuccessful) return@withContext emptyList()
                    val body = res.body?.string().orEmpty()
                    val root = JsonParser.parseString(body).asJsonObject
                    val episodesObj = root.getAsJsonObject("episodes") ?: return@withContext emptyList()
                    val result = ArrayList<SeriesEpisodeItem>()
                    episodesObj.entrySet().forEach { (seasonKey, arrEl) ->
                        if (arrEl.isJsonArray) {
                            arrEl.asJsonArray.forEach { epEl ->
                                if (epEl.isJsonObject) {
                                    val ep = epEl.asJsonObject
                                    val epId = ep.get("id")?.asString.orEmpty()
                                    val epNum = ep.get("episode_num")?.asString ?: "1"
                                    val title = ep.get("title")?.asString ?: "S$seasonKey E$epNum"
                                    val ext = ep.get("container_extension")?.asString?.ifBlank { "mp4" } ?: "mp4"
                                    if (epId.isNotBlank()) {
                                        result.add(
                                            SeriesEpisodeItem(
                                                id = epId,
                                                seasonNumber = seasonKey,
                                                episodeNum = epNum,
                                                title = title,
                                                streamUrl = "$baseUrl/series/$user/$pass/$epId.$ext"
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    result
                }
            }.getOrDefault(emptyList())
        }
}

interface XtreamApiService {
    @GET
    suspend fun authenticate(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String
    ): XtreamAuthResponse

    @GET
    suspend fun getLiveCategories(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_live_categories"
    ): List<XtreamCategoryDto>

    @GET
    suspend fun getLiveStreams(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_live_streams",
        @Query("category_id") categoryId: String? = null
    ): List<XtreamLiveStreamDto>

    @GET
    suspend fun getVodStreams(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_vod_streams"
    ): List<XtreamVodDto>

    @GET
    suspend fun getSeries(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_series"
    ): List<XtreamSeriesDto>

    @GET
    suspend fun getShortEpg(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_short_epg",
        @Query("stream_id") streamId: Int,
        @Query("limit") limit: Int = 4
    ): XtreamEpgResponse
}

data class XtreamAuthResponse(@SerializedName("user_info") val userInfo: XtreamUserInfo?)
data class XtreamUserInfo(val username: String?, val status: String?, @SerializedName("exp_date") val expDate: String?)
data class XtreamCategoryDto(@SerializedName("category_id") val categoryId: String, @SerializedName("category_name") val categoryName: String)
data class XtreamLiveStreamDto(
    @SerializedName("stream_id") val streamId: Int,
    val name: String,
    @SerializedName("stream_icon") val streamIcon: String?,
    @SerializedName("epg_channel_id") val epgChannelId: String?,
    @SerializedName("category_id") val categoryId: String?
)
data class XtreamVodDto(
    @SerializedName("stream_id") val streamId: Int,
    val name: String,
    @SerializedName("stream_icon") val coverUrl: String?,
    val rating: String?,
    @SerializedName("category_id") val categoryId: String?,
    @SerializedName("container_extension") val containerExtension: String?
)
data class XtreamSeriesDto(
    @SerializedName("series_id") val seriesId: Int,
    val name: String,
    val cover: String?,
    val plot: String?,
    val cast: String?,
    val rating: String?,
    @SerializedName("category_id") val categoryId: String?
)
data class XtreamEpgResponse(@SerializedName("epg_listings") val listings: List<XtreamEpgListing> = emptyList())
data class XtreamEpgListing(val title: String, val description: String?, val start: String, val end: String)
