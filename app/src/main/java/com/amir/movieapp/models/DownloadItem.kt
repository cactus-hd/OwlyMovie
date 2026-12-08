package com.amir.movieapp.models

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    REMOVING,
    RESTARTING
}

data class DownloadItem(
    val id: String,
    val title: String,
    val quality: String,
    val url: String,
    val type: String,
    val posterUrl: String,
    val bytesDownloaded: Long,
    val contentLength: Long,
    val percentDownloaded: Float,
    val status: DownloadStatus,
    val failureReason: Int,
    val updatedAtMs: Long
)
