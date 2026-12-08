package com.amir.movieapp.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.work.ForegroundInfo
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.amir.movieapp.R
import com.amir.movieapp.models.DownloadItem
import com.amir.movieapp.models.DownloadStatus
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

@UnstableApi
class PublicDownloadExportWorker(
    context: Context,
    parameters: WorkerParameters
) : Worker(context, parameters) {
    private val notificationManager =
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val notificationId = NOTIFICATION_ID_BASE +
        ((inputData.getString(KEY_ID)?.hashCode() ?: id.hashCode()) and 0x0FFFFFFF)

    override fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val item = DownloadItem(
            id = id,
            title = inputData.getString(KEY_TITLE).orEmpty(),
            quality = inputData.getString(KEY_QUALITY).orEmpty(),
            url = inputData.getString(KEY_URL).orEmpty(),
            type = inputData.getString(KEY_TYPE).orEmpty(),
            posterUrl = inputData.getString(KEY_POSTER).orEmpty(),
            bytesDownloaded = inputData.getLong(KEY_SIZE, 0L).coerceAtLeast(0L),
            contentLength = inputData.getLong(KEY_SIZE, 0L).coerceAtLeast(0L),
            percentDownloaded = 100f,
            status = DownloadStatus.COMPLETED,
            failureReason = 0,
            updatedAtMs = System.currentTimeMillis(),
            publicExportSupported = true
        )
        if (item.title.isBlank() || item.url.isBlank()) return Result.failure()

        return try {
            setForegroundAsync(createForegroundInfo(item.title, 0L, item.contentLength, true))
                .get(15, TimeUnit.SECONDS)
            OwlyDownloadManager.markPublicExportCopying(applicationContext, id)
            OwlyDownloadManager.exportCompletedMp4(
                applicationContext,
                item,
                onProgress = { copied, total ->
                    notificationManager.notify(
                        notificationId,
                        buildNotification(item.title, copied, total, false)
                    )
                },
                isCancelled = { isStopped || Thread.currentThread().isInterrupted }
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            OwlyDownloadManager.markPublicExportQueued(applicationContext, id)
            throw cancelled
        } catch (error: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS - 1) {
                OwlyDownloadManager.markPublicExportQueued(applicationContext, id)
                Result.retry()
            } else {
                OwlyDownloadManager.markPublicExportFailed(
                    applicationContext,
                    id,
                    error.message ?: "Could not save a copy to Downloads."
                )
                Result.failure()
            }
        }
    }

    private fun createForegroundInfo(title: String, copied: Long, total: Long, indeterminate: Boolean): ForegroundInfo {
        createNotificationChannel()
        val notification = buildNotification(title, copied, total, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun buildNotification(title: String, copied: Long, total: Long, forceIndeterminate: Boolean) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Saving to Downloads")
            .setContentText(title)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(
                100,
                if (total > 0L) ((copied * 100L) / total).toInt().coerceIn(0, 100) else 0,
                forceIndeterminate || total <= 0L
            )
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (notificationManager.getNotificationChannel(CHANNEL_ID) == null) {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Saving to Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progress while Owly saves an MP4 copy to the public Downloads folder."
                    setShowBadge(false)
                }
            )
        }
    }

    companion object {
        const val KEY_ID = "download_id"
        const val KEY_TITLE = "title"
        const val KEY_QUALITY = "quality"
        const val KEY_URL = "url"
        const val KEY_TYPE = "type"
        const val KEY_POSTER = "poster"
        const val KEY_SIZE = "size"
        private const val NOTIFICATION_ID_BASE = 7215
        private const val CHANNEL_ID = "owly_public_exports"
        private const val MAX_ATTEMPTS = 3
    }
}
