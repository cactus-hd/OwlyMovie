package com.amir.movieapp.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadService
import com.amir.movieapp.downloads.OwlyDownloadService
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.models.DownloadItem
import com.amir.movieapp.models.DownloadStatus
import com.amir.movieapp.models.PublicExportState
import com.amir.movieapp.downloads.OwlyDownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@OptIn(UnstableApi::class)
@Composable
fun DownloadsScreen(navController: NavController) {
    val context = LocalContext.current
    val managerResult = remember(context) { runCatching { OwlyDownloadManager.getDownloadManager(context) } }
    val manager = managerResult.getOrNull()
    var downloads by remember { mutableStateOf<List<DownloadItem>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(manager, refreshToken) {
        if (manager == null) {
            loadError = managerResult.exceptionOrNull()?.message ?: "Downloads could not be initialized"
            isRefreshing = false
            return@LaunchedEffect
        }
        var serviceRequestedForCurrentQueue = false
        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching { OwlyDownloadManager.getDownloads(context) }
            }
            result.onSuccess { items ->
                downloads = items
                loadError = null
                val hasPendingWork = items.any {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.RESTARTING
                }
                if (!hasPendingWork) {
                    serviceRequestedForCurrentQueue = false
                } else if (!serviceRequestedForCurrentQueue) {
                    serviceRequestedForCurrentQueue = true
                    runCatching {
                        DownloadService.startForeground(context, OwlyDownloadService::class.java)
                    }.onFailure { error ->
                        Toast.makeText(
                            context,
                            error.message ?: "Unable to resume background downloads",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }.onFailure {
                loadError = it.message ?: "Unable to read downloads"
            }
            isRefreshing = false
            delay(1_500)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (downloads.isEmpty()) "Saved for offline viewing" else "${downloads.size} saved item${if (downloads.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            isRefreshing && downloads.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            loadError != null && downloads.isEmpty() -> DownloadLoadError(
                message = loadError.orEmpty(),
                onRetry = { isRefreshing = true; refreshToken++ }
            )
            downloads.isEmpty() -> EmptyDownloadsState()
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(downloads, key = { it.id }) { item ->
                    DownloadCard(
                        item = item,
                        onPause = {
                            performDownloadAction(context, "Could not pause this download") {
                                OwlyDownloadManager.pause(context, item.id)
                            }
                        },
                        onResume = {
                            performDownloadAction(context, "Could not resume this download") {
                                OwlyDownloadManager.resume(context, item.id)
                            }
                        },
                        onRetry = {
                            performDownloadAction(context, "Retry could not be started") {
                                OwlyDownloadManager.retry(context, item)
                            }
                        },
                        onRemove = {
                            performDownloadAction(context, "Could not remove this download") {
                                OwlyDownloadManager.remove(context, item.id)
                            }
                        },
                        onPlay = { openDownloadedItem(navController, item) },
                        onOpenPublicFile = { openPublicDownload(context, item.publicExportUri) },
                        onRetryPublicExport = {
                            OwlyDownloadManager.retryPublicExport(context, item)
                            refreshToken++
                        }
                    )
                }
            }
        }
    }
}

private inline fun performDownloadAction(
    context: android.content.Context,
    fallbackMessage: String,
    action: () -> Unit
) {
    runCatching(action).onFailure { error ->
        Toast.makeText(context, error.message ?: fallbackMessage, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun DownloadLoadError(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(38.dp)
            )
            Text("Downloads unavailable", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            OutlinedButton(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
private fun EmptyDownloadsState() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(82.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FolderOff, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text("Nothing downloaded yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Open a movie or series, choose a quality and tap Download. Your saved titles will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun DownloadCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit,
    onOpenPublicFile: () -> Unit,
    onRetryPublicExport: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier.size(width = 92.dp, height = 126.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (item.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(30.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.quality, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    StatusIcon(item.status)
                    Text(statusLabel(item), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }

                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.RESTARTING -> {
                        if (item.percentDownloaded >= 0f) {
                            LinearProgressIndicator(
                                progress = (item.percentDownloaded / 100f).coerceIn(0f, 1f),
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                color = colors.primary,
                                trackColor = colors.surfaceVariant
                            )
                            val progressText = if (item.contentLength > 0L) {
                                "${item.percentDownloaded.toInt()}% · ${Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, item.bytesDownloaded)} / ${Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, item.contentLength)}"
                            } else {
                                "${Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, item.bytesDownloaded)} downloaded"
                            }
                            Text(progressText, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape), color = colors.primary)
                            Text("Preparing download…", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, item.bytesDownloaded),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                            when (item.publicExportState) {
                                PublicExportState.NOT_AVAILABLE -> Text(
                                    "Available offline in Owly. This stream is not a single MP4 file.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                PublicExportState.NOT_STARTED, PublicExportState.QUEUED -> Text(
                                    "Preparing a copy in Downloads…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                                PublicExportState.COPYING -> Text(
                                    "Saving a copy to Downloads…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary
                                )
                                PublicExportState.SAVED -> Text(
                                    "Also saved in Downloads / Owly Movie",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                PublicExportState.FAILED -> Text(
                                    item.publicExportError ?: "Could not save a copy to Downloads.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    DownloadStatus.FAILED -> {
                        Text("The source could not be downloaded. You can retry or remove it.", style = MaterialTheme.typography.labelSmall, color = colors.error)
                    }
                    else -> Unit
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (item.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.RESTARTING -> {
                            OutlinedButton(onClick = onPause, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)) {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Pause", fontSize = 12.sp)
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            Button(onClick = onResume, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Resume", fontSize = 12.sp)
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            Button(
                                onClick = onPlay,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play", fontSize = 11.sp, maxLines = 1, softWrap = false)
                            }
                            when (item.publicExportState) {
                                PublicExportState.SAVED -> OutlinedButton(
                                    onClick = onOpenPublicFile,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open file", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                                PublicExportState.FAILED -> OutlinedButton(
                                    onClick = onRetryPublicExport,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save again", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                                else -> Unit
                            }
                        }
                        DownloadStatus.FAILED -> {
                            OutlinedButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Retry", fontSize = 12.sp)
                            }
                        }
                        else -> Unit
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove download", tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(status: DownloadStatus) {
    val icon = when (status) {
        DownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
        DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
        DownloadStatus.PAUSED -> Icons.Rounded.Pause
        DownloadStatus.REMOVING -> Icons.Rounded.DeleteOutline
        else -> Icons.Rounded.Schedule
    }
    val tint = when (status) {
        DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
}

private fun statusLabel(item: DownloadItem): String = when (item.status) {
    DownloadStatus.QUEUED -> "Queued"
    DownloadStatus.DOWNLOADING -> "Downloading"
    DownloadStatus.PAUSED -> "Paused"
    DownloadStatus.COMPLETED -> "Available offline"
    DownloadStatus.FAILED -> "Download failed (${item.failureReason})"
    DownloadStatus.REMOVING -> "Removing"
    DownloadStatus.RESTARTING -> "Restarting"
}


private fun openPublicDownload(context: android.content.Context, value: String?) {
    if (value.isNullOrBlank()) return
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(value), "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No video player is installed to open this file.", Toast.LENGTH_LONG).show()
    } catch (error: Exception) {
        Toast.makeText(context, error.message ?: "Could not open the saved video.", Toast.LENGTH_LONG).show()
    }
}

private fun openDownloadedItem(navController: NavController, item: DownloadItem) {
    val sourcesJson = JSONArray().put(
        JSONObject()
            .put("id", 0)
            .put("quality", item.quality)
            .put("type", item.type)
            .put("url", item.url)
    ).toString()

    navController.currentBackStackEntry?.savedStateHandle?.apply {
        set("owly_player_title", item.title)
        set("owly_player_url", item.url)
        set("owly_player_sources", sourcesJson)
        set("owly_player_offline", true)
    }
    navController.navigate("Player screen")
}
