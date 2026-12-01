package com.diamondplus.player.data.download

import android.content.Context
import androidx.room.Room
import androidx.work.*
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.DiamondRoomDatabase
import com.diamondplus.player.data.local.DownloadItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaDao: DiamondMediaDao
) {
    private val workManager: WorkManager = WorkManager.getInstance(context)

    fun observeDownloads(): Flow<List<DownloadItemEntity>> = mediaDao.observeDownloads()

    suspend fun enqueueDownload(
        id: String,
        title: String,
        subtitle: String,
        mediaType: String,
        posterUrl: String,
        streamUrl: String
    ) = withContext(Dispatchers.IO) {
        val downloadsDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "diamond_offline")
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        val safeExt = streamUrl.substringBefore("?").substringAfterLast(".", "mp4")
            .lowercase()
            .takeIf { it in setOf("mp4", "mkv", "avi", "ts", "mov", "m4v") } ?: "mp4"
        val safeName = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val targetFile = File(downloadsDir, "$safeName.$safeExt")

        val existing = mediaDao.getDownloadById(id)
        if (existing != null && existing.status == "COMPLETED" && File(existing.localFilePath).exists()) {
            return@withContext
        }

        val item = DownloadItemEntity(
            id = id,
            title = title,
            subtitle = subtitle,
            mediaType = mediaType,
            posterUrl = posterUrl,
            streamUrl = streamUrl,
            localFilePath = targetFile.absolutePath,
            status = "QUEUED",
            progressPercent = existing?.progressPercent ?: 0,
            downloadedBytes = if (targetFile.exists()) targetFile.length() else 0L,
            totalBytes = existing?.totalBytes ?: 0L,
            speedBytesPerSec = 0L,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        mediaDao.upsertDownload(item)
        scheduleWorker(id)
    }

    suspend fun pauseDownload(id: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(workTag(id))
        mediaDao.updateDownloadStatus(id, "PAUSED")
    }

    suspend fun resumeDownload(id: String) = withContext(Dispatchers.IO) {
        mediaDao.updateDownloadStatus(id, "QUEUED")
        scheduleWorker(id)
    }

    suspend fun cancelAndDeleteDownload(id: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(workTag(id))
        val item = mediaDao.getDownloadById(id)
        if (item != null) {
            runCatching { File(item.localFilePath).delete() }
        }
        mediaDao.deleteDownload(id)
    }

    private fun scheduleWorker(downloadId: String) {
        val data = workDataOf(VodDownloadWorker.KEY_DOWNLOAD_ID to downloadId)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<VodDownloadWorker>()
            .setInputData(data)
            .setConstraints(constraints)
            .addTag(workTag(downloadId))
            .build()

        workManager.enqueueUniqueWork(
            workTag(downloadId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun workTag(id: String): String = "diamond_dl_$id"
}

class VodDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()

        val db = Room.databaseBuilder(
            applicationContext,
            DiamondRoomDatabase::class.java,
            "diamond_plus_catalog_v2.db"
        ).fallbackToDestructiveMigration().build()

        val dao = db.mediaDao()
        val item = dao.getDownloadById(downloadId) ?: return@withContext Result.failure()
        val outFile = File(item.localFilePath)
        outFile.parentFile?.mkdirs()

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        try {
            val existingBytes = if (outFile.exists()) outFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(item.streamUrl)
                .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    dao.updateDownloadStatus(downloadId, "FAILED")
                    return@withContext Result.failure()
                }

                val isResumed = response.code == 206 && existingBytes > 0L
                val contentLength = response.body?.contentLength() ?: -1L
                val totalBytes = when {
                    contentLength > 0L && isResumed -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> item.totalBytes
                }

                var downloaded = if (isResumed) existingBytes else 0L
                val inputStream = response.body?.byteStream() ?: run {
                    dao.updateDownloadStatus(downloadId, "FAILED")
                    return@withContext Result.failure()
                }

                FileOutputStream(outFile, isResumed).use { fos ->
                    val buffer = ByteArray(64 * 1024)
                    var lastTickMs = System.currentTimeMillis()
                    var bytesSinceTick = 0L

                    dao.updateDownloadProgress(
                        id = downloadId,
                        status = "DOWNLOADING",
                        progressPercent = if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 99) else 0,
                        downloadedBytes = downloaded,
                        totalBytes = totalBytes,
                        speedBytesPerSec = 0L
                    )

                    while (!isStopped) {
                        val read = inputStream.read(buffer)
                        if (read == -1) break
                        fos.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceTick += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastTickMs
                        if (elapsed >= 600L) {
                            val speed = (bytesSinceTick * 1000L) / elapsed.coerceAtLeast(1L)
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            } else {
                                0
                            }
                            dao.updateDownloadProgress(
                                id = downloadId,
                                status = "DOWNLOADING",
                                progressPercent = pct,
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes,
                                speedBytesPerSec = speed
                            )
                            lastTickMs = now
                            bytesSinceTick = 0L
                        }
                    }
                    fos.flush()
                }

                if (isStopped) {
                    dao.updateDownloadStatus(downloadId, "PAUSED")
                    return@withContext Result.success()
                }

                dao.updateDownloadProgress(
                    id = downloadId,
                    status = "COMPLETED",
                    progressPercent = 100,
                    downloadedBytes = downloaded,
                    totalBytes = downloaded.coerceAtLeast(totalBytes),
                    speedBytesPerSec = 0L
                )
            }
            Result.success()
        } catch (_: Exception) {
            if (isStopped) {
                dao.updateDownloadStatus(downloadId, "PAUSED")
                Result.success()
            } else {
                dao.updateDownloadStatus(downloadId, "FAILED")
                Result.failure()
            }
        }
    }
}
