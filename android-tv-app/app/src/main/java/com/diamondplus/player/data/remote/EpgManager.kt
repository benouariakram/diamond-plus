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
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class EpgProgramSlot(
    val id: String,
    val title: String,
    val description: String = "",
    val startTimeLabel: String,
    val endTimeLabel: String,
    val timeRange: String,
    val startUtcMillis: Long,
    val endUtcMillis: Long,
    val rawStartUtcMillis: Long = startUtcMillis,
    val rawEndUtcMillis: Long = endUtcMillis,
    val durationMinutes: Int = 0,
    val isPast: Boolean = false
)

data class EpgNowNext(
    val currentTitle: String = "",
    val currentTimeRange: String = "",
    val currentDescription: String = "",
    val progressFraction: Float = 0f,
    val nextTitle: String = "",
    val nextStartTime: String = "",
    val upcomingPrograms: List<EpgProgramSlot> = emptyList(),
    val hasEpgData: Boolean = false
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

    private fun formatLocalHm(epochMs: Long): String = runCatching {
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(localTimeFormatter)
    }.getOrElse {
        runCatching {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
        }.getOrDefault("--:--")
    }

    private fun formatUtcCatchupStart(epochMs: Long): String = runCatching {
        Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.of("UTC"))
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm", Locale.US))
    }.getOrElse {
        SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(epochMs))
    }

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
        val minKeepMs = nowMs - 7L * 24L * 3600L * 1000L
        val maxKeepMs = nowMs + 48L * 3600L * 1000L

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
     * Resolves Current + up to 10 Upcoming EPG programs for a channel using local Room XMLTV cache first,
     * falling back to Xtream `get_short_epg` (limit=12) and `get_simple_data_table` when needed,
     * converting all timestamps strictly to the device's local timezone + manual EPG Time Shift.
     */
    suspend fun resolveNowNext(
        channel: ChannelEntity,
        activePlaylist: SavedPlaylistConfig?,
        timeShiftHours: Int
    ): EpgNowNext = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val shiftMs = timeShiftHours * 3600L * 1000L
        val effectiveNowUtc = nowMs - shiftMs

        // 1. Query Room XMLTV EPG cache (current + up to 10 upcoming ordered by startUtcMillis ASC)
        val epgKey = channel.epgChannelId.trim()
        var programs = if (epgKey.isNotBlank()) {
            runCatching {
                mediaDao.getUpcomingEpgForChannel(epgKey, effectiveNowUtc, limit = 11)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        // 2. Fallback to Xtream live EPG API if Room cache has no upcoming items (or <= 1 item)
        if (programs.size <= 1 && activePlaylist != null) {
            val xtreamPrograms = fetchXtreamUpcomingEpg(channel, activePlaylist, effectiveNowUtc)
            if (xtreamPrograms.size > programs.size) {
                programs = xtreamPrograms
            }
        }

        if (programs.isEmpty()) {
            return@withContext EpgNowNext(
                currentTitle = channel.currentProgramTitle.ifBlank { "Flux en direct" },
                nextTitle = channel.nextProgramTitle,
                upcomingPrograms = emptyList(),
                hasEpgData = false
            )
        }

        val shifted = programs
            .map { p ->
                p.copy(
                    startUtcMillis = p.startUtcMillis + shiftMs,
                    endUtcMillis = p.endUtcMillis + shiftMs
                )
            }
            .filter { it.endUtcMillis > nowMs }
            .sortedBy { it.startUtcMillis }
            .distinctBy { "${it.startUtcMillis}_${it.title}" }

        if (shifted.isEmpty()) {
            return@withContext EpgNowNext(
                currentTitle = channel.currentProgramTitle.ifBlank { "Flux en direct" },
                nextTitle = channel.nextProgramTitle,
                upcomingPrograms = emptyList(),
                hasEpgData = false
            )
        }

        val current = shifted.firstOrNull { nowMs in it.startUtcMillis..it.endUtcMillis }
            ?: shifted.first()

        val upcomingEntities = shifted
            .filter { it.id != current.id && it.startUtcMillis >= current.endUtcMillis }
            .ifEmpty { shifted.filter { it.id != current.id && it.startUtcMillis > current.startUtcMillis } }
            .take(10)

        val upcomingSlots = upcomingEntities.map { prog ->
            val pStart = formatLocalHm(prog.startUtcMillis)
            val pEnd = formatLocalHm(prog.endUtcMillis)
            EpgProgramSlot(
                id = prog.id,
                title = prog.title,
                description = prog.description,
                startTimeLabel = pStart,
                endTimeLabel = pEnd,
                timeRange = "$pStart - $pEnd",
                startUtcMillis = prog.startUtcMillis,
                endUtcMillis = prog.endUtcMillis,
                rawStartUtcMillis = prog.startUtcMillis - shiftMs,
                rawEndUtcMillis = prog.endUtcMillis - shiftMs,
                durationMinutes = ((prog.endUtcMillis - prog.startUtcMillis) / 60_000L).toInt().coerceAtLeast(1),
                isPast = false
            )
        }

        val startLocal = formatLocalHm(current.startUtcMillis)
        val endLocal = formatLocalHm(current.endUtcMillis)
        val totalDuration = (current.endUtcMillis - current.startUtcMillis).coerceAtLeast(1L)
        val elapsed = (nowMs - current.startUtcMillis).coerceIn(0L, totalDuration)
        val progress = (elapsed.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)

        val firstUpcoming = upcomingSlots.firstOrNull()

        EpgNowNext(
            currentTitle = current.title,
            currentTimeRange = "$startLocal - $endLocal",
            currentDescription = current.description,
            progressFraction = progress,
            nextTitle = firstUpcoming?.title.orEmpty(),
            nextStartTime = firstUpcoming?.startTimeLabel.orEmpty(),
            upcomingPrograms = upcomingSlots,
            hasEpgData = true
        )
    }

    /**
     * Resolves past & in-progress programs across the last [daysBack] days (up to 7 days)
     * from Room XMLTV cache and Xtream `get_simple_data_table`, ordered newest-first.
     */
    suspend fun resolveCatchupSchedule(
        channel: ChannelEntity,
        activePlaylist: SavedPlaylistConfig?,
        timeShiftHours: Int,
        daysBack: Int = 7
    ): List<EpgProgramSlot> = withContext(Dispatchers.IO) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val shiftMs = timeShiftHours * 3600L * 1000L
            val effectiveNowUtc = nowMs - shiftMs
            val clampedDays = daysBack.coerceIn(1, 7)
            val fromUtc = effectiveNowUtc - (clampedDays + 1L) * 24L * 3600L * 1000L
            val toUtc = effectiveNowUtc + 6L * 3600L * 1000L

            val epgKey = channel.epgChannelId.trim()
            val roomPrograms = if (epgKey.isNotBlank()) {
                runCatching {
                    mediaDao.getCatchupEpgForChannel(epgKey, fromUtc, toUtc, limit = 600)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val xtreamPrograms = if (activePlaylist != null) {
                fetchXtreamCatchupTable(channel, activePlaylist, effectiveNowUtc, clampedDays)
            } else {
                emptyList()
            }

            val combined = (roomPrograms + xtreamPrograms)
                .distinctBy { "${it.startUtcMillis}_${it.title}" }

            if (combined.isEmpty()) return@runCatching emptyList()

            val cutoffLocalMs = nowMs - (clampedDays.toLong() + 1L) * 24L * 3600L * 1000L

            combined
                .map { p ->
                    val shiftedStart = p.startUtcMillis + shiftMs
                    val shiftedEnd = p.endUtcMillis + shiftMs
                    val pStart = formatLocalHm(shiftedStart)
                    val pEnd = formatLocalHm(shiftedEnd)
                    EpgProgramSlot(
                        id = p.id,
                        title = p.title,
                        description = p.description,
                        startTimeLabel = pStart,
                        endTimeLabel = pEnd,
                        timeRange = "$pStart - $pEnd",
                        startUtcMillis = shiftedStart,
                        endUtcMillis = shiftedEnd,
                        rawStartUtcMillis = p.startUtcMillis,
                        rawEndUtcMillis = p.endUtcMillis,
                        durationMinutes = ((p.endUtcMillis - p.startUtcMillis) / 60_000L).toInt().coerceAtLeast(1),
                        isPast = shiftedEnd <= nowMs
                    )
                }
                .filter { it.startUtcMillis >= cutoffLocalMs && it.startUtcMillis <= nowMs }
                .sortedByDescending { it.startUtcMillis }
        }.getOrDefault(emptyList())
    }

    /**
     * Builds the Catch-Up / Timeshift playback URL for an EPG program using either an explicit
     * M3U `catchup-source` template or standard Xtream `/timeshift/{user}/{pass}/{duration}/{start}/{streamId}.{ext}`.
     */
    fun buildCatchupUrl(
        channel: ChannelEntity,
        slot: EpgProgramSlot,
        activePlaylist: SavedPlaylistConfig?,
        preferredFormat: String = "ts"
    ): String? {
        val rawStartMs = slot.rawStartUtcMillis.takeIf { it > 0L } ?: slot.startUtcMillis
        val rawEndMs = slot.rawEndUtcMillis.takeIf { it > rawStartMs } ?: (rawStartMs + 3600_000L)
        val startSec = (rawStartMs / 1000L).coerceAtLeast(1L)
        val endSec = (rawEndMs / 1000L).coerceAtLeast(startSec + 60L)
        val durationMin = slot.durationMinutes.takeIf { it > 0 }
            ?: ((endSec - startSec) / 60L).toInt().coerceAtLeast(1)
        val offsetSec = ((System.currentTimeMillis() / 1000L) - startSec).coerceAtLeast(0L)

        val customTemplate = channel.catchupSource.trim()
        if (customTemplate.isNotBlank()) {
            val expanded = customTemplate
                .replace("\${start}", startSec.toString())
                .replace("{start}", startSec.toString())
                .replace("\${timestamp}", startSec.toString())
                .replace("{timestamp}", startSec.toString())
                .replace("\${utc}", startSec.toString())
                .replace("{utc}", startSec.toString())
                .replace("\${end}", endSec.toString())
                .replace("{end}", endSec.toString())
                .replace("\${utcend}", endSec.toString())
                .replace("{utcend}", endSec.toString())
                .replace("\${duration}", durationMin.toString())
                .replace("{duration}", durationMin.toString())
                .replace("\${offset}", offsetSec.toString())
                .replace("{offset}", offsetSec.toString())
            if (expanded.startsWith("http://", ignoreCase = true) ||
                expanded.startsWith("https://", ignoreCase = true)
            ) {
                return expanded
            }
            if (expanded.startsWith("?") || expanded.startsWith("&")) {
                val base = channel.streamUrl.substringBefore("?")
                return "$base$expanded"
            }
        }

        val creds = activePlaylist?.let { resolveXtreamCreds(it, channel.streamUrl) }
            ?: resolveXtreamCreds(SavedPlaylistConfig(id = "tmp", name = "Live", type = "m3u"), channel.streamUrl)
            ?: return null

        val streamIdFromUrl = channel.streamUrl
            .substringAfterLast("/")
            .substringBefore(".")
            .substringBefore("?")
            .takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: channel.epgChannelId.trim().takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: return null

        val ext = if (preferredFormat.equals("m3u8", ignoreCase = true)) "m3u8" else "ts"
        val startFormatted = formatUtcCatchupStart(rawStartMs)

        val userEnc = Uri.encode(creds.second)
        val passEnc = Uri.encode(creds.third)
        return "${creds.first}/timeshift/$userEnc/$passEnc/$durationMin/$startFormatted/$streamIdFromUrl.$ext"
    }

    private fun fetchXtreamCatchupTable(
        channel: ChannelEntity,
        playlist: SavedPlaylistConfig,
        nowUtcMillis: Long,
        daysBack: Int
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
        val tableUrl = "$base/player_api.php?username=$user&password=$pass&action=get_simple_data_table&stream_id=$streamIdFromUrl"
        return fetchAndParseXtreamEpgEndpoint(
            url = tableUrl,
            channel = channel,
            nowUtcMillis = nowUtcMillis,
            includePast = true,
            daysBack = daysBack
        )
    }

    private fun fetchXtreamUpcomingEpg(
        channel: ChannelEntity,
        playlist: SavedPlaylistConfig,
        nowUtcMillis: Long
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

        // Primary: Xtream get_short_epg with limit=12 (current + up to 10 upcoming)
        val shortUrl = "$base/player_api.php?username=$user&password=$pass&action=get_short_epg&stream_id=$streamIdFromUrl&limit=12"
        val shortList = fetchAndParseXtreamEpgEndpoint(shortUrl, channel, nowUtcMillis, includePast = false)

        // Fallback: Many Xtream servers cap get_short_epg to 2–4 items regardless of limit;
        // if we got fewer than 7 total items (current + 6 upcoming), query get_simple_data_table.
        if (shortList.size >= 7) {
            return shortList.take(11)
        }

        val tableUrl = "$base/player_api.php?username=$user&password=$pass&action=get_simple_data_table&stream_id=$streamIdFromUrl"
        val tableList = fetchAndParseXtreamEpgEndpoint(tableUrl, channel, nowUtcMillis, includePast = false)
        return if (tableList.size > shortList.size) {
            tableList.take(11)
        } else {
            shortList.take(11)
        }
    }

    private fun fetchAndParseXtreamEpgEndpoint(
        url: String,
        channel: ChannelEntity,
        nowUtcMillis: Long,
        includePast: Boolean = false,
        daysBack: Int = 7
    ): List<EpgProgramEntity> {
        val minStopTs = if (includePast) {
            nowUtcMillis - (daysBack.coerceIn(1, 7) + 1L) * 24L * 3600L * 1000L
        } else {
            nowUtcMillis
        }
        return runCatching {
            okHttpClient.newCall(Request.Builder().url(url).header("User-Agent", "VLC/3.0.20").build()).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                val parsed = JsonParser.parseString(body)
                if (!parsed.isJsonObject) return emptyList()
                val listings = parsed.asJsonObject.getAsJsonArray("epg_listings") ?: return emptyList()
                val result = ArrayList<EpgProgramEntity>()
                listings.forEach { el ->
                    if (el.isJsonObject) {
                        val obj = el.asJsonObject
                        val titleRaw = obj.get("title")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                        val descRaw = obj.get("description")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                        val startTs = parseXtreamTimestampMillis(obj.get("start_timestamp"))
                            ?: parseXtreamDateTimeUtc(obj.get("start")?.takeIf { !it.isJsonNull }?.asString)
                        val stopTs = parseXtreamTimestampMillis(obj.get("stop_timestamp"))
                            ?: parseXtreamDateTimeUtc(obj.get("end")?.takeIf { !it.isJsonNull }?.asString)
                        val decodedTitle = decodeBase64IfNeeded(titleRaw)
                        val inRange = if (includePast) {
                            stopTs >= minStopTs && startTs <= nowUtcMillis + 12L * 3600L * 1000L
                        } else {
                            stopTs > nowUtcMillis
                        }
                        if (decodedTitle.isNotBlank() && startTs > 0L && stopTs > startTs && inRange) {
                            result.add(
                                EpgProgramEntity(
                                    id = "${channel.id}_$startTs",
                                    channelId = channel.epgChannelId.ifBlank { channel.id },
                                    title = decodedTitle,
                                    description = decodeBase64IfNeeded(descRaw),
                                    startUtcMillis = startTs,
                                    endUtcMillis = stopTs
                                )
                            )
                        }
                    }
                }
                result
                    .sortedBy { it.startUtcMillis }
                    .distinctBy { "${it.startUtcMillis}_${it.title}" }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseXtreamTimestampMillis(el: com.google.gson.JsonElement?): Long? {
        if (el == null || el.isJsonNull) return null
        val raw = runCatching { el.asString.trim().toLong() }.getOrNull() ?: return null
        if (raw <= 0L) return null
        return if (raw > 10_000_000_000L) raw else raw * 1000L
    }

    private fun decodeBase64IfNeeded(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        // Plain text with spaces or punctuation (except base64 chars) is not Base64
        val compact = trimmed.replace("\n", "").replace("\r", "")
        if (compact.length < 4 || compact.length % 4 != 0 || !BASE64_CANDIDATE_REGEX.matches(compact)) {
            return trimmed
        }
        return runCatching {
            val bytes = Base64.decode(compact, Base64.DEFAULT)
            val decoded = String(bytes, Charsets.UTF_8).trim()
            val hasInvalidControl = decoded.any { (it.code < 32 && it != '\n' && it != '\r' && it != '\t') || it == '\uFFFD' }
            if (decoded.isNotBlank() && !hasInvalidControl) {
                decoded
            } else {
                trimmed
            }
        }.getOrDefault(trimmed)
    }

    companion object {
        private val BASE64_CANDIDATE_REGEX = Regex("^[A-Za-z0-9+/]+={0,2}$")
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
        // Fallback 2: parse /live/{user}/{pass}/{streamId}.ts or /{user}/{pass}/{streamId}.ts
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
            if (segments.size == 3 &&
                segments[2].substringBefore(".").all(Char::isDigit) &&
                uri.scheme != null && uri.host != null
            ) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                return Triple(
                    "${uri.scheme}://${uri.host}$portPart",
                    segments[0],
                    segments[1]
                )
            }
        }
        return null
    }
}
