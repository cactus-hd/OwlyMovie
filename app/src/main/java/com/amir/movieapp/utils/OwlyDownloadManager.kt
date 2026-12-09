package com.amir.movieapp.utils

import android.content.Context
import android.net.Uri
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.amir.movieapp.downloads.OwlyDownloadService
import com.amir.movieapp.models.DownloadItem
import com.amir.movieapp.models.DownloadStatus
import com.amir.movieapp.models.Source
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Media3-backed offline downloads. The same SimpleCache is used by the download service
 * and by PlayerScreen, so completed progressive, HLS and DASH downloads can be played offline.
 */
@UnstableApi
object OwlyDownloadManager {
    private const val PAUSE_REASON_USER = 1
    private const val CACHE_DIRECTORY = "owly_offline_media"

    @Volatile private var databaseProvider: StandaloneDatabaseProvider? = null
    @Volatile private var mediaCache: SimpleCache? = null
    @Volatile private var mediaDownloadManager: DownloadManager? = null

    private val downloadExecutor by lazy { Executors.newFixedThreadPool(3) }

    @Synchronized
    private fun getDatabaseProvider(context: Context): StandaloneDatabaseProvider {
        return databaseProvider ?: StandaloneDatabaseProvider(context.applicationContext).also {
            databaseProvider = it
        }
    }

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        mediaCache?.let { return it }
        val appContext = context.applicationContext
        val directory = File(appContext.noBackupFilesDir, CACHE_DIRECTORY)
        check(directory.isDirectory || directory.mkdirs()) {
            "Owly could not create its private downloads folder. Check the available device storage."
        }
        return SimpleCache(
            directory,
            NoOpCacheEvictor(),
            getDatabaseProvider(appContext)
        ).also { mediaCache = it }
    }

    /**
     * Read-through for online playback and cache-only for network media during offline playback.
     * DefaultDataSource also routes app-owned file:// subtitle files to FileDataSource. In
     * offline mode only the HTTP fallback is replaced with PlaceholderDataSource, so importing
     * a local subtitle never accidentally re-enables network access for an offline video.
     */
    fun playbackDataSourceFactory(context: Context, forceOffline: Boolean): DataSource.Factory {
        val appContext = context.applicationContext
        val httpFallback: DataSource.Factory = if (forceOffline) {
            PlaceholderDataSource.FACTORY
        } else {
            DefaultHttpDataSource.Factory()
                .setUserAgent("OwlyMovie/1.0")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(20_000)
                .setReadTimeoutMs(30_000)
        }
        val upstream = DefaultDataSource.Factory(appContext, httpFallback)
        return CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(upstream)
    }

    @Synchronized
    fun getDownloadManager(context: Context): DownloadManager {
        mediaDownloadManager?.let { return it }
        val appContext = context.applicationContext
        val upstreamFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("OwlyMovie/1.0")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(60_000)

        val downloadCacheFactory = CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setUpstreamDataSourceFactory(upstreamFactory)

        return DownloadManager(
            appContext,
            DefaultDownloadIndex(getDatabaseProvider(appContext)),
            DefaultDownloaderFactory(downloadCacheFactory, downloadExecutor)
        ).apply {
            maxParallelDownloads = 2
            minRetryCount = 4
        }.also { mediaDownloadManager = it }
    }

    fun startDownload(
        context: Context,
        title: String,
        source: Source,
        posterUrl: String = ""
    ) {
        val url = source.url.orEmpty().trim()
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "The selected source does not contain a valid HTTP media URL."
        }

        val id = stableId("${title.trim()}|${source.quality.orEmpty().trim()}|$url")
        enqueue(context, buildRequest(id, title, source, posterUrl))
    }

    fun pause(context: Context, id: String) {
        DownloadService.sendSetStopReason(
            context.applicationContext,
            OwlyDownloadService::class.java,
            id,
            PAUSE_REASON_USER,
            false
        )
    }

    fun resume(context: Context, id: String) {
        DownloadService.sendSetStopReason(
            context.applicationContext,
            OwlyDownloadService::class.java,
            id,
            Download.STOP_REASON_NONE,
            true
        )
    }

    fun retry(context: Context, item: DownloadItem) {
        val source = Source(
            id = item.id.hashCode(),
            quality = item.quality,
            type = item.type,
            url = item.url
        )
        enqueue(context, buildRequest(item.id, item.title, source, item.posterUrl))
    }

    private fun buildRequest(
        id: String,
        title: String,
        source: Source,
        posterUrl: String
    ): DownloadRequest {
        val url = source.url.orEmpty().trim()
        val metadata = JSONObject()
            .put("title", title)
            .put("quality", source.quality.orEmpty().ifBlank { "Auto" })
            .put("type", source.type.orEmpty())
            .put("poster", posterUrl)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)

        return DownloadRequest.Builder(id, Uri.parse(url))
            .setMimeType(inferMimeType(url, source.type.orEmpty()))
            .setData(metadata)
            .build()
    }

    private fun enqueue(context: Context, request: DownloadRequest) {

        DownloadService.sendAddDownload(
            context.applicationContext,
            OwlyDownloadService::class.java,
            request,
            true
        )
    }

    fun remove(context: Context, id: String) {
        DownloadService.sendRemoveDownload(
            context.applicationContext,
            OwlyDownloadService::class.java,
            id,
            true
        )
    }


    fun getDownloads(context: Context): List<DownloadItem> {
        val index = getDownloadManager(context).downloadIndex
        val cursor = index.getDownloads()
        val results = ArrayList<DownloadItem>()
        try {
            while (cursor.moveToNext()) {
                val download = cursor.download
                val metadata = runCatching {
                    JSONObject(String(download.request.data, StandardCharsets.UTF_8))
                }.getOrDefault(JSONObject())

                val status = when (download.state) {
                    Download.STATE_QUEUED -> DownloadStatus.QUEUED
                    Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
                    Download.STATE_STOPPED -> DownloadStatus.PAUSED
                    Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
                    Download.STATE_FAILED -> DownloadStatus.FAILED
                    Download.STATE_REMOVING -> DownloadStatus.REMOVING
                    Download.STATE_RESTARTING -> DownloadStatus.RESTARTING
                    else -> DownloadStatus.QUEUED
                }

                val percent = download.percentDownloaded
                    .takeIf { it.isFinite() && it >= 0f }
                    ?.coerceIn(0f, 100f) ?: -1f

                results += DownloadItem(
                    id = download.request.id,
                    title = metadata.optString("title", "Untitled"),
                    quality = metadata.optString("quality", "Auto"),
                    url = download.request.uri.toString(),
                    type = metadata.optString("type", ""),
                    posterUrl = metadata.optString("poster", ""),
                    bytesDownloaded = download.bytesDownloaded.coerceAtLeast(0L),
                    contentLength = download.contentLength.coerceAtLeast(0L),
                    percentDownloaded = percent,
                    status = status,
                    failureReason = download.failureReason,
                    updatedAtMs = download.updateTimeMs
                )
            }
        } finally {
            cursor.close()
        }
        return results.sortedByDescending { it.updatedAtMs }
    }

    fun inferMimeType(url: String, type: String): String? {
        val normalizedType = type.lowercase()
        val path = runCatching { Uri.parse(url).lastPathSegment.orEmpty().lowercase() }.getOrDefault("")
        return when {
            normalizedType.contains("hls") || normalizedType.contains("m3u8") || normalizedType.contains("mpegurl") || path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            normalizedType.contains("dash") || normalizedType.contains("mpd") || normalizedType.contains("dash+xml") || path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            normalizedType.contains("mp4") || path.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
            else -> null // Let Media3 infer the format from the response when the API doesn't specify it.
        }
    }

    private fun stableId(identity: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(StandardCharsets.UTF_8))
        return digest.take(16).joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }
}
