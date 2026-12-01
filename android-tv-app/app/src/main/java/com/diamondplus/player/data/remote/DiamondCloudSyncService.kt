package com.diamondplus.player.data.remote

import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.ui.splash.LicenseStatus
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class CloudSyncResult(
    val synced: Boolean,
    val licenseStatus: LicenseStatus = LicenseStatus.TRIAL_7_DAYS,
    val expiresAt: String = "Essai 7 jours",
    val parentalPin: String = "0000",
    val streamFormat: String = "ts",
    val playerEngine: String = "exoplayer_hw",
    val playlists: List<SavedPlaylistConfig> = emptyList(),
    val statusNote: String = "",
    val syncSignature: String = ""
)

@Singleton
class DiamondCloudSyncService @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val WEB_PORTAL_URL =
            "https://ais-pre-xi6shmbeg6daphk7weybre-644785504436.europe-west3.run.app"

        private const val FIREBASE_PROJECT_ID = "peppy-oven-08f9p"
        private const val FIRESTORE_DATABASE_ID =
            "ai-studio-diamondmediaplay-f6d48b09-0b7b-43f1-af92-bc9a8099cf31"
        private const val FIREBASE_API_KEY =
            "AIzaSyBTXU2NEZEcNZtVcb1fOjgl1obTlMNQ2Fo"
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
                        return@withContext CloudSyncResult(
                            synced = false,
                            statusNote = "Appareil non encore synchronisé sur le portail web"
                        )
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
                    val expiresAt = fieldString("expiresAt", "7 jours")
                    val parentalPin = fieldString("parentalPin", "0000")
                    val streamFormat = fieldString("streamFormat", "ts").ifBlank { "ts" }
                    val playerEngine = fieldString("playerEngine", "exoplayer_hw").ifBlank { "exoplayer_hw" }
                    val playlistsJson = fieldString("playlistsJson", "[]")
                    val signature = "$licenseStr|$expiresAt|$parentalPin|$streamFormat|$playerEngine|$playlistsJson"

                    val licenseStatus = when (licenseStr) {
                        "active_yearly" -> LicenseStatus.ACTIVE_YEARLY
                        "active_lifetime" -> LicenseStatus.ACTIVE_LIFETIME
                        "expired" -> LicenseStatus.EXPIRED
                        else -> LicenseStatus.TRIAL_7_DAYS
                    }

                    val playlists = parsePlaylistsJson(playlistsJson)

                    CloudSyncResult(
                        synced = true,
                        licenseStatus = licenseStatus,
                        expiresAt = expiresAt,
                        parentalPin = parentalPin,
                        streamFormat = streamFormat,
                        playerEngine = playerEngine,
                        playlists = playlists,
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
