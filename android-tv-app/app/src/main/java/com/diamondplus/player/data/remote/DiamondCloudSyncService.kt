package com.diamondplus.player.data.remote

import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.ui.splash.LicenseStatus
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

data class CloudWatchProgress(
    val contentId: String,
    val contentType: String = "MOVIE",
    val seriesId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val posterUrl: String = "",
    val streamUrl: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastUpdated: Long = 0L
)

data class CloudUserState(
    val favoriteChannelIds: List<String> = emptyList(),
    val favoriteVodIds: List<String> = emptyList(),
    val recentChannelIds: List<String> = emptyList(),
    val recentVodIds: List<String> = emptyList(),
    val watchProgress: List<CloudWatchProgress> = emptyList(),
    val updatedAtMs: Long = 0L
)

data class CloudSyncResult(
    val synced: Boolean,
    val licenseStatus: LicenseStatus = LicenseStatus.TRIAL_7_DAYS,
    val expiresAt: String = "15-Day Trial",
    val parentalEnabled: Boolean? = null,
    val parentalPin: String = "0000",
    val theme: String = "",
    val language: String = "",
    val cacheClearedAt: String = "",
    val streamFormat: String = "ts",
    val playerEngine: String = "exoplayer_hw",
    val playlists: List<SavedPlaylistConfig> = emptyList(),
    val userState: CloudUserState? = null,
    val statusNote: String = "",
    val syncSignature: String = "",
    val playlistOnlySignature: String = ""
)

@Singleton
class DiamondCloudSyncService @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val WEB_PORTAL_URL = "https://diamondplus.ai.studio/playlist"
        const val WEB_PORTAL_DISPLAY = "https://diamondplus.ai.studio/playlist"

        private const val FIREBASE_PROJECT_ID = "peppy-oven-08f9p"
        private const val FIRESTORE_DATABASE_ID =
            "ai-studio-diamondmediaplay-f6d48b09-0b7b-43f1-af92-bc9a8099cf31"
        private const val FIREBASE_API_KEY =
            "AIzaSyBTXU2NEZEcNZtVcb1fOjgl1obTlMNQ2Fo"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_USER_STATE_JSON_LEN = 90_000
    }

    /**
     * Automatically registers this device's permanent MAC + 6-digit Device Key in Firestore
     * on first launch (`/deviceSync/{MAC}_{KEY}`) so the client can immediately connect on
     * the web portal without email and push/pull playlists and watch history in real time.
     */
    private fun registerDeviceIfMissing(
        credentials: DeviceCredentials,
        initialPlaylistsJson: String = "[]",
        initialUserStateJson: String = ""
    ): Pair<Boolean, String> {
        val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
        val documentName =
            "projects/$FIREBASE_PROJECT_ID/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId"
        val commitUrl =
            "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                "/databases/$FIRESTORE_DATABASE_ID/documents:commit?key=$FIREBASE_API_KEY"

        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val fifteenDaysLaterIso = isoFormatter.format(Date(System.currentTimeMillis() + 15L * 24L * 3600L * 1000L))

        fun strVal(value: String): JsonObject = JsonObject().apply { addProperty("stringValue", value) }
        fun boolVal(value: Boolean): JsonObject = JsonObject().apply { addProperty("booleanValue", value) }

        val fieldsObj = JsonObject().apply {
            add("deviceId", strVal(credentials.documentId))
            add("macAddress", strVal(credentials.macAddress.uppercase(Locale.US)))
            add("deviceKey", strVal(credentials.deviceKey))
            add("ownerId", strVal("device_self"))
            add("pairedClientUid", strVal(""))
            add("licenseType", strVal("trial_7_days"))
            add("expiresAt", strVal(fifteenDaysLaterIso))
            add("parentalEnabled", boolVal(false))
            add("parentalPin", strVal("0000"))
            add("theme", strVal("diamond_neon"))
            add("streamFormat", strVal("ts"))
            add("playerEngine", strVal("exoplayer_hw"))
            add("language", strVal("en"))
            add("cacheClearedAt", strVal(""))
            add("playlistsJson", strVal(initialPlaylistsJson))
            if (initialUserStateJson.isNotBlank()) {
                add("userStateJson", strVal(initialUserStateJson.take(MAX_USER_STATE_JSON_LEN)))
            }
        }

        val updateObj = JsonObject().apply {
            addProperty("name", documentName)
            add("fields", fieldsObj)
        }

        val updatedAtTransform = JsonObject().apply {
            addProperty("fieldPath", "updatedAt")
            addProperty("setToServerValue", "REQUEST_TIME")
        }

        val writeObj = JsonObject().apply {
            add("update", updateObj)
            add("updateTransforms", JsonArray().apply { add(updatedAtTransform) })
            add("currentDocument", JsonObject().apply { addProperty("exists", false) })
        }

        val rootBody = JsonObject().apply {
            add("writes", JsonArray().apply { add(writeObj) })
        }

        val request = Request.Builder()
            .url(commitUrl)
            .post(rootBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                (response.isSuccessful || response.code == 409) to fifteenDaysLaterIso
            }
        }.getOrDefault(false to fifteenDaysLaterIso)
    }

    /**
     * Pushes playlists added or modified inside the Android/TV application directly to Firestore
     * `/deviceSync/{MAC}_{KEY}` so that:
     * 1. When the client logs into the website with their MAC + Device Key, they immediately see
     *    all playlists added from the application.
     * 2. If the client uninstalls and reinstalls the application, all playlists are automatically
     *    restored from the cloud on startup.
     */
    suspend fun pushPlaylistsToCloud(
        credentials: DeviceCredentials,
        playlists: List<SavedPlaylistConfig>
    ): Boolean = withContext(Dispatchers.IO) {
        val playlistsJson = serializePlaylistsToJson(playlists)
        val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
        val documentName =
            "projects/$FIREBASE_PROJECT_ID/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId"
        val commitUrl =
            "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                "/databases/$FIRESTORE_DATABASE_ID/documents:commit?key=$FIREBASE_API_KEY"

        fun strVal(value: String): JsonObject = JsonObject().apply { addProperty("stringValue", value) }

        val fieldsObj = JsonObject().apply {
            add("playlistsJson", strVal(playlistsJson))
        }

        val updateObj = JsonObject().apply {
            addProperty("name", documentName)
            add("fields", fieldsObj)
        }

        val updateMaskObj = JsonObject().apply {
            add("fieldPaths", JsonArray().apply { add("playlistsJson") })
        }

        val updatedAtTransform = JsonObject().apply {
            addProperty("fieldPath", "updatedAt")
            addProperty("setToServerValue", "REQUEST_TIME")
        }

        val writeObj = JsonObject().apply {
            add("update", updateObj)
            add("updateMask", updateMaskObj)
            add("updateTransforms", JsonArray().apply { add(updatedAtTransform) })
            add("currentDocument", JsonObject().apply { addProperty("exists", true) })
        }

        val rootBody = JsonObject().apply {
            add("writes", JsonArray().apply { add(writeObj) })
        }

        val request = Request.Builder()
            .url(commitUrl)
            .post(rootBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    true
                } else if (response.code == 404 || response.code == 400) {
                    val (created, _) = registerDeviceIfMissing(credentials, playlistsJson)
                    created
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    /**
     * Pushes favorites, recently watched channels/VOD, and Movies/Series watch progress
     * to `/deviceSync/{MAC}_{KEY}` (`userStateJson`) so they survive app updates and reinstalls.
     */
    suspend fun pushUserStateToCloud(
        credentials: DeviceCredentials,
        userState: CloudUserState
    ): Boolean = withContext(Dispatchers.IO) {
        val userStateJson = serializeUserStateToJson(userState)
        val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
        val documentName =
            "projects/$FIREBASE_PROJECT_ID/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId"
        val commitUrl =
            "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                "/databases/$FIRESTORE_DATABASE_ID/documents:commit?key=$FIREBASE_API_KEY"

        fun strVal(value: String): JsonObject = JsonObject().apply { addProperty("stringValue", value) }

        val fieldsObj = JsonObject().apply {
            add("userStateJson", strVal(userStateJson))
        }

        val updateObj = JsonObject().apply {
            addProperty("name", documentName)
            add("fields", fieldsObj)
        }

        val updateMaskObj = JsonObject().apply {
            add("fieldPaths", JsonArray().apply { add("userStateJson") })
        }

        val updatedAtTransform = JsonObject().apply {
            addProperty("fieldPath", "updatedAt")
            addProperty("setToServerValue", "REQUEST_TIME")
        }

        val writeObj = JsonObject().apply {
            add("update", updateObj)
            add("updateMask", updateMaskObj)
            add("updateTransforms", JsonArray().apply { add(updatedAtTransform) })
            add("currentDocument", JsonObject().apply { addProperty("exists", true) })
        }

        val rootBody = JsonObject().apply {
            add("writes", JsonArray().apply { add(writeObj) })
        }

        val request = Request.Builder()
            .url(commitUrl)
            .post(rootBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    true
                } else if (response.code == 404 || response.code == 400) {
                    val (created, _) = registerDeviceIfMissing(
                        credentials = credentials,
                        initialPlaylistsJson = "[]",
                        initialUserStateJson = userStateJson
                    )
                    created
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    /**
     * Pushes remote-synced settings (parental PIN lock, color theme, language, stream format,
     * decoder engine, or cache clear timestamp) from the Android TV app back to `/deviceSync/{MAC}_{KEY}`
     * so the web portal always displays up-to-date TV state.
     */
    suspend fun pushRemoteSettingsToCloud(
        credentials: DeviceCredentials,
        parentalEnabled: Boolean? = null,
        parentalPin: String? = null,
        theme: String? = null,
        language: String? = null,
        streamFormat: String? = null,
        playerEngine: String? = null,
        cacheClearedAt: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
        val documentName =
            "projects/$FIREBASE_PROJECT_ID/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId"
        val commitUrl =
            "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                "/databases/$FIRESTORE_DATABASE_ID/documents:commit?key=$FIREBASE_API_KEY"

        fun strVal(value: String): JsonObject = JsonObject().apply { addProperty("stringValue", value) }
        fun boolVal(value: Boolean): JsonObject = JsonObject().apply { addProperty("booleanValue", value) }

        val validThemes = setOf(
            "diamond_neon", "diamond_gold", "diamond_navy", "diamond_luna", "diamond_buddy", "diamond_oled",
            "diamond_marquee", "diamond_pulse", "diamond_light", "diamond_hula", "diamond_mary",
            "diamond_zone", "diamond_ember", "diamond_jade", "diamond_dusk", "diamond_mesa",
            "sapphire_dark", "obsidian_pro", "midnight_cinema"
        )
        val validLanguages = setOf("en", "fr", "ar", "es", "pt", "it", "ru", "el")

        val fieldsObj = JsonObject()
        val maskPaths = JsonArray()

        if (parentalEnabled != null) {
            fieldsObj.add("parentalEnabled", boolVal(parentalEnabled))
            maskPaths.add("parentalEnabled")
        }
        if (parentalPin != null && parentalPin.length == 4 && parentalPin.all { it.isDigit() }) {
            fieldsObj.add("parentalPin", strVal(parentalPin))
            maskPaths.add("parentalPin")
        }
        if (theme != null && theme in validThemes) {
            fieldsObj.add("theme", strVal(theme))
            maskPaths.add("theme")
        }
        if (language != null && language in validLanguages) {
            fieldsObj.add("language", strVal(language))
            maskPaths.add("language")
        }
        if (streamFormat != null && (streamFormat == "m3u8" || streamFormat == "ts")) {
            fieldsObj.add("streamFormat", strVal(streamFormat))
            maskPaths.add("streamFormat")
        }
        if (playerEngine != null && (playerEngine == "exoplayer_hw" || playerEngine == "exoplayer_sw")) {
            fieldsObj.add("playerEngine", strVal(playerEngine))
            maskPaths.add("playerEngine")
        }
        if (cacheClearedAt != null && cacheClearedAt.length <= 64) {
            fieldsObj.add("cacheClearedAt", strVal(cacheClearedAt))
            maskPaths.add("cacheClearedAt")
        }

        if (maskPaths.size() == 0) return@withContext false

        val updateObj = JsonObject().apply {
            addProperty("name", documentName)
            add("fields", fieldsObj)
        }
        val updateMaskObj = JsonObject().apply {
            add("fieldPaths", maskPaths)
        }
        val updatedAtTransform = JsonObject().apply {
            addProperty("fieldPath", "updatedAt")
            addProperty("setToServerValue", "REQUEST_TIME")
        }
        val writeObj = JsonObject().apply {
            add("update", updateObj)
            add("updateMask", updateMaskObj)
            add("updateTransforms", JsonArray().apply { add(updatedAtTransform) })
            add("currentDocument", JsonObject().apply { addProperty("exists", true) })
        }
        val rootBody = JsonObject().apply {
            add("writes", JsonArray().apply { add(writeObj) })
        }
        val request = Request.Builder()
            .url(commitUrl)
            .post(rootBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    true
                } else if (response.code == 404 || response.code == 400) {
                    val (created, _) = registerDeviceIfMissing(credentials)
                    if (created) {
                        okHttpClient.newCall(request).execute().use { retry -> retry.isSuccessful }
                    } else {
                        false
                    }
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    suspend fun fetchDeviceSync(credentials: DeviceCredentials): CloudSyncResult =
        withContext(Dispatchers.IO) {
            val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
            val endpoint =
                "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                    "/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId" +
                    "?key=$FIREBASE_API_KEY"

            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .build()

            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        val (registered, expiresIso) = registerDeviceIfMissing(credentials)
                        return@withContext if (registered) {
                            val plSig = "trial_7_days|$expiresIso|ts|exoplayer_hw|[]"
                            CloudSyncResult(
                                synced = true,
                                licenseStatus = LicenseStatus.TRIAL_7_DAYS,
                                expiresAt = expiresIso,
                                parentalEnabled = false,
                                parentalPin = "0000",
                                theme = "diamond_neon",
                                language = "en",
                                cacheClearedAt = "",
                                streamFormat = "ts",
                                playerEngine = "exoplayer_hw",
                                playlists = emptyList(),
                                userState = null,
                                statusNote = "Device registered · Ready to add playlist on Web Portal",
                                syncSignature = "$plSig|false|0000|diamond_neon|en|",
                                playlistOnlySignature = plSig
                            )
                        } else {
                            CloudSyncResult(
                                synced = false,
                                statusNote = "Device not yet synced on Web Portal"
                            )
                        }
                    }
                    if (!response.isSuccessful) {
                        return@withContext CloudSyncResult(
                            synced = false,
                            statusNote = "Cloud sync HTTP ${response.code}"
                        )
                    }

                    val rawBody = response.body?.string().orEmpty()
                    if (rawBody.isBlank()) {
                        return@withContext CloudSyncResult(synced = false, statusNote = "Empty cloud response")
                    }

                    val root = JsonParser.parseString(rawBody).asJsonObject
                    val fields = root.getAsJsonObject("fields")
                        ?: return@withContext CloudSyncResult(synced = false, statusNote = "Missing sync fields")

                    fun fieldString(key: String, fallback: String = ""): String {
                        val node = fields.getAsJsonObject(key) ?: return fallback
                        return node.get("stringValue")?.asString ?: fallback
                    }

                    fun fieldBoolOrNull(key: String): Boolean? {
                        val node = fields.getAsJsonObject(key) ?: return null
                        return node.get("booleanValue")?.asBoolean
                    }

                    val licenseStr = fieldString("licenseType", "trial_7_days")
                    val expiresAt = fieldString("expiresAt", "15 days")
                    val parentalEnabled = fieldBoolOrNull("parentalEnabled")
                    val parentalPin = fieldString("parentalPin", "0000")
                    val theme = fieldString("theme", "")
                    val language = fieldString("language", "")
                    val cacheClearedAt = fieldString("cacheClearedAt", "")
                    val streamFormat = fieldString("streamFormat", "ts").ifBlank { "ts" }
                    val playerEngine = fieldString("playerEngine", "exoplayer_hw").ifBlank { "exoplayer_hw" }
                    val playlistsJson = fieldString("playlistsJson", "[]")
                    val userStateRaw = fieldString("userStateJson", "")
                    val playlistSig = "$licenseStr|$expiresAt|$streamFormat|$playerEngine|$playlistsJson"
                    val signature = "$playlistSig|${parentalEnabled ?: ""}|$parentalPin|$theme|$language|$cacheClearedAt"

                    val licenseStatus = when (licenseStr) {
                        "active_yearly" -> LicenseStatus.ACTIVE_YEARLY
                        "active_lifetime" -> LicenseStatus.ACTIVE_LIFETIME
                        "expired" -> LicenseStatus.EXPIRED
                        else -> LicenseStatus.TRIAL_7_DAYS
                    }

                    val playlists = parsePlaylistsJson(playlistsJson)
                    val parsedUserState = parseUserStateJson(userStateRaw)

                    CloudSyncResult(
                        synced = true,
                        licenseStatus = licenseStatus,
                        expiresAt = expiresAt,
                        parentalEnabled = parentalEnabled,
                        parentalPin = parentalPin,
                        theme = theme,
                        language = language,
                        cacheClearedAt = cacheClearedAt,
                        streamFormat = streamFormat,
                        playerEngine = playerEngine,
                        playlists = playlists,
                        userState = parsedUserState,
                        statusNote = "Cloud synced (${playlists.size} playlist(s))",
                        syncSignature = signature,
                        playlistOnlySignature = playlistSig
                    )
                }
            }.getOrElse { err ->
                CloudSyncResult(
                    synced = false,
                    statusNote = "Offline: ${err.message ?: "network error"}"
                )
            }
        }

    fun serializeUserStateToJson(state: CloudUserState): String {
        val favChannels = state.favoriteChannelIds.distinct().take(250)
        val favVods = state.favoriteVodIds.distinct().take(250)
        val recentChannels = state.recentChannelIds.distinct().take(30)
        val recentVods = state.recentVodIds.distinct().take(30)
        var progressList = state.watchProgress
            .sortedByDescending { it.lastUpdated }
            .distinctBy { it.contentId }
            .take(80)

        fun buildJson(items: List<CloudWatchProgress>): String {
            val root = JsonObject()
            root.add("favCh", JsonArray().apply { favChannels.forEach { add(it.take(80)) } })
            root.add("favVod", JsonArray().apply { favVods.forEach { add(it.take(80)) } })
            root.add("recCh", JsonArray().apply { recentChannels.forEach { add(it.take(80)) } })
            root.add("recVod", JsonArray().apply { recentVods.forEach { add(it.take(80)) } })
            root.add("prog", JsonArray().apply {
                items.forEach { p ->
                    val obj = JsonObject().apply {
                        addProperty("id", p.contentId.take(100))
                        addProperty("type", p.contentType.take(16))
                        if (!p.seriesId.isNullOrBlank()) addProperty("sid", p.seriesId.take(100))
                        addProperty("t", p.title.take(120))
                        if (p.subtitle.isNotBlank()) addProperty("sub", p.subtitle.take(120))
                        if (p.posterUrl.isNotBlank()) addProperty("img", p.posterUrl.take(360))
                        if (p.streamUrl.isNotBlank()) addProperty("url", p.streamUrl.take(420))
                        addProperty("pos", p.positionMs)
                        addProperty("dur", p.durationMs)
                        addProperty("done", p.isCompleted)
                        addProperty("ts", p.lastUpdated)
                    }
                    add(obj)
                }
            })
            root.addProperty("u", state.updatedAtMs)
            return root.toString()
        }

        var encoded = buildJson(progressList)
        while (encoded.length > MAX_USER_STATE_JSON_LEN && progressList.isNotEmpty()) {
            progressList = progressList.dropLast((progressList.size / 4).coerceAtLeast(1))
            encoded = buildJson(progressList)
        }
        return encoded.take(MAX_USER_STATE_JSON_LEN)
    }

    private fun parseUserStateJson(raw: String): CloudUserState? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed == "{}") return null
        return runCatching {
            val el = JsonParser.parseString(trimmed)
            if (!el.isJsonObject) return@runCatching null
            val obj = el.asJsonObject

            fun stringArray(key: String, altKey: String = ""): List<String> {
                val arr = obj.getAsJsonArray(key)
                    ?: (if (altKey.isNotBlank()) obj.getAsJsonArray(altKey) else null)
                    ?: return emptyList()
                return arr.mapNotNull { item ->
                    if (item != null && !item.isJsonNull) item.asString.takeIf { it.isNotBlank() } else null
                }
            }

            val progArr = obj.getAsJsonArray("prog") ?: obj.getAsJsonArray("watchProgress")
            val progress = progArr?.mapNotNull { item ->
                if (item == null || !item.isJsonObject) return@mapNotNull null
                val p = item.asJsonObject
                val id = (p.get("id") ?: p.get("contentId"))?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val type = (p.get("type") ?: p.get("contentType"))?.takeIf { !it.isJsonNull }?.asString ?: "MOVIE"
                val sid = (p.get("sid") ?: p.get("seriesId"))?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                val title = (p.get("t") ?: p.get("title"))?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val subtitle = (p.get("sub") ?: p.get("subtitle"))?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val poster = (p.get("img") ?: p.get("posterUrl"))?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val url = (p.get("url") ?: p.get("streamUrl"))?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val pos = (p.get("pos") ?: p.get("positionMs"))?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                val dur = (p.get("dur") ?: p.get("durationMs"))?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                val done = (p.get("done") ?: p.get("isCompleted"))?.takeIf { !it.isJsonNull }?.asBoolean ?: false
                val ts = (p.get("ts") ?: p.get("lastUpdated"))?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                CloudWatchProgress(
                    contentId = id,
                    contentType = type,
                    seriesId = sid,
                    title = title,
                    subtitle = subtitle,
                    posterUrl = poster,
                    streamUrl = url,
                    positionMs = pos,
                    durationMs = dur,
                    isCompleted = done,
                    lastUpdated = ts
                )
            }.orEmpty()

            val updatedAt = (obj.get("u") ?: obj.get("updatedAtMs"))?.takeIf { !it.isJsonNull }?.asLong ?: 0L

            CloudUserState(
                favoriteChannelIds = stringArray("favCh", "favoriteChannelIds"),
                favoriteVodIds = stringArray("favVod", "favoriteVodIds"),
                recentChannelIds = stringArray("recCh", "recentChannelIds"),
                recentVodIds = stringArray("recVod", "recentVodIds"),
                watchProgress = progress,
                updatedAtMs = updatedAt
            )
        }.getOrNull()
    }

    private fun serializePlaylistsToJson(playlists: List<SavedPlaylistConfig>): String {
        val arr = JsonArray()
        playlists.take(20).forEach { pl ->
            val obj = JsonObject().apply {
                addProperty("id", pl.id)
                addProperty("name", pl.name.take(80))
                addProperty("type", pl.type)
                addProperty("m3uUrl", pl.m3uUrl.take(2000))
                addProperty("epgUrl", pl.epgUrl.take(2000))
                addProperty("serverUrl", pl.serverUrl.take(500))
                addProperty("username", pl.username.take(120))
                addProperty("password", pl.password.take(120))
                addProperty("isPinProtected", false)
                addProperty("isActive", pl.isActive)
            }
            arr.add(obj)
        }
        return arr.toString()
    }

    private fun parsePlaylistsJson(raw: String): List<SavedPlaylistConfig> {
        return runCatching {
            val element: JsonElement = JsonParser.parseString(raw)
            if (!element.isJsonArray) return emptyList()
            element.asJsonArray.mapNotNull { item ->
                if (!item.isJsonObject) return@mapNotNull null
                val obj = item.asJsonObject
                val id = obj.get("id")?.asString ?: return@mapNotNull null
                val name = obj.get("name")?.asString?.ifBlank { "Playlist Web" } ?: "Playlist Web"
                val type = obj.get("type")?.asString ?: "m3u"
                val m3uUrl = obj.get("m3uUrl")?.asString.orEmpty()
                val epgUrl = obj.get("epgUrl")?.asString.orEmpty()
                val serverUrl = obj.get("serverUrl")?.asString.orEmpty()
                val username = obj.get("username")?.asString.orEmpty()
                val password = obj.get("password")?.asString.orEmpty()
                val isActive = obj.get("isActive")?.asBoolean ?: false
                SavedPlaylistConfig(
                    id = id,
                    name = name,
                    type = type,
                    m3uUrl = m3uUrl,
                    epgUrl = epgUrl,
                    serverUrl = serverUrl,
                    username = username,
                    password = password,
                    isActive = isActive
                )
            }
        }.getOrDefault(emptyList())
    }
}
