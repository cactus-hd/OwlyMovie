package com.amir.movieapp.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.amir.movieapp.R

@UnstableApi
class OwlyDownloadService : DownloadService(NOTIFICATION_ID, 1_000L) {

    override fun onCreate() {
        createNotificationChannel()
        super.onCreate()
    }

    override fun getDownloadManager(): DownloadManager = OwlyDownloadManager.getDownloadManager(this)

    // The service stays foreground while a download is active. On Android 12+ the platform
    // does not invoke the scheduler for foreground download services.
    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(
        downloads: List<Download>,
        notMetRequirements: Int
    ): Notification {
        val activeDownloads = downloads.filter {
            it.state == Download.STATE_QUEUED ||
                it.state == Download.STATE_DOWNLOADING ||
                it.state == Download.STATE_REMOVING
        }
        val downloadedBytes = activeDownloads.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
        val totalBytes = activeDownloads.sumOf { it.contentLength.coerceAtLeast(0L) }
        val progress = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else 0
        val indeterminate = totalBytes <= 0L
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val text = when {
            activeDownloads.isEmpty() -> "Updating download queue"
            activeDownloads.size == 1 -> "Downloading your movie"
            else -> "Downloading ${activeDownloads.size} titles"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Owly Movie")
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(activeDownloads.isNotEmpty())
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, progress, indeterminate)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Owly downloads",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progress notifications for movies and series downloaded in Owly."
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 7214
        private const val CHANNEL_ID = "owly_media_downloads"
    }
}
