package com.amir.movieapp.navigation

import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.FrameLayout
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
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
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.CaptionStyleCompat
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale
import com.amir.movieapp.utils.SubtitleFileSupport
import com.amir.movieapp.utils.EpisodeTrackingLaunch
import com.amir.movieapp.utils.EpisodeTrackerManager
import com.amir.movieapp.viewModel.MovieViewModel

private val PlaybackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private const val SUBTITLE_PREFS = "owly_subtitle_preferences"
private const val DEFAULT_SUBTITLE_TEXT_COLOR = -1
private const val DEFAULT_SUBTITLE_BACKGROUND_COLOR = -1728053248
private const val DEFAULT_SUBTITLE_SIZE_SP = 24f
private const val EXTERNAL_SUBTITLE_TRACK_ID = "owly-external-subtitle"

private enum class SubtitleMode { AUTO, OFF, MANUAL }

private data class SubtitleTrackOption(
    val id: String,
    val trackGroup: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val formatId: String?,
    val selected: Boolean
)

private data class SubtitleColorOption(val label: String, val color: Int)

private val subtitleTextColors = listOf(
    SubtitleColorOption("White", AndroidColor.WHITE),
    SubtitleColorOption("Yellow", AndroidColor.rgb(255, 230, 128)),
    SubtitleColorOption("Cyan", AndroidColor.rgb(130, 225, 255)),
    SubtitleColorOption("Mint", AndroidColor.rgb(147, 240, 190)),
    SubtitleColorOption("Pink", AndroidColor.rgb(255, 170, 205)),
    SubtitleColorOption("Black", AndroidColor.BLACK)
)

private val subtitleBackgroundColors = listOf(
    SubtitleColorOption("Clear", AndroidColor.TRANSPARENT),
    SubtitleColorOption("Light", 0x66000000),
    SubtitleColorOption("Medium", 0x99000000.toInt()),
    SubtitleColorOption("Strong", 0xDD000000.toInt()),
    SubtitleColorOption("Navy", 0xCC122033.toInt()),
    SubtitleColorOption("White", 0xCCFFFFFF.toInt())
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    navController: NavController,
    encodedTitle: String,
    encodedUrl: String,
    availableSourcesJson: String,
    isDarkTheme: Boolean,
    isOfflinePlayback: Boolean = false,
    episodeTrackingJson: String = "",
    movieViewModel: MovieViewModel? = null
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
    var isMuted by remember { mutableStateOf(false) }
    val episodeTracking = remember(episodeTrackingJson) {
        EpisodeTrackingLaunch.fromJson(episodeTrackingJson)
    }
    var episodeProgressLoaded by remember(episodeTracking?.progressKey) {
        mutableStateOf(episodeTracking == null)
    }
    var resumePosition by remember(episodeTracking?.progressKey) {
        mutableLongStateOf(0L)
    }
    LaunchedEffect(episodeTracking?.progressKey) {
        val tracking = episodeTracking
        if (tracking == null) {
            episodeProgressLoaded = true
            return@LaunchedEffect
        }
        episodeProgressLoaded = false
        val saved = withContext(Dispatchers.IO) {
            EpisodeTrackerManager.getProgress(context.applicationContext, tracking.progressKey)
        }
        resumePosition = saved?.takeUnless { it.watched }?.positionMs ?: 0L
        episodeProgressLoaded = true
    }

    var subtitleMode by remember { mutableStateOf(SubtitleMode.AUTO) }
    var subtitleTrackOptions by remember { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var selectedSubtitleTrackId by remember { mutableStateOf<String?>(null) }
    var importedSubtitle by remember { mutableStateOf<SubtitleFileSupport.ImportedSubtitle?>(null) }
    var subtitleImportError by remember { mutableStateOf<String?>(null) }
    var isImportingSubtitle by remember { mutableStateOf(false) }
    var retryWithoutSubtitle by remember { mutableStateOf(false) }

    val subtitlePrefs = remember(context) {
        context.getSharedPreferences(SUBTITLE_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var subtitleTextColor by remember(subtitlePrefs) {
        mutableIntStateOf(subtitlePrefs.getInt("text_color", DEFAULT_SUBTITLE_TEXT_COLOR))
    }
    var subtitleBackgroundColor by remember(subtitlePrefs) {
        mutableIntStateOf(subtitlePrefs.getInt("background_color", DEFAULT_SUBTITLE_BACKGROUND_COLOR))
    }
    var subtitleSizeSp by remember(subtitlePrefs) {
        mutableFloatStateOf(subtitlePrefs.getFloat("size_sp", DEFAULT_SUBTITLE_SIZE_SP).coerceIn(16f, 36f))
    }
    var subtitleFontName by remember(subtitlePrefs) {
        mutableStateOf(subtitlePrefs.getString("font_name", null))
    }
    var subtitleTypeface by remember { mutableStateOf<Typeface?>(null) }
    var fontImportError by remember { mutableStateOf<String?>(null) }
    var isImportingFont by remember { mutableStateOf(false) }

    // Player.Listener lives for the lifetime of ExoPlayer. Keep volatile Compose values fresh
    // without removing/releasing the player whenever subtitle UI state changes.
    val latestImportedSubtitle by rememberUpdatedState(importedSubtitle)
    val latestRetryWithoutSubtitle by rememberUpdatedState(retryWithoutSubtitle)

    val coroutineScope = rememberCoroutineScope()

    val exoPlayer = remember(context, isOfflinePlayback) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                50_000,
                1_000,
                2_500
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

    LaunchedEffect(Unit) {
        // A previous process may have been killed before it could clean up its temporary
        // side-loaded files. No previous PlayerScreen is active at this point.
        withContext(Dispatchers.IO) { SubtitleFileSupport.cleanupStoredSubtitles(context) }
        val storedFont = withContext(Dispatchers.IO) { SubtitleFileSupport.findStoredFont(context) }
        if (storedFont != null) {
            val loadedTypeface = withContext(Dispatchers.IO) {
                runCatching { Typeface.createFromFile(storedFont) }.getOrNull()
            }
            if (loadedTypeface != null) {
                subtitleTypeface = loadedTypeface
            } else {
                SubtitleFileSupport.removeStoredFont(context)
                subtitleFontName = null
            }
        } else {
            subtitleFontName = null
        }
    }

    LaunchedEffect(subtitleTextColor, subtitleBackgroundColor, subtitleSizeSp, subtitleFontName) {
        subtitlePrefs.edit()
            .putInt("text_color", subtitleTextColor)
            .putInt("background_color", subtitleBackgroundColor)
            .putFloat("size_sp", subtitleSizeSp.coerceIn(16f, 36f))
            .apply {
                if (subtitleFontName.isNullOrBlank()) remove("font_name")
                else putString("font_name", subtitleFontName)
            }
            .apply()
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isImportingSubtitle = true
                subtitleImportError = null
                val result = runCatching {
                    withContext(Dispatchers.IO) { SubtitleFileSupport.importSubtitle(context, uri) }
                }
                result.onSuccess { imported ->
                    importedSubtitle = imported
                    retryWithoutSubtitle = false
                    subtitleMode = SubtitleMode.AUTO
                    selectedSubtitleTrackId = null
                    resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                    retryNonce++
                    showControls = true
                }.onFailure { error ->
                    subtitleImportError = error.message ?: "Could not import the subtitle file."
                }
                isImportingSubtitle = false
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isImportingFont = true
                fontImportError = null
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val imported = SubtitleFileSupport.importFont(context, uri)
                        imported to Typeface.createFromFile(imported.file)
                    }
                }
                result.onSuccess { (imported, typeface) ->
                    subtitleFontName = imported.displayName
                    subtitleTypeface = typeface
                }.onFailure { error ->
                    fontImportError = error.message ?: "Could not import this font."
                }
                isImportingFont = false
            }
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
                if (!playing) {
                    episodeTracking?.let { tracking ->
                        val checkpointPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val checkpointDuration = exoPlayer.duration.coerceAtLeast(0L)
                        val capturedAt = System.currentTimeMillis()
                        coroutineScope.launch(Dispatchers.IO) {
                            EpisodeTrackerManager.recordPlayback(
                                context.applicationContext, tracking, checkpointPosition, checkpointDuration,
                                capturedAtMs = capturedAt
                            )
                        }
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // A malformed/unsupported side-loaded subtitle must never permanently prevent
                // the movie itself from playing. Retry once without the optional subtitle.
                if (latestImportedSubtitle != null && !latestRetryWithoutSubtitle) {
                    resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                    retryWithoutSubtitle = true
                    subtitleImportError = "Playback failed while an external subtitle was attached. Retrying without it."
                    isLoading = true
                    isPlaying = false
                    retryNonce++
                    return
                }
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
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    episodeTracking?.let { tracking ->
                        val checkpointPosition = exoPlayer.duration.coerceAtLeast(exoPlayer.currentPosition).coerceAtLeast(0L)
                        val checkpointDuration = exoPlayer.duration.coerceAtLeast(0L)
                        val capturedAt = System.currentTimeMillis()
                        coroutineScope.launch(Dispatchers.IO) {
                            EpisodeTrackerManager.recordPlayback(
                                context.applicationContext, tracking, checkpointPosition, checkpointDuration,
                                completed = true, capturedAtMs = capturedAt
                            )
                            withContext(Dispatchers.Main) {
                                movieViewModel?.refreshEpisodeProgress(context, tracking.seriesId)
                            }
                        }
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val options = buildList {
                    tracks.groups.forEachIndexed { groupIndex, group ->
                        if (group.type == C.TRACK_TYPE_TEXT) {
                            for (trackIndex in 0 until group.length) {
                                if (!group.isTrackSupported(trackIndex)) continue
                                val format = group.getTrackFormat(trackIndex)
                                val language = format.language
                                    ?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                                val rawLabel = format.label?.trim()?.takeIf { it.isNotEmpty() }
                                val label = listOfNotNull(rawLabel, language?.uppercase(Locale.ROOT))
                                    .distinct()
                                    .joinToString(" · ")
                                    .ifBlank { "Subtitle ${size + 1}" }
                                add(
                                    SubtitleTrackOption(
                                        id = "$groupIndex:$trackIndex:${format.id.orEmpty()}",
                                        trackGroup = group.mediaTrackGroup,
                                        trackIndex = trackIndex,
                                        label = label,
                                        language = language,
                                        formatId = format.id,
                                        selected = group.isTrackSelected(trackIndex)
                                    )
                                )
                            }
                        }
                    }
                }
                subtitleTrackOptions = options
                selectedSubtitleTrackId = options.firstOrNull { it.selected }?.id

            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            episodeTracking?.let { tracking ->
                // Capture player values before release, then serialize the final checkpoint
                // on IO. Do not JSON-encode the complete progress store on the UI thread.
                val finalPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                val finalDuration = exoPlayer.duration.coerceAtLeast(0L)
                val completed = exoPlayer.playbackState == Player.STATE_ENDED
                val capturedAt = System.currentTimeMillis()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    EpisodeTrackerManager.recordPlayback(
                        context.applicationContext, tracking,
                        finalPosition, finalDuration,
                        completed = completed,
                        capturedAtMs = capturedAt
                    )
                    withContext(Dispatchers.Main.immediate) {
                        movieViewModel?.refreshEpisodeProgress(context, tracking.seriesId)
                    }
                }
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            SubtitleFileSupport.cleanupStoredSubtitles(context)
        }
    }

    // Keep automatic side-load selection in Compose state rather than inside the long-lived
    // Player.Listener. That prevents a fast manual track tap from racing a stale AUTO callback.
    LaunchedEffect(subtitleTrackOptions, importedSubtitle, subtitleMode) {
        // `importedSubtitle` is backed by Compose's delegated state, so capture a stable local
        // value before reading its properties; Kotlin cannot smart-promote a delegated property.
        val activeImportedSubtitle = importedSubtitle ?: return@LaunchedEffect
        if (subtitleMode != SubtitleMode.AUTO) return@LaunchedEffect
        val externalOption = subtitleTrackOptions.firstOrNull { it.formatId == EXTERNAL_SUBTITLE_TRACK_ID }
            ?: subtitleTrackOptions.firstOrNull {
                it.label.contains(activeImportedSubtitle.displayName, ignoreCase = true)
            }
        if (externalOption != null && !externalOption.selected) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .addOverride(TrackSelectionOverride(externalOption.trackGroup, listOf(externalOption.trackIndex)))
                .build()
        }
    }

    LaunchedEffect(activeSource?.url, retryNonce, importedSubtitle, retryWithoutSubtitle, episodeProgressLoaded) {
        if (!episodeProgressLoaded) {
            isLoading = true
            return@LaunchedEffect
        }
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
            subtitleTrackOptions = emptyList()
            selectedSubtitleTrackId = null
            if (subtitleMode == SubtitleMode.MANUAL) {
                // An override belongs to a particular TrackGroup and must not leak to a new source.
                subtitleMode = SubtitleMode.AUTO
                selectedSubtitleTrackId = null
            }
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitleMode == SubtitleMode.OFF)
                .build()

            val subtitleConfigurations = importedSubtitle
                ?.takeUnless { retryWithoutSubtitle }
                ?.let { imported ->
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(imported.file))
                            .setId(EXTERNAL_SUBTITLE_TRACK_ID)
                            .setMimeType(imported.mimeType)
                            .setLanguage("und")
                            .setLabel(imported.displayName)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                }
                .orEmpty()

            val mediaItem = MediaItem.Builder()
                .setUri(mediaUri)
                .setSubtitleConfigurations(subtitleConfigurations)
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

    LaunchedEffect(exoPlayer, episodeTracking) {
        var lastEpisodeCheckpointAt = 0L
        while (true) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            duration = exoPlayer.duration.coerceAtLeast(0L)
            if (!isSeeking) seekDraft = currentPosition.toFloat()

            val tracking = episodeTracking
            val now = android.os.SystemClock.elapsedRealtime()
            if (tracking != null && isPlaying && duration > 0L && now - lastEpisodeCheckpointAt >= 5_000L) {
                // SharedPreferences JSON work is moved off the UI thread; a long series
                // history must never cause a playback frame hitch during checkpoints.
                val capturedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    EpisodeTrackerManager.recordPlayback(
                        context.applicationContext, tracking, currentPosition, duration, capturedAtMs = capturedAt
                    )
                }
                lastEpisodeCheckpointAt = now
            }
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
                    applySubtitleAppearance(this, subtitleTextColor, subtitleBackgroundColor, subtitleSizeSp, subtitleTypeface)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { playerView ->
                playerView.player = exoPlayer
                playerView.useController = false
                playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                applySubtitleAppearance(playerView, subtitleTextColor, subtitleBackgroundColor, subtitleSizeSp, subtitleTypeface)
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
                    Button(
                        onClick = {
                            resumePosition = 0L
                            if (importedSubtitle != null) retryWithoutSubtitle = false
                            subtitleImportError = null
                            retryNonce++
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent)
                    ) {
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
                                        retryWithoutSubtitle = false
                                        subtitleImportError = null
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

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Subtitles", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                        Text(
                            when {
                                subtitleMode == SubtitleMode.OFF -> "Subtitles are turned off"
                                retryWithoutSubtitle -> "Subtitle failed to load; video is continuing without it"
                                subtitleTrackOptions.isEmpty() && importedSubtitle == null -> "No subtitle track is available in this source"
                                importedSubtitle != null && !retryWithoutSubtitle -> "${importedSubtitle?.displayName} is ready"
                                subtitleTrackOptions.isNotEmpty() -> "${subtitleTrackOptions.size} available track(s)"
                                else -> "Choose a subtitle track or add a subtitle file"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = OwlyMuted
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = subtitleMode == SubtitleMode.AUTO,
                            onClick = {
                                subtitleMode = SubtitleMode.AUTO
                                selectedSubtitleTrackId = null
                                if (retryWithoutSubtitle && importedSubtitle != null) {
                                    resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    retryWithoutSubtitle = false
                                    subtitleImportError = null
                                    retryNonce++
                                } else {
                                    subtitleImportError = null
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .build()
                                }
                            },
                            label = { Text("Auto") },
                            leadingIcon = if (subtitleMode == SubtitleMode.AUTO) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null
                        )
                        FilterChip(
                            selected = subtitleMode == SubtitleMode.OFF,
                            onClick = {
                                subtitleMode = SubtitleMode.OFF
                                selectedSubtitleTrackId = null
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .build()
                            },
                            label = { Text("Off") },
                            leadingIcon = if (subtitleMode == SubtitleMode.OFF) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null
                        )
                    }

                    if (subtitleTrackOptions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("Available tracks", style = MaterialTheme.typography.labelLarge, color = OwlyMuted)
                            subtitleTrackOptions.forEach { option ->
                                val selected = subtitleMode != SubtitleMode.OFF && selectedSubtitleTrackId == option.id
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(13.dp),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        subtitleMode = SubtitleMode.MANUAL
                                        selectedSubtitleTrackId = option.id
                                        subtitleImportError = null
                                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                            .addOverride(TrackSelectionOverride(option.trackGroup, listOf(option.trackIndex)))
                                            .build()
                                    }
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(10.dp))
                                        Text(option.label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                                        if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Add subtitle file", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                    Text("SRT · VTT · TTML · DFXP · ASS · SSA", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                                }
                                OutlinedButton(
                                    onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                                    enabled = !isImportingSubtitle
                                ) {
                                    if (isImportingSubtitle) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp), strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (importedSubtitle == null) "Browse" else "Replace")
                                }
                            }
                            importedSubtitle?.let { imported ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = OwlyAccent)
                                    Spacer(Modifier.width(8.dp))
                                    Text(imported.displayName, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TextButton(onClick = {
                                        importedSubtitle = null
                                        retryWithoutSubtitle = false
                                        subtitleImportError = null
                                        selectedSubtitleTrackId = null
                                        subtitleMode = SubtitleMode.AUTO
                                        resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        retryNonce++
                                    }) { Text("Remove") }
                                }
                                if (retryWithoutSubtitle) {
                                    TextButton(onClick = {
                                        resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        subtitleMode = SubtitleMode.AUTO
                                        retryWithoutSubtitle = false
                                        subtitleImportError = null
                                        selectedSubtitleTrackId = null
                                        retryNonce++
                                    }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Retry with subtitle")
                                    }
                                }
                            }
                            subtitleImportError?.let { error ->
                                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                androidx.compose.material3.HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Subtitle appearance", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                    Surface(
                        color = Color(subtitleBackgroundColor),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Text(
                                "Subtitle preview · نمونه زیرنویس",
                                color = Color(subtitleTextColor),
                                fontSize = subtitleSizeSp.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = subtitleTypeface?.let { FontFamily(it) } ?: FontFamily.Default,
                                maxLines = 2
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Text size", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                            Text("${subtitleSizeSp.toInt()} sp", color = OwlyMuted, style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = subtitleSizeSp,
                            onValueChange = { subtitleSizeSp = it.coerceIn(16f, 36f) },
                            valueRange = 16f..36f,
                            steps = 19,
                            colors = SliderDefaults.colors(thumbColor = OwlyAccent, activeTrackColor = OwlyAccent)
                        )
                    }

                    SubtitleColorSelector(
                        title = "Text color",
                        selectedColor = subtitleTextColor,
                        options = subtitleTextColors,
                        onSelect = { subtitleTextColor = it }
                    )
                    SubtitleColorSelector(
                        title = "Background color",
                        selectedColor = subtitleBackgroundColor,
                        options = subtitleBackgroundColors,
                        onSelect = { subtitleBackgroundColor = it }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Custom font", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text(
                                    subtitleFontName ?: "Use the player's default font",
                                    color = OwlyMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { fontPicker.launch(arrayOf("*/*")) },
                                enabled = !isImportingFont
                            ) {
                                if (isImportingFont) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp), strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (subtitleFontName == null) "Upload" else "Change")
                            }
                        }
                        if (subtitleFontName != null) {
                            TextButton(onClick = {
                                SubtitleFileSupport.removeStoredFont(context)
                                subtitleTypeface = null
                                subtitleFontName = null
                                fontImportError = null
                            }) { Text("Remove custom font") }
                        }
                        fontImportError?.let { error ->
                            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    TextButton(onClick = {
                        subtitleTextColor = DEFAULT_SUBTITLE_TEXT_COLOR
                        subtitleBackgroundColor = DEFAULT_SUBTITLE_BACKGROUND_COLOR
                        subtitleSizeSp = DEFAULT_SUBTITLE_SIZE_SP
                        SubtitleFileSupport.removeStoredFont(context)
                        subtitleTypeface = null
                        subtitleFontName = null
                        fontImportError = null
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset appearance")
                    }
                }

            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun applySubtitleAppearance(
    playerView: PlayerView,
    textColor: Int,
    backgroundColor: Int,
    sizeSp: Float,
    typeface: Typeface?
) {
    playerView.subtitleView?.apply {
        // Ignore styling embedded in SRT/ASS/TTML cues so the user's settings are consistent.
        setApplyEmbeddedStyles(false)
        setApplyEmbeddedFontSizes(false)
        setStyle(
            CaptionStyleCompat(
                textColor,
                backgroundColor,
                AndroidColor.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                if (textColor == AndroidColor.BLACK) AndroidColor.WHITE else AndroidColor.BLACK,
                typeface
            )
        )
        setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp.coerceIn(16f, 36f))
        setBottomPaddingFraction(0.08f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleColorSelector(
    title: String,
    selectedColor: Int,
    options: List<SubtitleColorOption>,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val selected = selectedColor == option.color
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(option.color) }
                        .padding(3.dp)
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(option.color))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) OwlyAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            val checkTint = if (
                                option.color == AndroidColor.WHITE || option.color == AndroidColor.TRANSPARENT
                            ) Color.Black else Color.White
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = checkTint,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(option.label, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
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
