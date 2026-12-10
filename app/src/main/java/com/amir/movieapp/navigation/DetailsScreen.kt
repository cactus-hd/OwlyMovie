package com.amir.movieapp.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.LinearProgressIndicator
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.downloads.OwlyDownloadManager
import com.amir.movieapp.models.Episode
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.Season
import com.amir.movieapp.models.Source
import com.amir.movieapp.utils.EpisodeProgress
import com.amir.movieapp.utils.EpisodeReminderManager
import com.amir.movieapp.utils.EpisodeTrackerManager
import com.amir.movieapp.utils.EpisodeTrackerRules
import com.amir.movieapp.utils.CustomCollectionManager
import com.amir.movieapp.utils.CustomCollection
import com.amir.movieapp.utils.EpisodeTrackingLaunch
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel

private data class PendingDownloadSelection(
    val title: String,
    val source: Source,
    val posterUrl: String
)

private data class LocatedEpisode(
    val seasonIndex: Int,
    val episodeIndex: Int,
    val season: Season,
    val episode: Episode
)

private data class EpisodeQueueItem(
    val tracking: EpisodeTrackingLaunch,
    val episode: Episode,
    val progress: EpisodeProgress?
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DetailsScreen(
    navController: NavController,
    type: String,
    id: Int,
    movieViewModel: MovieViewModel,
    fallbackTitle: String = "",
    fallbackPoster: String = ""
) {
    val context = LocalContext.current
    val state = movieViewModel.state
    val isSeries = type == "serie"
    val currentMovie = remember(state.movies, state.resolvedMovies, state.watchlistMovies, state.searchResults, state.recommendationPool, id, type, fallbackTitle, fallbackPoster) {
        state.movies.firstOrNull { it.id == id && it.type == type }
            ?: state.resolvedMovies.firstOrNull { it.id == id && it.type == type }
            ?: state.watchlistMovies.firstOrNull { it.id == id && it.type == type }
            ?: state.searchResults.firstOrNull { it.id == id && it.type == type }?.toMovie()
            ?: state.recommendationPool.firstOrNull { it.id == id && it.type == type }
            ?: Movie(
                id = id,
                title = fallbackTitle.ifBlank { "Title unavailable" },
                type = type,
                image = fallbackPoster,
                cover = fallbackPoster
            )
    }
    val isInWatchlist = movieViewModel.isInWatchlist(id, type)
    val movieSources = remember(currentMovie.sources) {
        currentMovie.sources.orEmpty().filter {
            val url = it.url.orEmpty().trim()
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }
    }
    val primaryEpisodeLocation = remember(
        id, isSeries, currentMovie.title, currentMovie.cover, currentMovie.image, state.seasons, state.episodeProgress
    ) {
        if (!isSeries) {
            null
        } else {
            val locations = state.seasons.flatMapIndexed { seasonIndex, season ->
                season.episodes.mapIndexed { episodeIndex, episode ->
                    LocatedEpisode(seasonIndex, episodeIndex, season, episode)
                }
            }
            fun trackingFor(location: LocatedEpisode): EpisodeTrackingLaunch = EpisodeTrackerManager.trackingFor(
                seriesId = id,
                seriesTitle = currentMovie.title,
                seriesPoster = currentMovie.cover.ifBlank { currentMovie.image },
                season = location.season,
                seasonNumber = location.seasonIndex + 1,
                episode = location.episode,
                episodeNumber = location.episodeIndex + 1
            )
            val selectedIndex = EpisodeTrackerRules.chooseNextEpisodeIndex(
                playable = locations.map { location -> location.episode.sources.orEmpty().any { source ->
                    val url = source.url.orEmpty().trim()
                    url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
                } },
                watched = locations.map { location -> state.episodeProgress[trackingFor(location).progressKey]?.watched == true },
                positionsMs = locations.map { location -> state.episodeProgress[trackingFor(location).progressKey]?.positionMs ?: 0L },
                updatedAtMs = locations.map { location -> state.episodeProgress[trackingFor(location).progressKey]?.updatedAt ?: 0L },
                allowReplay = true
            )
            selectedIndex?.let(locations::getOrNull)
        }
    }
    val firstPlayableEpisode = primaryEpisodeLocation?.episode
    val primaryEpisodeTracking = remember(id, currentMovie.title, currentMovie.cover, currentMovie.image, primaryEpisodeLocation) {
        primaryEpisodeLocation?.let { located ->
            EpisodeTrackerManager.trackingFor(
                seriesId = id,
                seriesTitle = currentMovie.title,
                seriesPoster = currentMovie.cover.ifBlank { currentMovie.image },
                season = located.season,
                seasonNumber = located.seasonIndex + 1,
                episode = located.episode,
                episodeNumber = located.episodeIndex + 1
            )
        }
    }
    val primarySources = if (isSeries) {
        firstPlayableEpisode?.sources.orEmpty().filter { source ->
            val url = source.url.orEmpty().trim()
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }
    } else movieSources
    val primaryPlayTitle = if (isSeries) firstPlayableEpisode?.title ?: currentMovie.title else currentMovie.title
    val detailMeta = if (isSeries && state.seasons.isNotEmpty()) {
        val episodeCount = state.seasons.sumOf { it.episodes.size }
        "${state.seasons.size} Seasons · $episodeCount Episodes"
    } else {
        currentMovie.genres.take(2).joinToString(" · ") { it.title }.ifBlank { if (isSeries) "TV Series" else "Feature Film" }
    }

    var selectedTab by rememberSaveable(id, type, "detail-tabs-v2") { mutableIntStateOf(0) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var pendingSources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var pendingTitle by remember { mutableStateOf("") }
    var pendingEpisodeTracking by remember { mutableStateOf<EpisodeTrackingLaunch?>(null) }
    var showDownloadQualityDialog by remember { mutableStateOf(false) }
    var downloadPendingSources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var downloadPendingTitle by remember { mutableStateOf("") }
    var downloadPendingPoster by remember { mutableStateOf("") }
    var pendingDownloadPermission by remember { mutableStateOf<PendingDownloadSelection?>(null) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showShareCardDialog by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var collectionName by remember { mutableStateOf("") }
    var collectionNameError by remember { mutableStateOf<String?>(null) }
    var collections by remember(id, type) { mutableStateOf(emptyList<CustomCollection>()) }
    var episodeRemindersEnabled by rememberSaveable(id, type) {
        mutableStateOf(EpisodeReminderManager.isFollowing(context, id))
    }

    fun refreshCollections() {
        collections = CustomCollectionManager.getCollections(context)
    }

    val startDownloadNow: (PendingDownloadSelection) -> Unit = { selection ->
        runCatching {
            OwlyDownloadManager.startDownload(
                context = context,
                title = selection.title,
                source = selection.source,
                posterUrl = selection.posterUrl
            )
        }.onSuccess {
            android.widget.Toast.makeText(context, "Download added to Owly", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
            android.widget.Toast.makeText(
                context,
                error.message ?: "Could not start download",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val selection = pendingDownloadPermission
        pendingDownloadPermission = null
        if (!granted) {
            android.widget.Toast.makeText(
                context,
                "Notification permission is off. The download can continue, but progress notifications may be hidden.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
        selection?.let(startDownloadNow)
    }

    val episodeReminderPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            episodeRemindersEnabled = EpisodeReminderManager.follow(
                context, id, currentMovie.title,
                currentMovie.cover.ifBlank { currentMovie.image }, state.seasons
            )
            if (!episodeRemindersEnabled) {
                android.widget.Toast.makeText(context, "Could not enable reminders. Check OWLY notification settings and try again.", android.widget.Toast.LENGTH_LONG).show()
            }
        } else {
            android.widget.Toast.makeText(context, "Notification permission is required for new episode reminders.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun toggleEpisodeReminders() {
        if (episodeRemindersEnabled) {
            EpisodeReminderManager.unfollow(context, id)
            episodeRemindersEnabled = false
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            episodeReminderPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            episodeRemindersEnabled = EpisodeReminderManager.follow(
                context, id, currentMovie.title,
                currentMovie.cover.ifBlank { currentMovie.image }, state.seasons
            )
            if (!episodeRemindersEnabled) {
                android.widget.Toast.makeText(context, "Could not enable reminders. Check OWLY notification settings and try again.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestDownload(selection: PendingDownloadSelection) {
        val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) {
            pendingDownloadPermission = selection
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startDownloadNow(selection)
        }
    }

    LaunchedEffect(id, type) {
        // Reconcile the saved reminder subscription on every series route entry. Saved
        // Compose state can survive process recreation, while notification settings or
        // the user's subscription may have changed outside this screen.
        episodeRemindersEnabled = EpisodeReminderManager.isFollowing(context, id)
        movieViewModel.loadWatchlist(context)
        movieViewModel.loadMovieDetails(id, isSeries)
        refreshCollections()
    }

    LaunchedEffect(id, isSeries, state.seasons) {
        if (isSeries && state.seasons.isNotEmpty()) {
            movieViewModel.refreshEpisodeProgress(context, id)
        }
    }

    fun playSources(
        title: String,
        sources: List<Source>,
        episodeTracking: EpisodeTrackingLaunch? = null
    ) {
        val valid = sources.orEmpty().filter {
            val url = it.url.orEmpty().trim()
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }
        when (valid.size) {
            0 -> Unit
            1 -> {
                movieViewModel.recordLastWatched(context, currentMovie)
                navigateToPlayer(navController, title, valid.first(), valid, episodeTracking)
            }
            else -> {
                pendingTitle = title
                pendingSources = valid
                pendingEpisodeTracking = episodeTracking
                showQualityDialog = true
            }
        }
    }

    fun downloadSources(title: String, sources: List<Source>, posterUrl: String = currentMovie.image.orEmpty()) {
        val valid = sources.orEmpty().filter { source ->
            val url = source.url.orEmpty().trim()
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }.distinctBy { it.url.orEmpty().trim() }
        if (valid.isNotEmpty()) {
            downloadPendingTitle = title
            downloadPendingSources = valid
            downloadPendingPoster = posterUrl
            showDownloadQualityDialog = true
        }
    }

    val suggestedMovies = remember(state.movies, currentMovie.id, currentMovie.type, currentMovie.genres) {
        val sameType = state.movies.filter { it.id != currentMovie.id && it.type == currentMovie.type }
        val genreIds = currentMovie.genres.orEmpty().mapTo(mutableSetOf()) { it.id }
        val matching = if (genreIds.isEmpty()) emptyList() else sameType.filter { movie ->
            movie.genres.orEmpty().any { it.id in genreIds }
        }
        (matching + sameType.filterNot { it in matching }).distinctBy { it.id }.take(12)
    }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "detail_hero") {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 18 }) {
                    DetailHero(
                        movie = currentMovie,
                        isInWatchlist = isInWatchlist,
                        detailMeta = detailMeta,
                        playEnabled = primarySources.isNotEmpty(),
                        onBack = { navController.popBackStack() },
                        onWatchlist = { movieViewModel.toggleWatchlist(context, currentMovie) },
                        onCollections = { refreshCollections(); showCollectionDialog = true },
                        onShare = { showShareCardDialog = true },
                        onPlay = { playSources(primaryPlayTitle, primarySources, primaryEpisodeTracking) },
                        onDownload = {
                            downloadSources(primaryPlayTitle, primarySources, currentMovie.cover.ifBlank { currentMovie.image })
                        }
                    )
                }
            }

            item(key = "detail_tabs") {
                val tabTitles = if (isSeries) listOf("Episodes", "Suggested", "About") else listOf("Watch", "Suggested", "About")
                // Three fixed-width tabs keep every label on a single line on compact
                // phones. A scrollable Material tab can still allocate too little width
                // to a long label and wrap it, which breaks this detail layout.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OwlyBackground)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabTitles.forEachIndexed { index, title ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .selectable(
                                        selected = selectedTab == index,
                                        role = Role.Tab,
                                        onClick = { selectedTab = index }
                                    )
                                    .padding(horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        title,
                                        color = if (selectedTab == index) OwlyAccent else OwlyMuted,
                                        fontWeight = if (selectedTab == index) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 11.sp,
                                        letterSpacing = (-0.15).sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(if (selectedTab == index) OwlyAccent else Color.Transparent)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(OwlyMuted.copy(alpha = 0.18f))
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    if (isSeries) {
                        when {
                            state.isDetailsLoading -> item(key = "episodes_loading") {
                                Box(Modifier.fillMaxWidth().padding(42.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
                                }
                            }
                            state.seasons.isNotEmpty() -> item(key = "series_episodes") {
                                SeasonsSection(
                                    seriesId = id,
                                    seriesTitle = currentMovie.title,
                                    seriesPoster = currentMovie.cover.ifBlank { currentMovie.image },
                                    seasons = state.seasons,
                                    progress = state.episodeProgress,
                                    remindersEnabled = episodeRemindersEnabled,
                                    onReminderToggle = ::toggleEpisodeReminders,
                                    onEpisodePlayClick = { tracking, sources ->
                                        playSources(tracking.episodeTitle, sources, tracking)
                                    },
                                    onEpisodeMarked = { tracking, watched ->
                                        movieViewModel.setEpisodeWatched(context, tracking, watched)
                                    },
                                    onEpisodeDownloadClick = { title, sources, poster ->
                                        downloadSources(title, sources, poster.ifBlank { currentMovie.cover.ifBlank { currentMovie.image } })
                                    }
                                )
                            }
                            else -> item(key = "series_empty") {
                                DetailEmptyState(
                                    title = "No episodes available",
                                    message = state.detailsError ?: "Episodes for this series are not available yet."
                                )
                            }
                        }
                    } else {
                        item(key = "movie_sources") {
                            MovieSourcesSection(
                                sources = movieSources,
                                onPlay = { source -> playSources(currentMovie.title, listOf(source)) },
                                onDownload = { source -> downloadSources(currentMovie.title, listOf(source), currentMovie.cover.ifBlank { currentMovie.image }) }
                            )
                        }
                    }
                }
                1 -> {
                    if (suggestedMovies.isEmpty()) {
                        item(key = "suggested_empty") {
                            DetailEmptyState("No suggestions yet", "More titles will appear here as the catalogue loads.")
                        }
                    } else {
                        item(key = "suggested_titles") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(13.dp)
                            ) {
                                items(suggestedMovies, key = { "suggested_${it.type}_${it.id}" }) { movie ->
                                    SuggestedMovieCard(movie) {
                                        openDetails(navController, movie.type, movie.id)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> item(key = "about_content") {
                    AboutSection(movie = currentMovie)
                }
            }
        }
    }

    if (showShareCardDialog) {
        ShareCardDialog(movie = currentMovie, onDismiss = { showShareCardDialog = false })
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Choose quality", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pendingSources.forEach { source ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showQualityDialog = false
                                movieViewModel.recordLastWatched(context, currentMovie)
                                navigateToPlayer(
                                    navController,
                                    "$pendingTitle (${source.quality.orEmpty().ifBlank { "Standard" }})",
                                    source,
                                    pendingSources,
                                    pendingEpisodeTracking
                                )
                                pendingEpisodeTracking = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = OwlySurfaceSoft
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(source.quality.orEmpty().ifBlank { "Standard" }, color = OwlyInk, style = MaterialTheme.typography.titleSmall)
                                    Text(source.type.orEmpty().uppercase(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = OwlyAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showQualityDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }

    if (showDownloadQualityDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadQualityDialog = false },
            title = { Text("Download quality", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose a source to save for offline viewing.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                    downloadPendingSources.forEach { source ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showDownloadQualityDialog = false
                                requestDownload(
                                    PendingDownloadSelection(
                                        title = downloadPendingTitle,
                                        source = source,
                                        posterUrl = downloadPendingPoster
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = OwlySurfaceSoft
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(source.quality.orEmpty().ifBlank { "Auto" }, color = OwlyInk, style = MaterialTheme.typography.titleSmall)
                                    Text(source.type.orEmpty().ifBlank { "Auto-detected format" }.uppercase(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                                }
                                Icon(Icons.Rounded.Download, contentDescription = "Download ${source.quality.orEmpty()}", tint = OwlyAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showDownloadQualityDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }

    if (showCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            title = { Text("Add to collections", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text("Choose the lists this title belongs in.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                    if (collections.isEmpty()) {
                        Text("You haven't created a collection yet.", color = OwlyMuted, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        collections.forEach { collection ->
                            val containsMovie = collection.movies.any { it.id == currentMovie.id && it.type == currentMovie.type }
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val nowAdded = CustomCollectionManager.toggleMovie(context, collection.id, currentMovie)
                                    refreshCollections()
                                    android.widget.Toast.makeText(
                                        context,
                                        if (nowAdded) "Added to ${collection.name}" else "Removed from ${collection.name}",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(13.dp),
                                color = if (containsMovie) OwlyAccentSoft else OwlySurfaceSoft
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(collection.name, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${collection.movies.size} titles", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Icon(
                                        if (containsMovie) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                                        contentDescription = if (containsMovie) "In collection" else "Add to collection",
                                        tint = if (containsMovie) OwlyAccent else OwlyMuted
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        showCollectionDialog = false
                        collectionName = ""
                        collectionNameError = null
                        showCreateCollectionDialog = true
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Create new collection", color = OwlyAccent)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showCollectionDialog = false }) { Text("Done", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }

    if (showCreateCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCollectionDialog = false },
            title = { Text("New collection", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Give this list a name.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                    androidx.compose.material3.OutlinedTextField(
                        value = collectionName,
                        onValueChange = { collectionName = it.take(36); collectionNameError = null },
                        singleLine = true,
                        placeholder = { Text("e.g. Weekend movies", color = OwlyMuted) },
                        isError = collectionNameError != null,
                        supportingText = { collectionNameError?.let { Text(it, color = MaterialTheme.colorScheme.error) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val created = CustomCollectionManager.createCollection(context, collectionName)
                    if (created == null) {
                        collectionNameError = "Enter a unique collection name."
                    } else {
                        CustomCollectionManager.toggleMovie(context, created.id, currentMovie)
                        refreshCollections()
                        showCreateCollectionDialog = false
                        android.widget.Toast.makeText(context, "Added to ${created.name}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
                    Text("Create and add", color = Color.White)
                }
            },
            dismissButton = { TextButton(onClick = { showCreateCollectionDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }
}

@Composable
private fun DetailHero(
    movie: Movie,
    isInWatchlist: Boolean,
    detailMeta: String,
    playEnabled: Boolean,
    onBack: () -> Unit,
    onWatchlist: () -> Unit,
    onCollections: () -> Unit,
    onShare: () -> Unit,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    Box(Modifier.fillMaxWidth().height(438.dp).background(Color(0xFF11151D))) {
        AsyncImage(
            model = movie.cover.orEmpty().ifBlank { movie.image.orEmpty() },
            contentDescription = movie.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.42f),
                    0.34f to Color.Black.copy(alpha = 0.18f),
                    0.62f to Color.Black.copy(alpha = 0.50f),
                    1f to Color.Black.copy(alpha = 0.94f)
                )
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeroIconButton(
                icon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White) },
                onClick = onBack
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                HeroIconButton(
                    icon = { Icon(Icons.Rounded.CollectionsBookmark, contentDescription = "Add to collection", tint = Color.White) },
                    onClick = onCollections
                )
                HeroIconButton(
                    icon = { Icon(Icons.Rounded.Share, contentDescription = "Create share card", tint = Color.White) },
                    onClick = onShare
                )
                HeroIconButton(
                    icon = {
                        Icon(
                            if (isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = if (isInWatchlist) "Remove from Watchlist" else "Add to Watchlist",
                            tint = if (isInWatchlist) OwlyAccent else Color.White
                        )
                    },
                    onClick = onWatchlist
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 25.dp).padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                movie.title,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (movie.description.orEmpty().isNotBlank()) {
                Text(
                    movie.description.orEmpty().trim(),
                    color = Color.White.copy(alpha = 0.80f),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (movie.year > 0) HeroMeta(movie.year.toString(), Icons.Rounded.DateRange)
                movie.duration?.takeIf { it.isNotBlank() }?.let { HeroMeta(it, Icons.Rounded.Schedule) }
                if (movie.imdb > 0.0 && movie.imdb < 10.0) HeroMeta(String.format("%.1f", movie.imdb), Icons.Rounded.Star, OwlyRating)
                HeroMeta(detailMeta, null)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    enabled = playEnabled,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(25.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OwlyAccent,
                        contentColor = Color.White,
                        disabledContainerColor = OwlyAccent.copy(alpha = 0.48f),
                        disabledContentColor = Color.White.copy(alpha = 0.8f)
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (playEnabled) "Play" else "Unavailable", fontWeight = FontWeight.SemiBold)
                }
                IconButton(
                    onClick = onDownload,
                    enabled = playEnabled,
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White)
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = "Download",
                        tint = if (playEnabled) OwlyAccent else OwlyMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroIconButton(icon: @Composable () -> Unit, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f))
    ) { icon() }
}

@Composable
private fun HeroMeta(value: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, tint: Color = Color.White) {
    Row(
        modifier = Modifier.padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(value, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun MovieSourcesSection(
    sources: List<Source>,
    onPlay: (Source) -> Unit,
    onDownload: (Source) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Available streams", style = MaterialTheme.typography.titleLarge, color = OwlyInk)
        Text("Choose a quality to start watching or save it offline.", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
        if (sources.isEmpty()) {
            DetailEmptyState("No playable source", "There are no playable streams for this title right now.")
        } else {
            sources.forEach { source ->
                Surface(
                    color = OwlySurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 15.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(source.quality.orEmpty().ifBlank { "Standard" }, color = OwlyInk, style = MaterialTheme.typography.titleSmall)
                            Text(source.type.orEmpty().ifBlank { "Video" }.uppercase(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onPlay(source) }) { Text("Play", color = OwlyAccent) }
                        IconButton(onClick = { onDownload(source) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download ${source.quality.orEmpty()}", tint = OwlyMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSection(movie: Movie) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        Text("About", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
        if (movie.description.orEmpty().isNotBlank()) {
            Text(movie.description.orEmpty().trim(), style = MaterialTheme.typography.bodyMedium, color = OwlyMuted, lineHeight = 23.sp)
        }
        if (movie.genres.orEmpty().isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Genres", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(movie.genres.orEmpty(), key = { it.id }) { genre ->
                        Surface(color = OwlySurfaceSoft, shape = RoundedCornerShape(9.dp)) {
                            Text(genre.title, color = OwlyMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
        if (movie.country.orEmpty().isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Country", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                Text(movie.country.orEmpty().joinToString(" · ") { it.title }, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (movie.year > 0) DetailFact("Release year", movie.year.toString(), Modifier.weight(1f))
            movie.duration?.takeIf { it.isNotBlank() }?.let { DetailFact("Duration", it, Modifier.weight(1f)) }
            if (movie.imdb > 0.0 && movie.imdb < 10.0) DetailFact("IMDb", String.format("%.1f / 10", movie.imdb), Modifier.weight(1f))
        }
    }
}

@Composable
private fun DetailFact(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = OwlySurface,
        shape = RoundedCornerShape(13.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SuggestedMovieCard(movie: Movie, onClick: () -> Unit) {
    Column(modifier = Modifier.width(132.dp).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AsyncImage(
            model = movie.image.orEmpty().ifBlank { movie.cover.orEmpty() },
            contentDescription = movie.title,
            modifier = Modifier.fillMaxWidth().height(188.dp).clip(RoundedCornerShape(13.dp)).background(OwlySurfaceSoft),
            contentScale = ContentScale.Crop
        )
        Text(movie.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (movie.imdb > 0.0) Text("★ ${String.format("%.1f", movie.imdb)}", color = OwlyRating, style = MaterialTheme.typography.labelSmall)
            if (movie.year > 0) Text(movie.year.toString(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DetailEmptyState(title: String, message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(title, color = OwlyInk, style = MaterialTheme.typography.titleMedium)
        Text(message, color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SeasonsSection(
    seriesId: Int,
    seriesTitle: String,
    seriesPoster: String,
    seasons: List<Season>,
    progress: Map<String, EpisodeProgress>,
    remindersEnabled: Boolean,
    onReminderToggle: () -> Unit,
    onEpisodePlayClick: (EpisodeTrackingLaunch, List<Source>) -> Unit,
    onEpisodeMarked: (EpisodeTrackingLaunch, Boolean) -> Unit,
    onEpisodeDownloadClick: (String, List<Source>, String) -> Unit
) {
    var selectedSeasonIndex by remember(seasons) { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    val currentSeason = seasons.getOrNull(selectedSeasonIndex)
    val allEpisodes = remember(seriesId, seasons, seriesTitle, seriesPoster, progress) {
        seasons.flatMapIndexed { seasonIndex, season ->
            season.episodes.mapIndexed { episodeIndex, episode ->
                val tracking = EpisodeTrackerManager.trackingFor(
                    seriesId = seriesId,
                    seriesTitle = seriesTitle,
                    seriesPoster = seriesPoster,
                    season = season,
                    seasonNumber = seasonIndex + 1,
                    episode = episode,
                    episodeNumber = episodeIndex + 1
                )
                EpisodeQueueItem(tracking, episode, progress[tracking.progressKey])
            }
        }
    }
    val watchedCount = allEpisodes.count { it.progress?.watched == true }
    val nextEpisodeIndex = EpisodeTrackerRules.chooseNextEpisodeIndex(
        playable = allEpisodes.map { item -> item.episode.sources.orEmpty().any { source ->
            source.url.orEmpty().startsWith("http://", true) || source.url.orEmpty().startsWith("https://", true)
        } },
        watched = allEpisodes.map { it.progress?.watched == true },
        positionsMs = allEpisodes.map { it.progress?.positionMs ?: 0L },
        updatedAtMs = allEpisodes.map { it.progress?.updatedAt ?: 0L },
        allowReplay = false
    )
    val nextEpisode = nextEpisodeIndex?.let(allEpisodes::getOrNull)

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 15.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // The tracker summary is derived from actual playback checkpoints, not from
        // which episode card was last tapped.
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            color = OwlySurface,
            shape = RoundedCornerShape(17.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("EPISODE TRACKER", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (allEpisodes.isEmpty()) "No episodes yet" else "$watchedCount of ${allEpisodes.size} episodes watched",
                            color = OwlyInk,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    if (allEpisodes.isNotEmpty()) {
                        Text("${(watchedCount * 100 / allEpisodes.size).coerceIn(0, 100)}%", color = OwlyAccent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                LinearProgressIndicator(
                    progress = { if (allEpisodes.isEmpty()) 0f else (watchedCount.toFloat() / allEpisodes.size).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    color = OwlyAccent,
                    trackColor = OwlySurfaceSoft
                )
                if (nextEpisode != null) {
                    val tracking = nextEpisode.tracking
                    val episode = nextEpisode.episode
                    val saved = nextEpisode.progress
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val canResume = saved != null && !saved.watched && saved.positionMs > 0L
                            Text(if (canResume) "CONTINUE WATCHING" else "UP NEXT", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "S${tracking.seasonNumber} · E${tracking.episodeNumber}  ${episode.title}",
                                color = OwlyInk,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (saved != null && saved.durationMs > 0L) {
                                Text("${(saved.progressFraction * 100).toInt()}% watched", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Button(
                            onClick = { onEpisodePlayClick(tracking, episode.sources.orEmpty()) },
                            enabled = episode.sources.orEmpty().any { it.url.startsWith("http://", true) || it.url.startsWith("https://", true) },
                            colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (saved != null && !saved.watched && saved.positionMs > 0L) "Resume" else "Play", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else if (allEpisodes.isNotEmpty()) {
                    val hasPlayableEpisodes = allEpisodes.any { item -> item.episode.sources.orEmpty().any { source ->
                        source.url.orEmpty().startsWith("http://", true) || source.url.orEmpty().startsWith("https://", true)
                    } }
                    Text(
                        if (hasPlayableEpisodes) "You're all caught up. Every playable episode is marked as watched."
                        else "No playable episode sources are available right now.",
                        color = OwlyMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            color = OwlySurface,
            shape = RoundedCornerShape(15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (remindersEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = if (remindersEnabled) OwlyAccent else OwlyMuted,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("New episode reminders", color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                    Text("Checks the catalogue for newly listed episodes and seasons about every 12 hours", color = OwlyMuted, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                }
                Switch(checked = remindersEnabled, onCheckedChange = { onReminderToggle() })
            }
        }

        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            Surface(
                color = OwlySurfaceSoft,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.clickable { expanded = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(currentSeason?.title?.ifBlank { "Season ${selectedSeasonIndex + 1}" } ?: "Season 1", color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                    Text("⌄", color = OwlyInk, style = MaterialTheme.typography.titleMedium)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                seasons.forEachIndexed { index, season ->
                    DropdownMenuItem(
                        text = { Text(season.title.ifBlank { "Season ${index + 1}" }) },
                        onClick = { selectedSeasonIndex = index; expanded = false }
                    )
                }
            }
        }

        if (currentSeason != null && currentSeason.episodes.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                currentSeason.episodes.forEachIndexed { index, episode ->
                    val tracking = EpisodeTrackerManager.trackingFor(
                        seriesId = seriesId,
                        seriesTitle = seriesTitle,
                        seriesPoster = seriesPoster,
                        season = currentSeason,
                        seasonNumber = selectedSeasonIndex + 1,
                        episode = episode,
                        episodeNumber = index + 1
                    )
                    val savedProgress = progress[tracking.progressKey]
                    val isNext = nextEpisode?.tracking?.progressKey == tracking.progressKey
                    EpisodeCard(
                        episode = episode,
                        episodeNumber = index + 1,
                        progress = savedProgress,
                        isNext = isNext,
                        onPlayClick = { onEpisodePlayClick(tracking, episode.sources.orEmpty()) },
                        onMarkWatched = { onEpisodeMarked(tracking, savedProgress?.watched != true) },
                        onDownloadClick = { onEpisodeDownloadClick(episode.title, episode.sources.orEmpty(), episode.image.orEmpty()) }
                    )
                }
            }
        } else {
            DetailEmptyState("No episodes in this season", "Choose another season or check again later.")
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: Episode,
    episodeNumber: Int,
    progress: EpisodeProgress?,
    isNext: Boolean,
    onPlayClick: () -> Unit,
    onMarkWatched: () -> Unit,
    onDownloadClick: () -> Unit
) {
    val playableSources = episode.sources.orEmpty().filter { source ->
        source.url.orEmpty().startsWith("http://", ignoreCase = true) || source.url.orEmpty().startsWith("https://", ignoreCase = true)
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OwlySurface)
            .clickable(enabled = playableSources.isNotEmpty(), onClick = onPlayClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(116.dp, 76.dp).clip(RoundedCornerShape(10.dp)).background(OwlySurfaceSoft),
            contentAlignment = Alignment.Center
        ) {
            if (episode.image.orEmpty().isNotBlank()) {
                AsyncImage(episode.image.orEmpty(), contentDescription = episode.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("EPISODE $episodeNumber", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                if (isNext && progress?.watched != true) {
                    Text("UP NEXT", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
            Text(episode.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            episode.duration?.takeIf { it.isNotBlank() }?.let { Text(it, color = OwlyMuted, style = MaterialTheme.typography.labelSmall) }
            when {
                progress?.watched == true -> Text("Watched", color = OwlyAccent, style = MaterialTheme.typography.labelSmall)
                progress != null && progress.positionMs > 0L -> {
                    Text("Continue · ${(progress.progressFraction * 100).toInt()}%", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                    if (progress.durationMs > 0L) {
                        LinearProgressIndicator(
                            progress = { progress.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                            color = OwlyAccent,
                            trackColor = OwlySurfaceSoft
                        )
                    }
                }
                playableSources.isEmpty() -> Text("Unavailable", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
            IconButton(onClick = onMarkWatched) {
                Icon(
                    if (progress?.watched == true) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                    contentDescription = if (progress?.watched == true) "Mark as unwatched" else "Mark as watched",
                    tint = if (progress?.watched == true) OwlyAccent else OwlyMuted
                )
            }
            if (playableSources.isNotEmpty()) {
                IconButton(onClick = onDownloadClick) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download episode", tint = OwlyInk)
                }
            }
        }
    }
}

private fun navigateToPlayer(
    navController: NavController,
    title: String,
    source: Source,
    sources: List<Source> = listOf(source),
    episodeTracking: EpisodeTrackingLaunch? = null
) {
    val streamUrl = source.url.orEmpty().trim()
    if (!streamUrl.startsWith("http://", ignoreCase = true) && !streamUrl.startsWith("https://", ignoreCase = true)) return
    val validSources = sources.filter {
        it.url.orEmpty().startsWith("http://", ignoreCase = true) || it.url.orEmpty().startsWith("https://", ignoreCase = true)
    }
    val sourcesJson = org.json.JSONArray().apply {
        validSources.forEach { item ->
            put(org.json.JSONObject().apply {
                put("id", item.id)
                put("quality", item.quality)
                put("type", item.type)
                put("url", item.url)
            })
        }
    }.toString()
    navController.currentBackStackEntry?.savedStateHandle?.apply {
        set("owly_player_title", title)
        set("owly_player_url", streamUrl)
        set("owly_player_sources", sourcesJson)
        set("owly_player_offline", false)
        if (episodeTracking == null) remove<String>("owly_episode_tracking")
        else set("owly_episode_tracking", episodeTracking.toJson())
    }
    navController.navigate("Player screen")
}
