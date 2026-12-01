package com.diamondplus.player.data.local

import android.content.Context
import android.os.Environment
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED,
    PAUSED
}

data class OfflineDownloadItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // "movie" or "series"
    val posterUrl: String,
    val streamUrl: String,
    val localFilePath: String,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Singleton
class OfflineDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val downloadsDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "diamond_downloads")
            if (!base.exists()) base.mkdirs()
            return base
        }

    private val indexFile: File
        get() = File(downloadsDir, "diamond_downloads_index.json")

    private val _downloads = MutableStateFlow<List<OfflineDownloadItem>>(emptyList())
    val downloads: StateFlow<List<OfflineDownloadItem>> = _downloads.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        runCatching {
            if (!indexFile.exists()) return
            val raw = indexFile.readText(Charsets.UTF_8)
            val type = object : TypeToken<List<OfflineDownloadItem>>() {}.type
            val loaded: List<OfflineDownloadItem> = gson.fromJson(raw, type) ?: emptyList()
            val normalized = loaded.map { item ->
                if (item.status == DownloadStatus.DOWNLOADING) {
                    item.copy(
                        status = DownloadStatus.PAUSED,
                        speedBytesPerSec = 0L,
                        errorMessage = "Téléchargement en pause"
                    )
                } else if (item.status == DownloadStatus.COMPLETED && !File(item.localFilePath).exists()) {
                    item.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = "Fichier local supprimé"
                    )
                } else {
                    item.copy(speedBytesPerSec = 0L)
                }
            }
            _downloads.value = normalized
        }
    }

    private fun persistToDisk(items: List<OfflineDownloadItem>) {
        runCatching {
            indexFile.writeText(gson.toJson(items), Charsets.UTF_8)
        }
    }

    fun startDownload(
        id: String,
        title: String,
        subtitle: String,
        mediaType: String,
        posterUrl: String,
        streamUrl: String
    ): Boolean {
        val cleanUrl = streamUrl.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("xtream_series://")) return false

        val existing = _downloads.value.find { it.id == id }
        if (existing != null && existing.status == DownloadStatus.DOWNLOADING) {
            return false
        }
        if (existing != null && existing.status == DownloadStatus.COMPLETED && File(existing.localFilePath).exists()) {
            return false
        }

        val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(42)
        val ext = when {
            cleanUrl.contains(".mkv", ignoreCase = true) -> "mkv"
            cleanUrl.contains(".avi", ignoreCase = true) -> "avi"
            cleanUrl.contains(".ts", ignoreCase = true) -> "ts"
            else -> "mp4"
        }
        val targetFile = File(downloadsDir, "${safeName}_${id.hashCode().toUInt()}.$ext")

        val item = OfflineDownloadItem(
            id = id,
            title = title,
            subtitle = subtitle,
            mediaType = mediaType,
            posterUrl = posterUrl,
            streamUrl = cleanUrl,
            localFilePath = targetFile.absolutePath,
            status = DownloadStatus.DOWNLOADING,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            errorMessage = ""
        )

        upsertItem(item)
        launchDownloadJob(item, targetFile, appendIfPartial = false)
        return true
    }

    fun retryDownload(id: String) {
        val item = _downloads.value.find { it.id == id } ?: return
        val targetFile = File(item.localFilePath)
        val existingBytes = if (targetFile.exists()) targetFile.length() else 0L
        val resumeItem = item.copy(
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = existingBytes,
            speedBytesPerSec = 0L,
            errorMessage = ""
        )
        upsertItem(resumeItem)
        launchDownloadJob(resumeItem, targetFile, appendIfPartial = existingBytes > 0L)
    }

    fun cancelDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        val item = _downloads.value.find { it.id == id } ?: return
        val partialBytes = File(item.localFilePath).takeIf { it.exists() }?.length() ?: item.downloadedBytes
        upsertItem(
            item.copy(
                status = DownloadStatus.PAUSED,
                downloadedBytes = partialBytes,
                speedBytesPerSec = 0L,
                errorMessage = "En pause"
            )
        )
    }

    fun deleteDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        val existing = _downloads.value.find { it.id == id }
        if (existing != null) {
            runCatching { File(existing.localFilePath).delete() }
        }
        _downloads.update { list ->
            val updated = list.filterNot { it.id == id }
            persistToDisk(updated)
            updated
        }
    }

    fun getLocalFileUriIfCompleted(id: String): String? {
        val item = _downloads.value.find { it.id == id } ?: return null
        if (item.status != DownloadStatus.COMPLETED) return null
        val file = File(item.localFilePath)
        return if (file.exists() && file.length() > 0L) file.toURI().toString() else null
    }

    private fun upsertItem(updatedItem: OfflineDownloadItem) {
        _downloads.update { list ->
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

    private fun launchDownloadJob(
        item: OfflineDownloadItem,
        targetFile: File,
        appendIfPartial: Boolean
    ) {
        activeJobs[item.id]?.cancel()
        val job = scope.launch {
            try {
                val partialSize = if (appendIfPartial && targetFile.exists()) targetFile.length() else 0L
                val reqBuilder = Request.Builder()
                    .url(item.streamUrl)
                    .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
                    .header("Accept", "*/*")
                if (partialSize > 0L) {
                    reqBuilder.header("Range", "bytes=$partialSize-")
                }

                okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Flux vide")
                    val supportsResume = response.code == 206 && partialSize > 0L
                    val startOffset = if (supportsResume) partialSize else 0L
                    val remainingLength = body.contentLength()
                    val total = if (remainingLength > 0L) startOffset + remainingLength else item.totalBytes

                    var downloaded = startOffset
                    var bytesInWindow = 0L
                    var windowStartMs = System.currentTimeMillis()
                    var lastReportTime = windowStartMs

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile, supportsResume).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                bytesInWindow += read

                                val now = System.currentTimeMillis()
                                val deltaMs = (now - lastReportTime).coerceAtLeast(1L)
                                if (deltaMs >= 500L) {
                                    val speedElapsedMs = (now - windowStartMs).coerceAtLeast(1L)
                                    val speedBps = (bytesInWindow * 1000L) / speedElapsedMs
                                    lastReportTime = now
                                    windowStartMs = now
                                    bytesInWindow = 0L

                                    val pct = if (total > 0L) {
                                        ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                                    } else {
                                        0
                                    }
                                    _downloads.update { list ->
                                        list.map {
                                            if (it.id == item.id) {
                                                it.copy(
                                                    status = DownloadStatus.DOWNLOADING,
                                                    progressPercent = pct,
                                                    downloadedBytes = downloaded,
                                                    totalBytes = total.coerceAtLeast(0L),
                                                    speedBytesPerSec = speedBps
                                                )
                                            } else it
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    upsertItem(
                        item.copy(
                            status = DownloadStatus.COMPLETED,
                            progressPercent = 100,
                            downloadedBytes = downloaded,
                            totalBytes = if (total > 0L) total else downloaded,
                            speedBytesPerSec = 0L,
                            errorMessage = ""
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                runCatching { if (targetFile.exists() && targetFile.length() == 0L) targetFile.delete() }
                upsertItem(
                    item.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = err.message ?: "Erreur réseau"
                    )
                )
            } finally {
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
    }
}
