package com.amir.movieapp.downloads

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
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
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import com.amir.movieapp.models.DownloadItem
import com.amir.movieapp.models.DownloadStatus
import com.amir.movieapp.models.PublicExportState
import com.amir.movieapp.models.Source
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@UnstableApi
object OwlyDownloadManager {
    private const val PAUSE_REASON_USER = 1
    private const val CACHE_DIRECTORY = "owly_offline_media"
    private const val EXPORT_PREFERENCES = "owly_public_exports"
    private const val EXPORT_WORK_PREFIX = "owly-public-export-"
    private const val PUBLIC_EXPORT_RELATIVE_PATH = "Download/Owly Movie/"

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

    fun playbackDataSourceFactory(context: Context, forceOffline: Boolean): androidx.media3.datasource.DataSource.Factory {
        val appContext = context.applicationContext

        // DefaultDataSource routes local file:// and content:// URIs correctly (used by
        // user-imported subtitle files). Its base source handles only network/other schemes.
        // In offline mode the placeholder deliberately fails cache misses instead of silently
        // enabling network access, while local subtitle files continue to work.
        val baseFactory: androidx.media3.datasource.DataSource.Factory = if (forceOffline) {
            PlaceholderDataSource.FACTORY
        } else {
            DefaultHttpDataSource.Factory()
                .setUserAgent("OwlyMovie/1.0")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(20_000)
                .setReadTimeoutMs(30_000)
        }
        val upstreamFactory = DefaultDataSource.Factory(appContext, baseFactory)

        return CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(upstreamFactory)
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
            addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(
                    downloadManager: DownloadManager,
                    download: Download,
                    finalException: Exception?
                ) {
                    if (download.state == Download.STATE_COMPLETED) {
                        val item = toDownloadItem(appContext, download)
                        schedulePublicExport(appContext, item)
                    }
                }
            })
        }.also { mediaDownloadManager = it }
    }

    fun startDownload(
        context: Context,
        title: String,
        source: Source,
        posterUrl: String = ""
    ) {
        val url = source.url.trim()
        require(url.startsWith("https://", true) || url.startsWith("http://", true)) {
            "The selected source does not contain a valid HTTP media URL."
        }
        val id = stableId("${title.trim()}|${source.quality.trim()}|$url")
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

    fun remove(context: Context, id: String) {
        DownloadService.sendRemoveDownload(
            context.applicationContext,
            OwlyDownloadService::class.java,
            id,
            true
        )
    }

    fun getDownloads(context: Context): List<DownloadItem> {
        val cursor = DefaultDownloadIndex(getDatabaseProvider(context.applicationContext)).getDownloads()
        val results = ArrayList<DownloadItem>()
        try {
            while (cursor.moveToNext()) {
                val item = toDownloadItem(context, cursor.download)
                if (item.status == DownloadStatus.COMPLETED) {
                    schedulePublicExport(context, item)
                }
                results += if (
                    item.status == DownloadStatus.COMPLETED &&
                    item.publicExportSupported &&
                    item.publicExportState == PublicExportState.NOT_STARTED
                ) item.copy(publicExportState = PublicExportState.QUEUED) else item
            }
        } finally {
            cursor.close()
        }
        return results.sortedByDescending { it.updatedAtMs }
    }

    fun retryPublicExport(context: Context, item: DownloadItem) {
        if (item.status != DownloadStatus.COMPLETED || !item.publicExportSupported) return
        val preferences = exportPreferences(context)
        preferences.edit()
            .remove(exportUriKey(item.id))
            .remove(exportErrorKey(item.id))
            .putString(exportStateKey(item.id), PublicExportState.QUEUED.name)
            .apply()
        enqueuePublicExport(context, item, ExistingWorkPolicy.REPLACE)
    }

    fun markPublicExportCopying(context: Context, id: String) {
        exportPreferences(context).edit()
            .putString(exportStateKey(id), PublicExportState.COPYING.name)
            .remove(exportErrorKey(id))
            .apply()
    }

    fun markPublicExportQueued(context: Context, id: String) {
        exportPreferences(context).edit()
            .putString(exportStateKey(id), PublicExportState.QUEUED.name)
            .apply()
    }

    fun markPublicExportFailed(context: Context, id: String, message: String) {
        exportPreferences(context).edit()
            .putString(exportStateKey(id), PublicExportState.FAILED.name)
            .putString(exportErrorKey(id), message.take(240))
            .apply()
    }

    fun exportCompletedMp4(
        context: Context,
        item: DownloadItem,
        onProgress: ((Long, Long) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): Uri {
        require(item.status == DownloadStatus.COMPLETED) { "The in-app download is not complete yet." }
        require(item.publicExportSupported) { "Only single-file MP4 sources can be copied as a standalone video." }

        exportPreferences(context).getString(exportUriKey(item.id), null)?.let {
            return Uri.parse(it)
        }

        val resolver = context.contentResolver
        val displayName = resolveExportFileName(context, item)
        findPublishedExport(context, displayName)?.let { existingUri ->
            val recovered = exportPreferences(context).edit()
                .putString(exportUriKey(item.id), existingUri.toString())
                .putString(exportStateKey(item.id), PublicExportState.SAVED.name)
                .remove(exportErrorKey(item.id))
                .commit()
            if (!recovered) throw IOException("The existing Downloads copy could not be registered in Owly.")
            return existingUri
        }
        removeAbandonedPendingExport(context, displayName)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, MimeTypes.VIDEO_MP4)
            put(MediaStore.MediaColumns.RELATIVE_PATH, PUBLIC_EXPORT_RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val targetUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Android could not create a file in the Downloads folder.")

        var copiedBytes = 0L
        var requestedLength = C.LENGTH_UNSET.toLong()
        var lastProgressAt = 0L
        var dataSource: androidx.media3.datasource.DataSource? = null

        try {
            val cacheDataSource = CacheDataSource.Factory()
                .setCache(getCache(context))
                .setUpstreamDataSourceFactory(
                    DefaultHttpDataSource.Factory()
                        .setUserAgent("OwlyMovie/1.0")
                        .setAllowCrossProtocolRedirects(true)
                        .setConnectTimeoutMs(20_000)
                        .setReadTimeoutMs(60_000)
                )
                .setCacheWriteDataSinkFactory(null)
                .createDataSource()
            dataSource = cacheDataSource
            requestedLength = cacheDataSource.open(DataSpec.Builder().setUri(Uri.parse(item.url)).build())
            val output = resolver.openOutputStream(targetUri, "w")
                ?: throw IOException("Android could not open the exported video file.")
            output.use { stream ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    if (isCancelled?.invoke() == true) throw java.util.concurrent.CancellationException()
                    val count = cacheDataSource.read(buffer, 0, buffer.size)
                    if (count == C.RESULT_END_OF_INPUT) break
                    if (count > 0) {
                        stream.write(buffer, 0, count)
                        copiedBytes += count
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastProgressAt >= 500L) {
                            val total = when {
                                requestedLength > 0L -> requestedLength
                                item.contentLength > 0L -> item.contentLength
                                else -> 0L
                            }
                            onProgress?.invoke(copiedBytes, total)
                            lastProgressAt = now
                        }
                    }
                }
                stream.flush()
            }
            if (copiedBytes <= 0L) throw IOException("The downloaded video cache is empty.")
            val expectedLength = when {
                requestedLength > 0L -> requestedLength
                item.contentLength > 0L -> item.contentLength
                else -> C.LENGTH_UNSET.toLong()
            }
            if (expectedLength > 0L && copiedBytes != expectedLength) {
                throw IOException("The exported copy is incomplete. Try saving it again.")
            }
            onProgress?.invoke(copiedBytes, copiedBytes)
            val published = resolver.update(
                targetUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            )
            if (published <= 0) throw IOException("Android could not publish the video in Downloads.")
            val stored = exportPreferences(context).edit()
                .putString(exportUriKey(item.id), targetUri.toString())
                .putString(exportStateKey(item.id), PublicExportState.SAVED.name)
                .remove(exportErrorKey(item.id))
                .commit()
            if (!stored) throw IOException("The saved video could not be registered in Owly.")
            return targetUri
        } catch (error: Exception) {
            runCatching { resolver.delete(targetUri, null, null) }
            throw error
        } finally {
            runCatching { dataSource?.close() }
        }
    }

    fun isStandaloneMp4(url: String, type: String): Boolean {
        val normalizedType = type.lowercase()
        val path = runCatching { Uri.parse(url).path.orEmpty().lowercase() }.getOrDefault("")
        val adaptive = path.endsWith(".m3u8") || path.endsWith(".mpd") ||
            normalizedType.contains("hls") || normalizedType.contains("mpegurl") ||
            normalizedType.contains("dash") || normalizedType.contains("mpd")
        if (adaptive) return false
        return path.endsWith(".mp4") || normalizedType == "mp4" || normalizedType.contains("video/mp4")
    }

    fun inferMimeType(url: String, type: String): String? {
        val normalizedType = type.lowercase()
        val path = runCatching { Uri.parse(url).lastPathSegment.orEmpty().lowercase() }.getOrDefault("")
        return when {
            normalizedType.contains("hls") || normalizedType.contains("m3u8") || normalizedType.contains("mpegurl") || path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            normalizedType.contains("dash") || normalizedType.contains("mpd") || normalizedType.contains("dash+xml") || path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            isStandaloneMp4(url, type) -> MimeTypes.VIDEO_MP4
            else -> null
        }
    }

    private fun enqueue(context: Context, request: DownloadRequest) {
        DownloadService.sendAddDownload(
            context.applicationContext,
            OwlyDownloadService::class.java,
            request,
            true
        )
    }

    private fun buildRequest(
        id: String,
        title: String,
        source: Source,
        posterUrl: String
    ): DownloadRequest {
        val url = source.url.trim()
        val metadata = JSONObject()
            .put("title", title)
            .put("quality", source.quality.ifBlank { "Auto" })
            .put("type", source.type)
            .put("poster", posterUrl)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        return DownloadRequest.Builder(id, Uri.parse(url))
            .setMimeType(inferMimeType(url, source.type))
            .setData(metadata)
            .build()
    }

    private fun toDownloadItem(context: Context, download: Download): DownloadItem {
        val metadata = runCatching {
            JSONObject(String(download.request.data, StandardCharsets.UTF_8))
        }.getOrDefault(JSONObject())
        val type = metadata.optString("type", "")
        val url = download.request.uri.toString()
        val publicSupported = isStandaloneMp4(url, type)
        val preferences = exportPreferences(context)
        val state = if (!publicSupported) {
            PublicExportState.NOT_AVAILABLE
        } else {
            runCatching {
                PublicExportState.valueOf(
                    preferences.getString(exportStateKey(download.request.id), null)
                        ?: if (preferences.getString(exportUriKey(download.request.id), null) != null) PublicExportState.SAVED.name else PublicExportState.NOT_STARTED.name
                )
            }.getOrDefault(PublicExportState.NOT_STARTED)
        }
        val uri = preferences.getString(exportUriKey(download.request.id), null)
        val error = preferences.getString(exportErrorKey(download.request.id), null)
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
        return DownloadItem(
            id = download.request.id,
            title = metadata.optString("title", "Untitled"),
            quality = metadata.optString("quality", "Auto"),
            url = url,
            type = type,
            posterUrl = metadata.optString("poster", ""),
            bytesDownloaded = download.bytesDownloaded.coerceAtLeast(0L),
            contentLength = download.contentLength.coerceAtLeast(0L),
            percentDownloaded = percent,
            status = status,
            failureReason = download.failureReason,
            updatedAtMs = download.updateTimeMs,
            publicExportSupported = publicSupported,
            publicExportState = state,
            publicExportUri = uri,
            publicExportError = error
        )
    }

    private fun schedulePublicExport(context: Context, item: DownloadItem) {
        if (item.status != DownloadStatus.COMPLETED || !item.publicExportSupported) return
        if (item.publicExportState != PublicExportState.NOT_STARTED) return
        enqueuePublicExport(context, item, ExistingWorkPolicy.KEEP)
    }

    private fun enqueuePublicExport(
        context: Context,
        item: DownloadItem,
        policy: ExistingWorkPolicy
    ) {
        val request = OneTimeWorkRequest.Builder(PublicDownloadExportWorker::class.java)
            .setInputData(
                Data.Builder()
                    .putString(PublicDownloadExportWorker.KEY_ID, item.id)
                    .putString(PublicDownloadExportWorker.KEY_TITLE, item.title)
                    .putString(PublicDownloadExportWorker.KEY_QUALITY, item.quality)
                    .putString(PublicDownloadExportWorker.KEY_URL, item.url)
                    .putString(PublicDownloadExportWorker.KEY_TYPE, item.type)
                    .putString(PublicDownloadExportWorker.KEY_POSTER, item.posterUrl)
                    .putLong(PublicDownloadExportWorker.KEY_SIZE, item.contentLength)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        exportPreferences(context).edit()
            .putString(exportStateKey(item.id), PublicExportState.QUEUED.name)
            .remove(exportErrorKey(item.id))
            .apply()
        try {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                EXPORT_WORK_PREFIX + item.id,
                policy,
                request
            )
        } catch (error: Exception) {
            markPublicExportFailed(
                context,
                item.id,
                error.message ?: "The public Downloads copy could not be scheduled."
            )
        }
    }

    private fun findPublishedExport(context: Context, displayName: String): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(displayName, PUBLIC_EXPORT_RELATIVE_PATH),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val rowId = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, rowId.toString())
            }
        }
        return null
    }

    private fun removeAbandonedPendingExport(context: Context, displayName: String) {
        val resolver = context.contentResolver
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.IS_PENDING} = 1"
        val abandonedIds = ArrayList<Long>()
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(displayName, PUBLIC_EXPORT_RELATIVE_PATH),
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            while (cursor.moveToNext()) abandonedIds += cursor.getLong(idColumn)
        }
        abandonedIds.forEach { rowId ->
            resolver.delete(
                Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, rowId.toString()),
                null,
                null
            )
        }
    }

    private fun resolveExportFileName(context: Context, item: DownloadItem): String {
        val preferences = exportPreferences(context)
        preferences.getString(exportNameKey(item.id), null)?.let { return it }

        val baseName = buildExportFileName(item)
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val alreadyExists = context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(baseName, PUBLIC_EXPORT_RELATIVE_PATH),
            null
        )?.use { cursor -> cursor.moveToFirst() } ?: false

        val selectedName = if (alreadyExists) {
            buildExportFileName(item, item.id.take(8))
        } else {
            baseName
        }
        val stored = preferences.edit().putString(exportNameKey(item.id), selectedName).commit()
        if (!stored) throw IOException("The public Downloads file name could not be saved.")
        return selectedName
    }

    private fun buildExportFileName(item: DownloadItem, suffix: String? = null): String {
        fun clean(value: String): String = value
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(90)
            .ifBlank { "Owly Movie" }
        val title = clean(item.title)
        val quality = clean(item.quality).replace(' ', '-')
        val uniqueSuffix = suffix?.let { " [$it]" }.orEmpty()
        return "$title - $quality$uniqueSuffix.mp4"
    }

    private fun exportPreferences(context: Context) =
        context.getSharedPreferences(EXPORT_PREFERENCES, Context.MODE_PRIVATE)

    private fun exportStateKey(id: String) = "state:$id"
    private fun exportNameKey(id: String) = "name:$id"
    private fun exportUriKey(id: String) = "uri:$id"
    private fun exportErrorKey(id: String) = "error:$id"

    private fun stableId(identity: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(StandardCharsets.UTF_8))
        return digest.take(16).joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }
}
