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
    val id: String,
    val type: String = "MOVIE",
    val seriesId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val posterUrl: String = "",
    val streamUrl: String = "",
    val posMs: Long = 0L,
    val durMs: Long = 0L,
    val completed: Boolean = false,
    val updatedMs: Long = 0L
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
    val expiresAt: String = "Essai 15 jours",
    val parentalPin: String = "0000",
    val streamFormat: String = "ts",
    val playerEngine: String = "exoplayer_hw",
    val playlists: List<SavedPlaylistConfig> = emptyList(),
    val userState: CloudUserState? = null,
    val statusNote: String = "",
    val syncSignature: String = ""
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
    }

    /**
     * Automatically registers this device's permanent MAC + 6-digit Device Key in Firestore
     * on first launch (`/deviceSync/{MAC}_{KEY}`) so the client can immediately connect on
     * the web portal without email and push/pull playlists in real time.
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

        val fieldsObj = JsonObject().apply {
            add("deviceId", strVal(credentials.documentId))
            add("macAddress", strVal(credentials.macAddress.uppercase(Locale.US)))
            add("deviceKey", strVal(credentials.deviceKey))
            add("ownerId", strVal("device_self"))
            add("pairedClientUid", strVal(""))
            add("licenseType", strVal("trial_7_days"))
            add("expiresAt", strVal(fifteenDaysLaterIso))
            add("parentalPin", strVal("0000"))
            add("theme", strVal("sapphire_dark"))
            add("streamFormat", strVal("ts"))
            add("playerEngine", strVal("exoplayer_hw"))
            add("language", strVal("en"))
            add("playlistsJson", strVal(initialPlaylistsJson))
            if (initialUserStateJson.isNotBlank()) {
                add("userStateJson", strVal(initialUserStateJson))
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
     * Pushes favorites, recently watched channels/VOD, and watch progress (Continue Watching)
     * to `/deviceSync/{MAC}_{KEY}.userStateJson` so updating or reinstalling the app preserves them.
     */
    suspend fun pushUserStateToCloud(
        credentials: DeviceCredentials,
        userState: CloudUserState
    ): Boolean = withContext(Dispatchers.IO) {
        val stateJson = serializeUserStateToJson(userState)
        val syncDocId = "${credentials.documentId}_${credentials.deviceKey}"
        val documentName =
            "projects/$FIREBASE_PROJECT_ID/databases/$FIRESTORE_DATABASE_ID/documents/deviceSync/$syncDocId"
        val commitUrl =
            "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
                "/databases/$FIRESTORE_DATABASE_ID/documents:commit?key=$FIREBASE_API_KEY"

        fun strVal(value: String): JsonObject = JsonObject().apply { addProperty("stringValue", value) }

        val fieldsObj = JsonObject().apply {
            add("userStateJson", strVal(stateJson))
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
                        initialUserStateJson = stateJson
                    )
                    created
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
                            CloudSyncResult(
                                synced = true,
                                licenseStatus = LicenseStatus.TRIAL_7_DAYS,
                                expiresAt = expiresIso,
                                parentalPin = "0000",
                                streamFormat = "ts",
                                playerEngine = "exoplayer_hw",
                                playlists = emptyList(),
                                userState = null,
                                statusNote = "Appareil enregistré · Prêt pour ajout de playlist sur le portail web",
                                syncSignature = "trial_7_days|$expiresIso|0000|ts|exoplayer_hw|[]"
                            )
                        } else {
                            CloudSyncResult(
                                synced = false,
                                statusNote = "Appareil non encore synchronisé sur le portail web"
                            )
                        }
                    }
                    if (!response.isSuccessful) {
                        return@withContext CloudSyncResult(
                            synced = false,
                            statusNote = "Sync cloud HTTP ${response.code}"
                        )
                    }

                    val rawBody = response.body?.string().orEmpty()
                    if (rawBody.isBlank()) {
                        return@withContext CloudSyncResult(synced = false, statusNote = "Réponse cloud vide")
                    }

                    val root = JsonParser.parseString(rawBody).asJsonObject
                    val fields = root.getAsJsonObject("fields")
                        ?: return@withContext CloudSyncResult(synced = false, statusNote = "Champs sync absents")

                    fun fieldString(key: String, fallback: String = ""): String {
                        val node = fields.getAsJsonObject(key) ?: return fallback
                        return node.get("stringValue")?.asString ?: fallback
                    }

                    val licenseStr = fieldString("licenseType", "trial_7_days")
                    val expiresAt = fieldString("expiresAt", "15 jours")
                    val parentalPin = fieldString("parentalPin", "0000")
                    val streamFormat = fieldString("streamFormat", "ts").ifBlank { "ts" }
                    val playerEngine = fieldString("playerEngine", "exoplayer_hw").ifBlank { "exoplayer_hw" }
                    val playlistsJson = fieldString("playlistsJson", "[]")
                    val userStateJson = fieldString("userStateJson", "")
                    val signature = "$licenseStr|$expiresAt|$parentalPin|$streamFormat|$playerEngine|$playlistsJson"

                    val licenseStatus = when (licenseStr) {
                        "active_yearly" -> LicenseStatus.ACTIVE_YEARLY
                        "active_lifetime" -> LicenseStatus.ACTIVE_LIFETIME
                        "expired" -> LicenseStatus.EXPIRED
                        else -> LicenseStatus.TRIAL_7_DAYS
                    }

                    val playlists = parsePlaylistsJson(playlistsJson)
                    val userState = parseUserStateJson(userStateJson)

                    CloudSyncResult(
                        synced = true,
                        licenseStatus = licenseStatus,
                        expiresAt = expiresAt,
                        parentalPin = parentalPin,
                        streamFormat = streamFormat,
                        playerEngine = playerEngine,
                        playlists = playlists,
                        userState = userState,
                        statusNote = "Cloud synchronisé (${playlists.size} playlist(s))",
                        syncSignature = signature
                    )
                }
            }.getOrElse { err ->
                CloudSyncResult(
                    synced = false,
                    statusNote = "Hors-ligne: ${err.message ?: "erreur réseau"}"
                )
            }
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

    private fun serializeUserStateToJson(state: CloudUserState): String {
        fun buildJson(
            favCh: List<String>,
            favVod: List<String>,
            recCh: List<String>,
            recVod: List<String>,
            prog: List<CloudWatchProgress>
        ): String {
            val root = JsonObject()
            root.add("fc", JsonArray().apply { favCh.forEach { add(it.take(80)) } })
            root.add("fv", JsonArray().apply { favVod.forEach { add(it.take(80)) } })
            root.add("rc", JsonArray().apply { recCh.forEach { add(it.take(80)) } })
            root.add("rv", JsonArray().apply { recVod.forEach { add(it.take(80)) } })
            root.addProperty("ts", state.updatedAtMs)
            val wpArr = JsonArray()
            prog.forEach { wp ->
                val o = JsonObject().apply {
                    addProperty("id", wp.id.take(80))
                    addProperty("tp", wp.type.take(16))
                    if (!wp.seriesId.isNullOrBlank()) addProperty("sid", wp.seriesId.take(80))
                    addProperty("t", wp.title.take(120))
                    if (wp.subtitle.isNotBlank()) addProperty("st", wp.subtitle.take(80))
                    if (wp.posterUrl.isNotBlank()) addProperty("p", wp.posterUrl.take(350))
                    if (wp.streamUrl.isNotBlank()) addProperty("u", wp.streamUrl.take(500))
                    addProperty("pos", wp.posMs)
                    addProperty("dur", wp.durMs)
                    if (wp.completed) addProperty("done", true)
                    addProperty("at", wp.updatedMs)
                }
                wpArr.add(o)
            }
            root.add("wp", wpArr)
            return root.toString()
        }

        val sortedProg = state.watchProgress.sortedByDescending { it.updatedMs }
        val attemptLimits = listOf(
            Triple(500, 30, 80),
            Triple(300, 30, 45),
            Triple(180, 25, 25),
            Triple(80, 15, 10)
        )
        for ((favMax, recMax, wpMax) in attemptLimits) {
            val json = buildJson(
                favCh = state.favoriteChannelIds.take(favMax),
                favVod = state.favoriteVodIds.take(favMax),
                recCh = state.recentChannelIds.take(recMax),
                recVod = state.recentVodIds.take(recMax),
                prog = sortedProg.take(wpMax)
            )
            if (json.toByteArray(Charsets.UTF_8).size <= 46_000) {
                return json
            }
        }
        return buildJson(
            favCh = state.favoriteChannelIds.take(40),
            favVod = state.favoriteVodIds.take(40),
            recCh = state.recentChannelIds.take(10),
            recVod = state.recentVodIds.take(10),
            prog = sortedProg.take(4)
        )
    }

    private fun parseUserStateJson(raw: String): CloudUserState? {
        if (raw.isBlank()) return null
        return runCatching {
            val el = JsonParser.parseString(raw)
            if (!el.isJsonObject) return@runCatching null
            val obj = el.asJsonObject

            fun strList(key: String): List<String> {
                val arr = obj.getAsJsonArray(key) ?: return emptyList()
                return arr.mapNotNull { item ->
                    item?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
                }
            }

            val wpList = obj.getAsJsonArray("wp")?.mapNotNull { item ->
                if (item == null || !item.isJsonObject) return@mapNotNull null
                val w = item.asJsonObject
                val id = w.get("id")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                CloudWatchProgress(
                    id = id,
                    type = w.get("tp")?.takeIf { !it.isJsonNull }?.asString ?: "MOVIE",
                    seriesId = w.get("sid")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() },
                    title = w.get("t")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                    subtitle = w.get("st")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                    posterUrl = w.get("p")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                    streamUrl = w.get("u")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                    posMs = runCatching { w.get("pos")?.takeIf { !it.isJsonNull }?.asLong ?: 0L }.getOrDefault(0L),
                    durMs = runCatching { w.get("dur")?.takeIf { !it.isJsonNull }?.asLong ?: 0L }.getOrDefault(0L),
                    completed = runCatching { w.get("done")?.takeIf { !it.isJsonNull }?.asBoolean ?: false }.getOrDefault(false),
                    updatedMs = runCatching { w.get("at")?.takeIf { !it.isJsonNull }?.asLong ?: 0L }.getOrDefault(0L)
                )
            } ?: emptyList()

            CloudUserState(
                favoriteChannelIds = strList("fc"),
                favoriteVodIds = strList("fv"),
                recentChannelIds = strList("rc"),
                recentVodIds = strList("rv"),
                watchProgress = wpList,
                updatedAtMs = runCatching { obj.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: 0L }.getOrDefault(0L)
            )
        }.getOrNull()
    }
}
