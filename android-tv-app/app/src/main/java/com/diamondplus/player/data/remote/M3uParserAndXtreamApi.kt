package com.diamondplus.player.data.remote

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

@Singleton
class M3uParser @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val tvgIdRegex = Regex("""tvg-id="([^"]*)"""")
    private val tvgLogoRegex = Regex("""tvg-logo="([^"]*)"""")
    private val groupTitleRegex = Regex("""group-title="([^"]*)"""")

    suspend fun fetchAndParse(m3uUrl: String): List<ParsedM3uChannel> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(m3uUrl)
            .header("User-Agent", "DiamondPlus/2.4 (AndroidTV; Media3)")
            .build()

        val channels = ArrayList<ParsedM3uChannel>(4096)

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erreur chargement M3U: HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream() ?: return@withContext emptyList()
            BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8), 32 * 1024).use { reader ->
                var pendingTvgId = ""
                var pendingLogo = ""
                var pendingGroup = "Général"
                var pendingName = ""
                var hasExtInf = false

                var line: String? = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    when {
                        trimmed.startsWith("#EXTINF:") -> {
                            pendingTvgId = tvgIdRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingLogo = tvgLogoRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingGroup = groupTitleRegex.find(trimmed)?.groupValues?.get(1)
                                ?.takeIf { it.isNotBlank() } ?: "Général"
                            pendingName = trimmed.substringAfterLast(",", "Chaîne sans nom").trim()
                            hasExtInf = true
                        }
                        hasExtInf && trimmed.isNotEmpty() && !trimmed.startsWith("#") -> {
                            channels.add(
                                ParsedM3uChannel(
                                    tvgId = pendingTvgId,
                                    name = pendingName,
                                    logoUrl = pendingLogo,
                                    groupTitle = pendingGroup,
                                    streamUrl = trimmed
                                )
                            )
                            hasExtInf = false
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        channels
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
