package com.diamondplus.player.data.remote

import android.net.Uri
import android.util.Base64
import android.util.Xml
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.EpgProgramEntity
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class EpgNowNext(
    val currentTitle: String = "",
    val currentTimeRange: String = "",
    val currentDescription: String = "",
    val progressFraction: Float = 0f,
    val nextTitle: String = "",
    val nextStartTime: String = ""
)

@Singleton
class EpgManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val mediaDao: DiamondMediaDao
) {
    private val localTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    private val xmltvFormatterWithOffset: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.US)

    private val xmltvFormatterNoOffset: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.US)

    /**
     * Streams XMLTV (.xml or .xml.gz) into Room in batches of 2,000 programmes,
     * keeping only programs within [-2h, +36h] around now for ultra-fast local lookups.
     */
    suspend fun syncXmltvIntoRoom(xmltvUrl: String): Int = withContext(Dispatchers.IO) {
        val cleanUrl = xmltvUrl.trim()
        if (cleanUrl.isBlank()) return@withContext 0

        val req = Request.Builder()
            .url(cleanUrl)
            .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            .build()

        val nowMs = System.currentTimeMillis()
        val minKeepMs = nowMs - 2L * 3600L * 1000L
        val maxKeepMs = nowMs + 36L * 3600L * 1000L

        var inserted = 0
        runCatching {
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use
                val rawStream = res.body?.byteStream() ?: return@use
                val buffered = BufferedInputStream(rawStream, 64 * 1024)
                buffered.mark(2)
                val b1 = buffered.read()
                val b2 = buffered.read()
                buffered.reset()
                val isGzip = (b1 == 0x1f && b2 == 0x8b) || cleanUrl.endsWith(".gz", ignoreCase = true)
                val xmlStream: InputStream = if (isGzip) GZIPInputStream(buffered) else buffered

                mediaDao.clearEpg()
                val batch = ArrayList<EpgProgramEntity>(2000)

                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(xmlStream, "UTF-8")

                var currentChannelId = ""
                var currentStartMs = 0L
                var currentEndMs = 0L
                var currentTitle = ""
                var currentDesc = ""
                var inProgramme = false

                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name.lowercase(Locale.US)) {
                                "programme" -> {
                                    inProgramme = true
                                    currentChannelId = parser.getAttributeValue(null, "channel").orEmpty().trim()
                                    currentStartMs = parseXmltvUtcMillis(parser.getAttributeValue(null, "start"))
                                    currentEndMs = parseXmltvUtcMillis(parser.getAttributeValue(null, "stop"))
                                    currentTitle = ""
                                    currentDesc = ""
                                }
                                "title" -> if (inProgramme) {
                                    currentTitle = parser.nextText().orEmpty().trim()
                                }
                                "desc" -> if (inProgramme) {
                                    currentDesc = parser.nextText().orEmpty().trim()
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name.equals("programme", ignoreCase = true) && inProgramme) {
                                inProgramme = false
                                if (currentChannelId.isNotBlank() &&
                                    currentTitle.isNotBlank() &&
                                    currentEndMs > minKeepMs &&
                                    currentStartMs < maxKeepMs &&
                                    currentEndMs > currentStartMs
                                ) {
                                    batch.add(
                                        EpgProgramEntity(
                                            id = "${currentChannelId}_$currentStartMs",
                                            channelId = currentChannelId,
                                            title = currentTitle,
                                            description = currentDesc,
                                            startUtcMillis = currentStartMs,
                                            endUtcMillis = currentEndMs
                                        )
                                    )
                                    inserted++
                                    if (batch.size >= 2000) {
                                        mediaDao.upsertEpgPrograms(batch.toList())
                                        batch.clear()
                                    }
                                }
                            }
                        }
                    }
                    eventType = parser.next()
                }
                if (batch.isNotEmpty()) {
                    mediaDao.upsertEpgPrograms(batch)
                }
            }
        }
        inserted
    }

    /**
     * Resolves Now / Next EPG for a channel using local Room XMLTV cache first,
     * falling back to Xtream `get_short_epg` when needed, and formatting times
     * strictly in the device's system timezone (`ZoneId.systemDefault()`) + manual EPG Time Shift.
     */
    suspend fun resolveNowNext(
        channel: ChannelEntity,
        activePlaylist: SavedPlaylistConfig?,
        timeShiftHours: Int
    ): EpgNowNext = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val shiftMs = timeShiftHours * 3600L * 1000L
        val zone = ZoneId.systemDefault()

        // 1. Query Room EPG cache
        val epgKey = channel.epgChannelId.trim()
        var programs = if (epgKey.isNotBlank()) {
            mediaDao.getUpcomingEpgForChannel(epgKey, nowMs - shiftMs)
        } else {
            emptyList()
        }

        // 2. Fallback to Xtream short EPG live endpoint if Room cache has nothing for this channel
        if (programs.isEmpty() && activePlaylist != null) {
            programs = fetchXtreamShortEpg(channel, activePlaylist)
        }

        if (programs.isEmpty()) {
            return@withContext EpgNowNext(
                currentTitle = channel.currentProgramTitle.ifBlank { "Flux en direct" },
                nextTitle = channel.nextProgramTitle
            )
        }

        val shifted = programs.map { p ->
            p.copy(
                startUtcMillis = p.startUtcMillis + shiftMs,
                endUtcMillis = p.endUtcMillis + shiftMs
            )
        }

        val current = shifted.firstOrNull { nowMs in it.startUtcMillis..it.endUtcMillis }
            ?: shifted.first()
        val next = shifted.firstOrNull { it.startUtcMillis >= current.endUtcMillis }
            ?: shifted.getOrNull(1)

        val startLocal = Instant.ofEpochMilli(current.startUtcMillis).atZone(zone).format(localTimeFormatter)
        val endLocal = Instant.ofEpochMilli(current.endUtcMillis).atZone(zone).format(localTimeFormatter)
        val totalDuration = (current.endUtcMillis - current.startUtcMillis).coerceAtLeast(1L)
        val elapsed = (nowMs - current.startUtcMillis).coerceIn(0L, totalDuration)
        val progress = (elapsed.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)

        val nextStartLocal = next?.let {
            Instant.ofEpochMilli(it.startUtcMillis).atZone(zone).format(localTimeFormatter)
        }.orEmpty()

        EpgNowNext(
            currentTitle = current.title,
            currentTimeRange = "$startLocal - $endLocal",
            currentDescription = current.description,
            progressFraction = progress,
            nextTitle = next?.title.orEmpty(),
            nextStartTime = nextStartLocal
        )
    }

    private fun fetchXtreamShortEpg(
        channel: ChannelEntity,
        playlist: SavedPlaylistConfig
    ): List<EpgProgramEntity> {
        val streamIdFromUrl = channel.streamUrl
            .substringAfterLast("/")
            .substringBefore(".")
            .substringBefore("?")
            .takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: return emptyList()

        val (base, userRaw, passRaw) = resolveXtreamCreds(playlist, channel.streamUrl) ?: return emptyList()
        val user = Uri.encode(userRaw)
        val pass = Uri.encode(passRaw)
        val url = "$base/player_api.php?username=$user&password=$pass&action=get_short_epg&stream_id=$streamIdFromUrl&limit=4"

        return runCatching {
            okHttpClient.newCall(Request.Builder().url(url).header("User-Agent", "VLC/3.0.20").build()).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string().orEmpty()
                val root = JsonParser.parseString(body).asJsonObject
                val listings = root.getAsJsonArray("epg_listings") ?: return emptyList()
                val result = ArrayList<EpgProgramEntity>()
                listings.forEach { el ->
                    if (el.isJsonObject) {
                        val obj = el.asJsonObject
                        val titleRaw = obj.get("title")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                        val descRaw = obj.get("description")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                        val startTs = obj.get("start_timestamp")?.takeIf { !it.isJsonNull }?.asLong?.times(1000L)
                            ?: parseXtreamDateTimeUtc(obj.get("start")?.asString)
                        val stopTs = obj.get("stop_timestamp")?.takeIf { !it.isJsonNull }?.asLong?.times(1000L)
                            ?: parseXtreamDateTimeUtc(obj.get("end")?.asString)
                        if (startTs > 0L && stopTs > startTs) {
                            result.add(
                                EpgProgramEntity(
                                    id = "${channel.id}_$startTs",
                                    channelId = channel.epgChannelId.ifBlank { channel.id },
                                    title = decodeBase64IfNeeded(titleRaw),
                                    description = decodeBase64IfNeeded(descRaw),
                                    startUtcMillis = startTs,
                                    endUtcMillis = stopTs
                                )
                            )
                        }
                    }
                }
                result
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeBase64IfNeeded(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return runCatching {
            val decoded = String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8).trim()
            if (decoded.isNotBlank() && decoded.none { it.code < 32 && it != '\n' && it != '\r' }) {
                decoded
            } else {
                trimmed
            }
        }.getOrDefault(trimmed)
    }

    private fun parseXmltvUtcMillis(raw: String?): Long {
        val cleaned = raw.orEmpty().trim()
        if (cleaned.isBlank()) return 0L
        return runCatching {
            ZonedDateTime.parse(cleaned, xmltvFormatterWithOffset).toInstant().toEpochMilli()
        }.getOrElse {
            runCatching {
                val digits = cleaned.take(14)
                java.time.LocalDateTime.parse(digits, xmltvFormatterNoOffset)
                    .atZone(ZoneId.of("UTC"))
                    .toInstant()
                    .toEpochMilli()
            }.getOrDefault(0L)
        }
    }

    private fun parseXtreamDateTimeUtc(raw: String?): Long {
        val cleaned = raw.orEmpty().trim()
        if (cleaned.isBlank()) return 0L
        return runCatching {
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
            java.time.LocalDateTime.parse(cleaned, fmt)
                .atZone(ZoneId.of("UTC"))
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(0L)
    }

    private fun resolveXtreamCreds(
        playlist: SavedPlaylistConfig,
        streamUrl: String
    ): Triple<String, String, String>? {
        val rawServer = playlist.serverUrl.trim().trimEnd('/')
        if (rawServer.isNotBlank() && playlist.username.isNotBlank()) {
            val base = if (rawServer.startsWith("http", ignoreCase = true)) rawServer else "http://$rawServer"
            return Triple(base, playlist.username.trim(), playlist.password.trim())
        }
        // Fallback 1: parse get.php?username=...&password=...
        runCatching {
            val uri = Uri.parse(playlist.m3uUrl.trim())
            val user = uri.getQueryParameter("username")?.trim().orEmpty()
            val pass = uri.getQueryParameter("password")?.trim().orEmpty()
            if (user.isNotBlank() && pass.isNotBlank() && uri.scheme != null && uri.host != null) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                return Triple("${uri.scheme}://${uri.host}$portPart", user, pass)
            }
        }
        // Fallback 2: parse /live/{user}/{pass}/{streamId}.ts
        runCatching {
            val uri = Uri.parse(streamUrl)
            val segments = uri.pathSegments
            val liveIdx = segments.indexOf("live")
            if (liveIdx >= 0 && segments.size >= liveIdx + 4 && uri.scheme != null && uri.host != null) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                return Triple(
                    "${uri.scheme}://${uri.host}$portPart",
                    segments[liveIdx + 1],
                    segments[liveIdx + 2]
                )
            }
        }
        return null
    }
}
