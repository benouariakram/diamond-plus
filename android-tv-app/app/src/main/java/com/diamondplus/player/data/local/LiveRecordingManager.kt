package com.diamondplus.player.data.local

import android.content.Context
import android.os.Environment
import android.os.PowerManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

enum class RecordingStatus {
    RECORDING,
    COMPLETED,
    FAILED
}

data class LiveRecordingItem(
    val id: String,
    val channelId: String,
    val channelName: String,
    val programTitle: String,
    val logoUrl: String,
    val streamUrl: String,
    val localFilePath: String,
    val status: RecordingStatus = RecordingStatus.RECORDING,
    val startedAtMs: Long = System.currentTimeMillis(),
    val endedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    val recordedBytes: Long = 0L,
    val maxDurationMinutes: Int = 0,
    val errorMessage: String = ""
)

@Singleton
class LiveRecordingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val stopRequestedIds = ConcurrentHashMap.newKeySet<String>()
    private val keyCache = ConcurrentHashMap<String, ByteArray>()

    private var wakeLock: PowerManager.WakeLock? = null

    private val recordingsDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "diamond_recordings")
            val dir = File(base, "LiveRecordings")
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    private val indexFile: File
        get() = File(recordingsDir, "diamond_recordings_index.json")

    private val _recordings = MutableStateFlow<List<LiveRecordingItem>>(emptyList())
    val recordings: StateFlow<List<LiveRecordingItem>> = _recordings.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        runCatching {
            if (!indexFile.exists()) return
            val raw = indexFile.readText(Charsets.UTF_8)
            val type = object : TypeToken<List<LiveRecordingItem>>() {}.type
            val loaded: List<LiveRecordingItem> = gson.fromJson(raw, type) ?: emptyList()
            val normalized = loaded.map { item ->
                val file = File(item.localFilePath)
                if (item.status == RecordingStatus.RECORDING) {
                    if (file.exists() && file.length() > 0L) {
                        val ended = if (item.endedAtMs > item.startedAtMs) item.endedAtMs else System.currentTimeMillis()
                        item.copy(
                            status = RecordingStatus.COMPLETED,
                            endedAtMs = ended,
                            durationMs = (ended - item.startedAtMs).coerceAtLeast(item.durationMs),
                            recordedBytes = file.length(),
                            errorMessage = ""
                        )
                    } else {
                        item.copy(
                            status = RecordingStatus.FAILED,
                            endedAtMs = System.currentTimeMillis(),
                            errorMessage = "Enregistrement interrompu"
                        )
                    }
                } else if (item.status == RecordingStatus.COMPLETED && (!file.exists() || file.length() == 0L)) {
                    item.copy(
                        status = RecordingStatus.FAILED,
                        errorMessage = "Fichier local supprimé"
                    )
                } else {
                    item
                }
            }
            _recordings.value = normalized
            persistToDisk(normalized)
        }
    }

    private fun persistToDisk(items: List<LiveRecordingItem>) {
        runCatching {
            indexFile.writeText(gson.toJson(items), Charsets.UTF_8)
        }
    }

    @Synchronized
    private fun updateWakeLock() {
        runCatching {
            if (activeJobs.isNotEmpty()) {
                if (wakeLock == null) {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    wakeLock = pm?.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "DiamondPlus::LiveRecordingWakeLock"
                    )?.apply { setReferenceCounted(false) }
                }
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(6L * 60L * 60L * 1000L)
                }
            } else {
                if (wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        }
    }

    fun isChannelRecording(channelId: String): Boolean =
        _recordings.value.any { it.channelId == channelId && it.status == RecordingStatus.RECORDING }

    fun activeRecordingForChannel(channelId: String): LiveRecordingItem? =
        _recordings.value.firstOrNull { it.channelId == channelId && it.status == RecordingStatus.RECORDING }

    fun startRecording(
        channelId: String,
        channelName: String,
        programTitle: String,
        logoUrl: String,
        streamUrl: String,
        maxDurationMinutes: Int = 0
    ): LiveRecordingItem? {
        val cleanUrl = streamUrl.trim()
        if (cleanUrl.isBlank()) return null

        // Prevent duplicate concurrent recording for the same channel
        val existing = activeRecordingForChannel(channelId)
        if (existing != null) return existing

        val now = System.currentTimeMillis()
        val id = "rec_${channelId.hashCode().toUInt()}_$now"
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val safeChannel = channelName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32).ifBlank { "Channel" }
        val targetFile = File(recordingsDir, "${safeChannel}_$stamp.ts")

        val item = LiveRecordingItem(
            id = id,
            channelId = channelId,
            channelName = channelName.ifBlank { "Live TV" },
            programTitle = programTitle.ifBlank { "Enregistrement en direct" },
            logoUrl = logoUrl,
            streamUrl = cleanUrl,
            localFilePath = targetFile.absolutePath,
            status = RecordingStatus.RECORDING,
            startedAtMs = now,
            endedAtMs = 0L,
            durationMs = 0L,
            recordedBytes = 0L,
            maxDurationMinutes = maxDurationMinutes.coerceAtLeast(0),
            errorMessage = ""
        )

        upsertItem(item)
        launchRecordingJob(item, targetFile)
        return item
    }

    fun stopRecording(id: String) {
        stopRequestedIds.add(id)
        activeJobs.remove(id)?.cancel()
        updateWakeLock()
    }

    fun stopRecordingForChannel(channelId: String) {
        _recordings.value
            .filter { it.channelId == channelId && it.status == RecordingStatus.RECORDING }
            .forEach { stopRecording(it.id) }
    }

    fun toggleRecording(
        channelId: String,
        channelName: String,
        programTitle: String,
        logoUrl: String,
        streamUrl: String,
        maxDurationMinutes: Int = 0
    ): Boolean {
        val active = activeRecordingForChannel(channelId)
        return if (active != null) {
            stopRecording(active.id)
            false
        } else {
            startRecording(
                channelId = channelId,
                channelName = channelName,
                programTitle = programTitle,
                logoUrl = logoUrl,
                streamUrl = streamUrl,
                maxDurationMinutes = maxDurationMinutes
            ) != null
        }
    }

    fun deleteRecording(id: String) {
        stopRequestedIds.add(id)
        activeJobs.remove(id)?.cancel()
        updateWakeLock()
        val existing = _recordings.value.find { it.id == id }
        if (existing != null) {
            runCatching { File(existing.localFilePath).delete() }
        }
        _recordings.update { list ->
            val updated = list.filterNot { it.id == id }
            persistToDisk(updated)
            updated
        }
    }

    private fun upsertItem(updatedItem: LiveRecordingItem) {
        _recordings.update { list ->
            val exists = list.any { it.id == updatedItem.id }
            val next = if (exists) {
                list.map { if (it.id == updatedItem.id) updatedItem else it }
            } else {
                listOf(updatedItem) + list
            }
            persistToDisk(next)
            next
        }
    }

    private fun updateLiveProgress(id: String, recordedBytes: Long, durationMs: Long) {
        _recordings.update { list ->
            list.map { item ->
                if (item.id == id && item.status == RecordingStatus.RECORDING) {
                    item.copy(
                        recordedBytes = recordedBytes,
                        durationMs = durationMs
                    )
                } else {
                    item
                }
            }
        }
    }

    private fun launchRecordingJob(item: LiveRecordingItem, targetFile: File) {
        activeJobs[item.id]?.cancel()
        val maxDurationMs = if (item.maxDurationMinutes > 0) item.maxDurationMinutes * 60_000L else 0L

        val job = scope.launch {
            var recordedBytes = 0L
            var failureReason: String? = null
            var wasStoppedManually = false

            try {
                if (item.streamUrl.contains(".m3u8", ignoreCase = true)) {
                    recordedBytes = recordHlsPlaylistLoop(
                        item = item,
                        initialPlaylistUrl = item.streamUrl,
                        targetFile = targetFile,
                        maxDurationMs = maxDurationMs
                    )
                } else {
                    val req = Request.Builder()
                        .url(item.streamUrl)
                        .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
                        .header("Accept", "*/*")
                        .build()

                    okHttpClient.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("HTTP ${response.code}")
                        }
                        val contentType = response.header("Content-Type").orEmpty()
                        val resolvedUrl = response.request.url.toString()
                        val body = response.body ?: throw IllegalStateException("Flux live vide")

                        if (contentType.contains("mpegurl", ignoreCase = true) ||
                            resolvedUrl.contains(".m3u8", ignoreCase = true)
                        ) {
                            val playlistText = body.string()
                            recordedBytes = recordHlsPlaylistLoop(
                                item = item,
                                initialPlaylistUrl = resolvedUrl,
                                targetFile = targetFile,
                                maxDurationMs = maxDurationMs,
                                preloadedPlaylistText = playlistText
                            )
                        } else {
                            recordedBytes = recordDirectByteStream(
                                item = item,
                                byteStream = body.byteStream(),
                                targetFile = targetFile,
                                maxDurationMs = maxDurationMs
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                wasStoppedManually = true
                throw ce
            } catch (err: Exception) {
                failureReason = err.message ?: "Erreur réseau pendant l'enregistrement"
            } finally {
                withContext(NonCancellable) {
                    activeJobs.remove(item.id)
                    val explicitStop = stopRequestedIds.remove(item.id) || wasStoppedManually
                    updateWakeLock()

                    val actualBytes = targetFile.takeIf { it.exists() }?.length() ?: recordedBytes
                    val endedAt = System.currentTimeMillis()
                    val finalDuration = (endedAt - item.startedAtMs).coerceAtLeast(0L)

                    if (actualBytes > 0L && (explicitStop || failureReason == null || actualBytes >= 32 * 1024L)) {
                        upsertItem(
                            item.copy(
                                status = RecordingStatus.COMPLETED,
                                endedAtMs = endedAt,
                                durationMs = finalDuration,
                                recordedBytes = actualBytes,
                                errorMessage = ""
                            )
                        )
                    } else {
                        runCatching { if (targetFile.exists() && targetFile.length() == 0L) targetFile.delete() }
                        upsertItem(
                            item.copy(
                                status = RecordingStatus.FAILED,
                                endedAtMs = endedAt,
                                durationMs = finalDuration,
                                recordedBytes = actualBytes,
                                errorMessage = failureReason ?: "Aucune donnée reçue de la chaîne"
                            )
                        )
                    }
                }
            }
        }

        activeJobs[item.id] = job
        updateWakeLock()
    }

    private suspend fun recordDirectByteStream(
        item: LiveRecordingItem,
        byteStream: java.io.InputStream,
        targetFile: File,
        maxDurationMs: Long
    ): Long {
        var totalBytes = 0L
        var lastUiTick = System.currentTimeMillis()
        var lastPersistTick = lastUiTick
        val ctx = currentCoroutineContext()

        byteStream.use { input ->
            FileOutputStream(targetFile, false).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (ctx.isActive && !stopRequestedIds.contains(item.id)) {
                    val elapsed = System.currentTimeMillis() - item.startedAtMs
                    if (maxDurationMs > 0L && elapsed >= maxDurationMs) {
                        break
                    }
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    totalBytes += read

                    val now = System.currentTimeMillis()
                    if (now - lastUiTick >= 500L) {
                        lastUiTick = now
                        updateLiveProgress(item.id, totalBytes, now - item.startedAtMs)
                    }
                    if (now - lastPersistTick >= 10_000L) {
                        lastPersistTick = now
                        persistToDisk(_recordings.value)
                    }
                }
                output.flush()
            }
        }
        return totalBytes
    }

    private suspend fun recordHlsPlaylistLoop(
        item: LiveRecordingItem,
        initialPlaylistUrl: String,
        targetFile: File,
        maxDurationMs: Long,
        preloadedPlaylistText: String? = null
    ): Long {
        var activePlaylistUrl = initialPlaylistUrl
        var pendingText = preloadedPlaylistText
        val seenSegments = LinkedHashSet<String>()
        var wroteInitSegment = false
        var totalBytes = 0L
        var consecutiveEmptyPolls = 0
        var lastPersistTick = System.currentTimeMillis()
        val ctx = currentCoroutineContext()

        FileOutputStream(targetFile, false).use { output ->
            while (ctx.isActive && !stopRequestedIds.contains(item.id)) {
                val elapsed = System.currentTimeMillis() - item.startedAtMs
                if (maxDurationMs > 0L && elapsed >= maxDurationMs) {
                    break
                }

                val fetched = if (pendingText != null) {
                    val text = pendingText!!
                    pendingText = null
                    activePlaylistUrl to text
                } else {
                    fetchTextWithResolvedUrl(activePlaylistUrl)
                }

                activePlaylistUrl = fetched.first
                val playlistText = fetched.second

                // Resolve Master Playlist -> highest bandwidth variant
                if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val bestVariant = pickBestHlsVariantUrl(activePlaylistUrl, playlistText)
                    if (bestVariant != null && bestVariant != activePlaylistUrl) {
                        activePlaylistUrl = bestVariant
                        continue
                    }
                }

                val parsed = parseHlsMediaPlaylist(activePlaylistUrl, playlistText)
                var targetWaitMs = (parsed.targetDurationSec * 500L).coerceIn(1200L, 4000L)

                if (parsed.initMapUrl != null && !wroteInitSegment) {
                    val mapBytes = downloadBytes(parsed.initMapUrl)
                    if (mapBytes != null && mapBytes.isNotEmpty()) {
                        output.write(mapBytes)
                        totalBytes += mapBytes.size
                        wroteInitSegment = true
                    }
                }

                var downloadedInPass = 0
                for (seg in parsed.segments) {
                    if (!ctx.isActive || stopRequestedIds.contains(item.id)) break
                    val nowLoop = System.currentTimeMillis()
                    if (maxDurationMs > 0L && (nowLoop - item.startedAtMs) >= maxDurationMs) break

                    if (!seenSegments.add(seg.url)) continue
                    if (seenSegments.size > 240) {
                        val iter = seenSegments.iterator()
                        if (iter.hasNext()) {
                            iter.next()
                            iter.remove()
                        }
                    }

                    val rawSeg = downloadBytes(seg.url) ?: continue
                    val finalBytes = if (seg.keyUrl != null) {
                        decryptAes128Segment(rawSeg, seg.keyUrl, seg.ivBytes, seg.mediaSequence) ?: rawSeg
                    } else {
                        rawSeg
                    }
                    if (finalBytes.isNotEmpty()) {
                        output.write(finalBytes)
                        output.flush()
                        totalBytes += finalBytes.size
                        downloadedInPass += 1
                        val now = System.currentTimeMillis()
                        updateLiveProgress(item.id, totalBytes, now - item.startedAtMs)
                        if (now - lastPersistTick >= 10_000L) {
                            lastPersistTick = now
                            persistToDisk(_recordings.value)
                        }
                    }
                }

                if (parsed.hasEndList) {
                    break
                }

                if (downloadedInPass == 0) {
                    consecutiveEmptyPolls += 1
                    targetWaitMs = 1500L
                    if (consecutiveEmptyPolls > 15 && totalBytes == 0L) {
                        throw IllegalStateException("Flux HLS sans segments disponibles")
                    }
                } else {
                    consecutiveEmptyPolls = 0
                }

                delay(targetWaitMs)
            }
            output.flush()
        }

        return totalBytes
    }

    private fun fetchTextWithResolvedUrl(url: String): Pair<String, String> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            .header("Accept", "*/*")
            .build()
        okHttpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val finalUrl = response.request.url.toString()
            val body = response.body?.string().orEmpty()
            return finalUrl to body
        }
    }

    private fun downloadBytes(url: String): ByteArray? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
                .header("Accept", "*/*")
                .build()
            okHttpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.bytes()
            }
        }.getOrNull()
    }

    private fun pickBestHlsVariantUrl(baseUrl: String, playlistText: String): String? {
        val lines = playlistText.lineSequence().map { it.trim() }.toList()
        var bestBandwidth = -1L
        var bestUrl: String? = null
        var nextBandwidth = 0L
        var expectUrl = false

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val bwMatch = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE).find(line)
                nextBandwidth = bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                expectUrl = true
            } else if (expectUrl && line.isNotBlank() && !line.startsWith("#")) {
                expectUrl = false
                val resolved = resolveUrl(baseUrl, line)
                if (resolved != null && nextBandwidth >= bestBandwidth) {
                    bestBandwidth = nextBandwidth
                    bestUrl = resolved
                }
            }
        }
        return bestUrl
    }

    private data class HlsSegment(
        val url: String,
        val keyUrl: String?,
        val ivBytes: ByteArray?,
        val mediaSequence: Long
    )

    private data class ParsedHlsMediaPlaylist(
        val segments: List<HlsSegment>,
        val targetDurationSec: Int,
        val initMapUrl: String?,
        val hasEndList: Boolean
    )

    private fun parseHlsMediaPlaylist(baseUrl: String, playlistText: String): ParsedHlsMediaPlaylist {
        val lines = playlistText.lineSequence().map { it.trim() }.toList()
        var targetDuration = 4
        var mediaSeq = 0L
        var currentKeyUrl: String? = null
        var currentIvBytes: ByteArray? = null
        var initMapUrl: String? = null
        var hasEndList = false
        var expectSegmentUrl = false
        val segments = ArrayList<HlsSegment>()

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-TARGETDURATION:", ignoreCase = true) -> {
                    targetDuration = line.substringAfter(":").trim().toIntOrNull()?.coerceIn(1, 20) ?: 4
                }
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSeq = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uri = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)
                    if (!uri.isNullOrBlank()) {
                        initMapUrl = resolveUrl(baseUrl, uri)
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val method = Regex("""METHOD=([^,]+)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    if (method.equals("AES-128", ignoreCase = true)) {
                        val uri = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)
                        currentKeyUrl = uri?.let { resolveUrl(baseUrl, it) }
                        val ivHex = Regex("""IV=0x([0-9a-fA-F]+)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)
                        currentIvBytes = ivHex?.let { parseHexIv(it) }
                    } else {
                        currentKeyUrl = null
                        currentIvBytes = null
                    }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    expectSegmentUrl = true
                }
                line.startsWith("#EXT-X-ENDLIST", ignoreCase = true) -> {
                    hasEndList = true
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    if (expectSegmentUrl || !line.contains(".m3u8", ignoreCase = true)) {
                        expectSegmentUrl = false
                        val segUrl = resolveUrl(baseUrl, line)
                        if (segUrl != null) {
                            segments.add(
                                HlsSegment(
                                    url = segUrl,
                                    keyUrl = currentKeyUrl,
                                    ivBytes = currentIvBytes,
                                    mediaSequence = mediaSeq
                                )
                            )
                            mediaSeq += 1L
                        }
                    }
                }
            }
        }

        return ParsedHlsMediaPlaylist(
            segments = segments,
            targetDurationSec = targetDuration,
            initMapUrl = initMapUrl,
            hasEndList = hasEndList
        )
    }

    private fun resolveUrl(baseUrl: String, relative: String): String? {
        if (relative.startsWith("http://", ignoreCase = true) ||
            relative.startsWith("https://", ignoreCase = true)
        ) {
            return relative
        }
        return baseUrl.toHttpUrlOrNull()?.resolve(relative)?.toString()
    }

    private fun parseHexIv(hex: String): ByteArray {
        val padded = hex.padStart(32, '0').takeLast(32)
        return ByteArray(16) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    private fun decryptAes128Segment(
        encrypted: ByteArray,
        keyUrl: String,
        explicitIv: ByteArray?,
        mediaSequence: Long
    ): ByteArray? {
        return runCatching {
            val keyBytes = keyCache[keyUrl] ?: downloadBytes(keyUrl)?.also { keyCache[keyUrl] = it } ?: return null
            val iv = explicitIv ?: ByteArray(16).also { arr ->
                var seq = mediaSequence
                for (i in 15 downTo 8) {
                    arr[i] = (seq and 0xFFL).toByte()
                    seq = seq ushr 8
                }
            }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
            cipher.doFinal(encrypted)
        }.getOrNull()
    }
}

fun formatRecordingDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
