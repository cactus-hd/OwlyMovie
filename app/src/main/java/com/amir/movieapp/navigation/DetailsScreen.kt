package com.amir.movieapp.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.models.Episode
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.Season
import com.amir.movieapp.models.Source
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel
import androidx.compose.material3.OutlinedButton
import com.amir.movieapp.downloads.OwlyDownloadManager
import androidx.media3.common.util.UnstableApi

private data class PendingDownloadSelection(
    val title: String,
    val source: Source,
    val posterUrl: String
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DetailsScreen(
    navController: NavController,
    type: String,
    id: Int,
    movieViewModel: MovieViewModel
) {
    val context = LocalContext.current
    val state = movieViewModel.state
    val isSeries = type == "serie"
    val currentMovie = remember(state.movies, state.favoriteMovies, state.searchResults, id, type) {
        state.movies.firstOrNull { it.id == id && it.type == type }
            ?: state.favoriteMovies.firstOrNull { it.id == id && it.type == type }
            ?: state.searchResults.firstOrNull { it.id == id && it.type == type }?.toMovie()
            ?: Movie(id = id, title = "Title unavailable", type = type)
    }
    val isFavorite = movieViewModel.isFavorite(id, type)
    val movieSources = remember(currentMovie.sources) { currentMovie.sources.filter { it.url.orEmpty().isNotBlank() } }
    val firstPlayableEpisode = remember(state.seasons) {
        state.seasons.asSequence().flatMap { it.episodes.asSequence() }
            .firstOrNull { episode -> episode.sources.any { it.url.orEmpty().isNotBlank() } }
    }
    val primarySources = if (isSeries) firstPlayableEpisode?.sources.orEmpty().filter { it.url.orEmpty().isNotBlank() } else movieSources
    val primaryPlayTitle = if (isSeries) firstPlayableEpisode?.title ?: currentMovie.title else currentMovie.title

    var overviewExpanded by remember(id) { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var pendingSources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var pendingTitle by remember { mutableStateOf("") }

    var showDownloadQualityDialog by remember { mutableStateOf(false) }
    var downloadPendingSources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var downloadPendingTitle by remember { mutableStateOf("") }
    var downloadPendingPoster by remember { mutableStateOf("") }
    var pendingDownloadPermission by remember { mutableStateOf<PendingDownloadSelection?>(null) }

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
        movieViewModel.loadFavorites(context)
        movieViewModel.loadMovieDetails(id, isSeries)
    }

    fun playSources(title: String, sources: List<Source>) {
        val valid = sources.filter { it.url.orEmpty().isNotBlank() }
        when (valid.size) {
            0 -> Unit
            1 -> navigateToPlayer(navController, title, valid.first(), valid)
            else -> {
                pendingTitle = title
                pendingSources = valid
                showQualityDialog = true
            }
        }
    }

    fun downloadSources(title: String, sources: List<Source>, posterUrl: String = currentMovie.image) {
        val valid = sources.filter { source ->
            val url = source.url.orEmpty().trim()
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }
        if (valid.isNotEmpty()) {
            downloadPendingTitle = title
            downloadPendingSources = valid.distinctBy { it.url.orEmpty().trim() }
            downloadPendingPoster = posterUrl
            showDownloadQualityDialog = true
        }
    }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "detail_hero") {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 16 }) {
                    DetailHero(
                        movie = currentMovie,
                        isSeries = isSeries,
                        isFavorite = isFavorite,
                        playEnabled = primarySources.isNotEmpty(),
                        onBack = { navController.popBackStack() },
                        onFavorite = { movieViewModel.toggleFavorite(context, currentMovie) },
                        onPlay = { playSources(primaryPlayTitle, primarySources) },
                        onDownload = { downloadSources(primaryPlayTitle, primarySources, currentMovie.cover.ifBlank { currentMovie.image }) }
                    )
                }
            }

            item(key = "quick_facts") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (currentMovie.imdb > 0.0 && currentMovie.imdb < 10.0) {
                            QuickFact(icon = Icons.Rounded.Star, value = String.format("%.1f / 10", currentMovie.imdb), label = "IMDb", accent = true, modifier = Modifier.weight(1f))
                        }
                        if (currentMovie.year > 0) {
                            QuickFact(icon = Icons.Rounded.DateRange, value = currentMovie.year.toString(), label = "Release", modifier = Modifier.weight(1f))
                        }
                        currentMovie.duration?.takeIf { it.isNotBlank() }?.let {
                            QuickFact(icon = Icons.Rounded.Schedule, value = it, label = "Duration", modifier = Modifier.weight(1f))
                        }
                    }

                    if (currentMovie.genres.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("Genres", style = MaterialTheme.typography.titleSmall, color = OwlyInk)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(currentMovie.genres.take(6), key = { it.id }) { genre ->
                                    Surface(color = OwlySurfaceSoft, shape = RoundedCornerShape(9.dp)) {
                                        Text(genre.title, color = OwlyMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp))
                                    }
                                }
                                if (currentMovie.genres.size > 6) {
                                    item {
                                        Surface(color = OwlyAccentSoft, shape = RoundedCornerShape(9.dp)) {
                                            Text("+${currentMovie.genres.size - 6}", color = OwlyAccent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (currentMovie.description.isNotBlank()) {
                item(key = "overview") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text("Overview", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text(
                            currentMovie.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OwlyMuted,
                            maxLines = if (overviewExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentMovie.description.length > 220) {
                            TextButton(onClick = { overviewExpanded = !overviewExpanded }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (overviewExpanded) "Read less" else "Read full overview", color = OwlyAccent, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (currentMovie.country.isNotEmpty()) {
                item(key = "countries") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Country", style = MaterialTheme.typography.titleSmall, color = OwlyInk)
                        Text(currentMovie.country.take(3).joinToString(" · ") { it.title }, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
                    }
                }
            }

            if (isSeries) {
                item(key = "episodes_heading") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Episodes", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                            Text("Pick up where the story continues", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                        }
                        if (state.seasons.isNotEmpty()) {
                            Text("${state.seasons.size} seasons", style = MaterialTheme.typography.labelMedium, color = OwlyMuted)
                        }
                    }
                }
                when {
                    state.isDetailsLoading -> item(key = "seasons_loading") {
                        Box(Modifier.fillMaxWidth().padding(34.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.3.dp)
                        }
                    }
                    state.seasons.isNotEmpty() -> item(key = "seasons") {
                        SeasonsSection(
                            seasons = state.seasons,
                            onEpisodePlayClick = { episodeTitle, sources -> playSources(episodeTitle, sources) },
                            onEpisodeDownloadClick = { episodeTitle, sources, poster -> downloadSources(episodeTitle, sources, poster) }
                        )
                    }
                    else -> item(key = "no_seasons") {
                        Text(
                            state.detailsError ?: "No episodes are available for this series yet.",
                            color = OwlyMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }
                }
            }
        }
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
                                navigateToPlayer(navController, "$pendingTitle (${source.quality.orEmpty()})", source, pendingSources)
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
                    Text(
                        "Choose a source to save for offline viewing.",
                        color = OwlyMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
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
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
}

@Composable
private fun DetailHero(
    movie: Movie,
    isSeries: Boolean,
    isFavorite: Boolean,
    playEnabled: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    Box(Modifier.fillMaxWidth().height(470.dp).background(Color(0xFF11151D))) {
        AsyncImage(
            model = movie.cover.ifEmpty { movie.image },
            contentDescription = movie.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.46f),
                    0.30f to Color.Black.copy(alpha = 0.12f),
                    0.58f to Color.Black.copy(alpha = 0.28f),
                    1f to Color.Black.copy(alpha = 0.94f)
                )
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerTopAction(icon = Icons.AutoMirrored.Rounded.ArrowBack, description = "Back", onClick = onBack)
            PlayerTopAction(icon = Icons.Rounded.Favorite, description = if (isFavorite) "Remove from My List" else "Add to My List", onClick = onFavorite, tint = if (isFavorite) OwlyAccent else Color.White)
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 22.dp, vertical = 23.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text(if (isSeries) "OWLY SERIES" else "OWLY MOVIE", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Text(movie.title, color = Color.White, style = MaterialTheme.typography.displayMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (movie.year > 0) Text(movie.year.toString(), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge)
                if (movie.year > 0 && movie.duration != null) Text("·", color = Color.White.copy(alpha = 0.7f))
                movie.duration?.let { Text(it, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge) }
                if (movie.imdb > 0.0 && movie.imdb < 10.0) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = OwlyRating, modifier = Modifier.size(14.dp))
                    Text(String.format("%.1f", movie.imdb), color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPlay,
                    enabled = playEnabled,
                    modifier = Modifier.weight(1.12f).height(54.dp).defaultMinSize(minWidth = 0.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF202226),
                        disabledContainerColor = Color.White.copy(alpha = 0.74f),
                        disabledContentColor = Color(0xFF777D87)
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (!playEnabled) "Unavailable" else if (isSeries) "Play episode" else "Play movie",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onDownload,
                    enabled = playEnabled,
                    modifier = Modifier.weight(1f).height(54.dp).defaultMinSize(minWidth = 0.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Download",
                        fontSize = 13.sp,
                        letterSpacing = (-0.25).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTopAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White
) {
    IconButton(onClick = onClick, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.36f))) {
        Icon(icon, contentDescription = description, tint = tint)
    }
}

@Composable
private fun QuickFact(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = OwlySurface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, OwlySurfaceSoft)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = if (accent) OwlyRating else OwlyMuted, modifier = Modifier.size(17.dp))
            Text(value, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SeasonsSection(
    seasons: List<Season>,
    onEpisodePlayClick: (String, List<Source>) -> Unit,
    onEpisodeDownloadClick: (String, List<Source>, String) -> Unit
) {
    var selectedSeasonIndex by remember(seasons) { mutableIntStateOf(0) }
    val currentSeason = seasons.getOrNull(selectedSeasonIndex)
    Column(modifier = Modifier.fillMaxWidth()) {
        ScrollableTabRow(
            selectedTabIndex = selectedSeasonIndex,
            containerColor = OwlyBackground,
            contentColor = OwlyInk,
            edgePadding = 20.dp,
            divider = {}
        ) {
            seasons.forEachIndexed { index, season ->
                Tab(
                    selected = selectedSeasonIndex == index,
                    onClick = { selectedSeasonIndex = index },
                    text = {
                        Text(
                            season.title.ifBlank { "Season ${index + 1}" },
                            color = if (selectedSeasonIndex == index) OwlyAccent else OwlyMuted,
                            fontWeight = if (selectedSeasonIndex == index) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (currentSeason != null && currentSeason.episodes.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                currentSeason.episodes.forEachIndexed { index, episode ->
                    EpisodeCard(
                        episode = episode,
                        episodeNumber = index + 1,
                        onPlayClick = { onEpisodePlayClick(episode.title, episode.sources) },
                        onDownloadClick = { onEpisodeDownloadClick(episode.title, episode.sources, episode.image) }
                    )
                }
            }
        } else {
            Text("No episodes in this season.", color = OwlyMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp))
        }
    }
}

@Composable
fun EpisodeCard(
    episode: Episode,
    episodeNumber: Int,
    onPlayClick: () -> Unit,
    onDownloadClick: () -> Unit
) {
    val hasStream = episode.sources.any { it.url.orEmpty().isNotBlank() }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = hasStream, onClick = onPlayClick),
        colors = CardDefaults.cardColors(containerColor = OwlySurface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(116.dp, 76.dp).clip(RoundedCornerShape(11.dp)).background(OwlySurfaceSoft), contentAlignment = Alignment.Center) {
                if (episode.image.isNotBlank()) {
                    AsyncImage(episode.image, contentDescription = episode.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.19f)))
                Surface(color = Color.Black.copy(alpha = 0.55f), shape = CircleShape, modifier = Modifier.size(34.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play episode", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("EPISODE $episodeNumber", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(episode.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                episode.duration?.takeIf { it.isNotBlank() }?.let { Text(it, color = OwlyMuted, style = MaterialTheme.typography.labelSmall) }
                if (!hasStream) Text("Unavailable", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
            }
            if (hasStream) {
                IconButton(onClick = onPlayClick) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play episode", tint = OwlyAccent)
                }
                IconButton(onClick = onDownloadClick) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download episode", tint = OwlyMuted)
                }
            }
        }
    }
}

private fun navigateToPlayer(navController: NavController, title: String, source: Source, sources: List<Source> = listOf(source)) {
    val streamUrl = source.url.orEmpty().trim()
    if (streamUrl.isBlank()) return
    val validSources = sources.filter { it.url.orEmpty().isNotBlank() }
    val sourcesJson = org.json.JSONArray().apply {
        validSources.forEach { item ->
            put(org.json.JSONObject().apply {
                put("id", item.id)
                put("quality", item.quality.orEmpty())
                put("type", item.type.orEmpty())
                put("url", item.url.orEmpty())
            })
        }
    }.toString()
    navController.currentBackStackEntry?.savedStateHandle?.apply {
        set("owly_player_title", title)
        set("owly_player_url", streamUrl)
        set("owly_player_sources", sourcesJson)
        set("owly_player_offline", false)
    }
    navController.navigate("Player screen")
}
