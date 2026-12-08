package com.amir.movieapp.navigation

import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.widget.FrameLayout
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import kotlin.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.amir.movieapp.R
import com.amir.movieapp.models.Source
import com.amir.movieapp.downloads.OwlyDownloadManager
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import kotlinx.coroutines.delay
import org.json.JSONArray

private val PlaybackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    navController: NavController,
    encodedTitle: String,
    encodedUrl: String,
    availableSourcesJson: String,
    isDarkTheme: Boolean,
    isOfflinePlayback: Boolean = false
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val title = encodedTitle.ifBlank { "Owly Movie" }
    val fallbackUrl = encodedUrl.trim()

    val availableSources = remember(availableSourcesJson, fallbackUrl) {
        val parsed = runCatching {
            val array = JSONArray(availableSourcesJson)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").trim()
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        add(
                            Source(
                                id = item.optInt("id", index),
                                quality = item.optString("quality", "Auto").ifBlank { "Auto" },
                                type = item.optString("type", "").orEmpty(),
                                url = url
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
        (parsed.ifEmpty {
            if (fallbackUrl.startsWith("http://") || fallbackUrl.startsWith("https://")) {
                listOf(Source(0, "Auto", "", fallbackUrl))
            } else emptyList()
        }).distinctBy { it.url }
    }

    var activeSource by remember(availableSources) {
        mutableStateOf(availableSources.firstOrNull { it.url == fallbackUrl } ?: availableSources.firstOrNull())
    }
    var isPlaying by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var seekDraft by remember { mutableFloatStateOf(0f) }
    var isSeeking by remember { mutableStateOf(false) }
    var duration by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isFullScreen by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableStateOf(1f) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var resumePosition by remember { mutableLongStateOf(0L) }
    var hasSubtitleTracks by remember { mutableStateOf(false) }

    val exoPlayer = remember(context, isOfflinePlayback) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // keep a smaller steady-state buffer to limit memory use
                50_000, // cap buffering during longer streams
                1_000,  // start after a short initial buffer
                2_500   // resume promptly after rebuffering
            )
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    OwlyDownloadManager.playbackDataSourceFactory(context, isOfflinePlayback)
                )
            )
            .setLoadControl(loadControl)
            .build()
            .apply {
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                setHandleAudioBecomingNoisy(true)
                setPlaybackParameters(PlaybackParameters(1f))
            }
    }

    val loadingComposition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.player_loading)
    )
    val loadingProgress by animateLottieCompositionAsState(
        composition = loadingComposition,
        iterations = LottieConstants.IterateForever,
        isPlaying = isLoading,
        restartOnPlay = true
    )

    DisposableEffect(activity, isDarkTheme) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousOrientation = activity?.requestedOrientation
        val previousSystemBarsBehavior = controller?.systemBarsBehavior
        val previousCutoutMode = window?.attributes?.layoutInDisplayCutoutMode

        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window?.let { currentWindow ->
            currentWindow.attributes = currentWindow.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (window != null && previousCutoutMode != null) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = previousCutoutMode }
            }
            controller?.apply {
                show(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = previousSystemBarsBehavior ?: WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                isAppearanceLightStatusBars = !isDarkTheme
                isAppearanceLightNavigationBars = !isDarkTheme
            }
            if (activity != null && previousOrientation != null) {
                activity.requestedOrientation = previousOrientation
            }
        }
    }

    BackHandler(enabled = isFullScreen || showSettings) {
        if (showSettings) {
            showSettings = false
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            isFullScreen = false
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playbackError = buildString {
                    append("Playback failed: ")
                    append(error.errorCodeName)
                    error.message?.takeIf(String::isNotBlank)?.let { append("\n"); append(it.take(180)) }
                }
                isLoading = false
                isPlaying = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isLoading = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) {
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                    playbackError = null
                }
                if (playbackState == Player.STATE_ENDED) isPlaying = false
            }

            override fun onTracksChanged(tracks: Tracks) {
                hasSubtitleTracks = tracks.groups.any { group -> group.type == C.TRACK_TYPE_TEXT && group.length > 0 }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(activeSource?.url, retryNonce) {
        val sourceUrl = activeSource?.url.orEmpty()
        playbackError = null
        duration = 0L
        if (sourceUrl.isBlank()) {
            isLoading = false
            playbackError = "No playable stream URL was provided by the catalogue."
            return@LaunchedEffect
        }

        val mediaUri = runCatching { android.net.Uri.parse(sourceUrl) }.getOrNull()
        if (mediaUri == null || mediaUri.scheme?.lowercase() !in setOf("http", "https")) {
            isLoading = false
            playbackError = "Unsupported stream URL. Expected an HTTP or HTTPS media link."
            return@LaunchedEffect
        }

        try {
            isLoading = true
            isPlaying = false
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            val mediaItem = MediaItem.Builder()
                .setUri(mediaUri)
                .apply {
                    OwlyDownloadManager.inferMimeType(sourceUrl, activeSource?.type.orEmpty())?.let {
                        setMimeType(it)
                    }
                }
                .build()
            exoPlayer.setMediaItem(mediaItem, resumePosition)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            exoPlayer.setPlaybackParameters(PlaybackParameters(playbackSpeed))
            exoPlayer.volume = if (isMuted) 0f else 1f
        } catch (error: Exception) {
            isLoading = false
            isPlaying = false
            playbackError = "Unable to initialize this stream: ${error.message ?: "Unknown error"}"
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            duration = exoPlayer.duration.coerceAtLeast(0L)
            if (!isSeeking) seekDraft = currentPosition.toFloat()
            delay(700)
        }
    }

    LaunchedEffect(showControls, isPlaying, playbackError, showSettings) {
        if (showControls && isPlaying && playbackError == null && !showSettings) {
            delay(4_500)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showControls = !showControls }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    setBackgroundColor(AndroidColor.BLACK)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { playerView ->
                playerView.player = exoPlayer
                playerView.useController = false
                playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        )

        if (isLoading && playbackError == null) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (loadingComposition != null) {
                        LottieAnimation(
                            composition = loadingComposition,
                            progress = { loadingProgress },
                            modifier = Modifier.size(width = 106.dp, height = 160.dp)
                        )
                    }
                    Text("Preparing your movie", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        playbackError?.let { message ->
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xE61B1B1F)).padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("This title couldn't be played", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(message, color = Color.White.copy(alpha = 0.76f), fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { resumePosition = 0L; retryNonce++ }, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent)) {
                        Text("Try again", color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Button(onClick = { navController.popBackStack() }, colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f))) {
                        Text("Go back", color = Color.White)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && playbackError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxWidth().height(112.dp).align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                )
                Box(
                    Modifier.fillMaxWidth().height(152.dp).align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))))
                )

                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerRoundButton(onClick = { navController.popBackStack() }, description = "Back") {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(activeSource?.quality?.takeIf { it.isNotBlank() } ?: "Auto quality")
                                append("  ·  ")
                                append("${playbackSpeed}×")
                            },
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp
                        )
                    }
                    PlayerRoundButton(onClick = { showSettings = true }, description = "Playback settings") {
                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White)
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(30.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerControlButton(
                        onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        icon = { tint -> Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind 10 seconds", tint = tint, modifier = Modifier.size(30.dp)) },
                        size = 56.dp
                    )
                    PlayerControlButton(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        icon = { tint -> Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play", tint = tint, modifier = Modifier.size(39.dp)) },
                        size = 78.dp,
                        background = OwlyAccent
                    )
                    PlayerControlButton(
                        onClick = {
                            val maxDuration = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDuration))
                        },
                        icon = { tint -> Icon(Icons.Rounded.FastForward, contentDescription = "Forward 10 seconds", tint = tint, modifier = Modifier.size(30.dp)) },
                        size = 56.dp
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(currentPosition), color = Color.White, fontSize = 12.sp)
                        Text(formatTime(duration), color = Color.White, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            value = (if (isSeeking) seekDraft else currentPosition.toFloat()).coerceIn(0f, (duration.takeIf { it > 0L } ?: 1L).toFloat()),
                            onValueChange = { value ->
                                seekDraft = value
                                isSeeking = true
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(seekDraft.toLong())
                                currentPosition = seekDraft.toLong()
                                isSeeking = false
                            },
                            valueRange = 0f..(duration.takeIf { it > 0L } ?: 1L).toFloat(),
                            colors = SliderDefaults.colors(thumbColor = OwlyAccent, activeTrackColor = OwlyAccent, inactiveTrackColor = Color.White.copy(alpha = 0.30f)),
                            modifier = Modifier.weight(1f)
                        )
                        PlayerRoundButton(onClick = { isMuted = !isMuted; exoPlayer.volume = if (isMuted) 0f else 1f }, description = if (isMuted) "Unmute" else "Mute") {
                            Icon(if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(3.dp))
                        PlayerRoundButton(
                            onClick = {
                                if (isFullScreen) {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                    isFullScreen = false
                                } else {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    isFullScreen = true
                                }
                            },
                            description = if (isFullScreen) "Exit landscape" else "Landscape fullscreen"
                        ) {
                            Icon(if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Playback settings", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                    Text("Adjust how this title plays", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playback speed", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlaybackSpeeds.forEach { speed ->
                            FilterChip(
                                selected = playbackSpeed == speed,
                                onClick = {
                                    playbackSpeed = speed
                                    exoPlayer.setPlaybackParameters(PlaybackParameters(speed))
                                },
                                label = { Text(if (speed == 1f) "1×" else "${speed}×") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OwlyAccent,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }

                if (availableSources.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Video quality", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                        availableSources.forEach { source ->
                            val selected = source.url.orEmpty() == activeSource?.url.orEmpty()
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(13.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (!selected) {
                                        resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        activeSource = source
                                    }
                                    showSettings = false
                                    showControls = true
                                }
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(source.quality.orEmpty().ifBlank { "Auto" }, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                        if (source.type.orEmpty().isNotBlank()) Text(source.type.orEmpty().uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Video quality", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                        Text(activeSource?.quality ?: "Automatic", style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Subtitles", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                        Text(
                            when {
                                !hasSubtitleTracks -> "No embedded subtitle track detected"
                                subtitlesEnabled -> "Subtitles enabled when available"
                                else -> "Subtitles turned off"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = OwlyMuted
                        )
                    }
                    Switch(
                        checked = subtitlesEnabled,
                        enabled = hasSubtitleTracks,
                        onCheckedChange = { enabled ->
                            subtitlesEnabled = enabled
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
                                .build()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerRoundButton(
    onClick: () -> Unit,
    description: String,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(42.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.38f))
            .semantics { contentDescription = description }
    ) { content() }
}

@Composable
private fun PlayerControlButton(
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    size: Dp,
    background: Color = Color.Black.copy(alpha = 0.42f)
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(background).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { icon(Color.White) }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    val remainingMinutes = minutes % 60
    return if (hours > 0) String.format("%d:%02d:%02d", hours, remainingMinutes, seconds)
    else String.format("%02d:%02d", remainingMinutes, seconds)
}
