package com.amir.movieapp.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.amir.movieapp.ui.theme.OwlyDark
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    val playableMovieSources = remember(currentMovie.sources) {
        currentMovie.sources.filter { it.url.isNotBlank() }
    }
    val firstPlayableEpisode = remember(state.seasons) {
        state.seasons.asSequence()
            .flatMap { it.episodes.asSequence() }
            .firstOrNull { episode -> episode.sources.any { it.url.isNotBlank() } }
    }
    val heroPlaySources = if (isSeries) {
        firstPlayableEpisode?.sources.orEmpty().filter { it.url.isNotBlank() }
    } else {
        playableMovieSources
    }
    val heroPlayTitle = if (isSeries) firstPlayableEpisode?.title ?: currentMovie.title else currentMovie.title

    var showOverview by remember(id) { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var pendingSources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var pendingTitle by remember { mutableStateOf("") }

    LaunchedEffect(id, type) {
        movieViewModel.loadFavorites(context)
        movieViewModel.loadMovieDetails(id = id, isSeries = isSeries)
    }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 34.dp)
        ) {
            item(key = "hero") {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 18 }) {
                    DetailHero(
                        movie = currentMovie,
                        isFavorite = isFavorite,
                        onBack = { navController.popBackStack() },
                        onFavorite = { movieViewModel.toggleFavorite(context, currentMovie) },
                        onPlay = {
                            when (heroPlaySources.size) {
                                1 -> navigateToPlayer(navController, heroPlayTitle, heroPlaySources.first())
                                in 2..Int.MAX_VALUE -> {
                                    pendingTitle = heroPlayTitle
                                    pendingSources = heroPlaySources
                                    showQualityDialog = true
                                }
                            }
                        },
                        playEnabled = heroPlaySources.isNotEmpty(),
                        isSeries = isSeries
                    )
                }
            }

            item(key = "metadata") {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically(initialOffsetY = { it / 8 })) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 21.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentMovie.imdb > 0.0) {
                                InfoPill {
                                    Icon(Icons.Filled.Star, contentDescription = null, tint = OwlyRating, modifier = Modifier.size(15.dp))
                                    Text(String.format("%.1f IMDb", currentMovie.imdb), color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            if (currentMovie.year > 0) InfoPill { Text(currentMovie.year.toString(), color = OwlyInk, style = MaterialTheme.typography.labelLarge) }
                            currentMovie.duration?.takeIf { it.isNotBlank() }?.let { duration ->
                                InfoPill {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(14.dp))
                                    Text(duration, color = OwlyInk, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        if (currentMovie.genres.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                currentMovie.genres.forEach { genre ->
                                    Box(
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(OwlySurface).padding(horizontal = 11.dp, vertical = 7.dp)
                                    ) {
                                        Text(genre.title, color = OwlyMuted, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        if (currentMovie.description.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Storyline", style = MaterialTheme.typography.titleLarge, color = OwlyInk)
                                Text(
                                    text = currentMovie.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OwlyMuted,
                                    maxLines = if (showOverview) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentMovie.description.length > 180) {
                                    Text(
                                        if (showOverview) "Show less" else "Read more",
                                        color = OwlyAccent,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.clickable { showOverview = !showOverview }
                                    )
                                }
                            }
                        }

                        if (isSeries) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Episodes", style = MaterialTheme.typography.headlineSmall, color = OwlyInk, modifier = Modifier.weight(1f))
                                if (state.seasons.isNotEmpty()) {
                                    Text("${state.seasons.size} seasons", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                                }
                            }
                        }
                    }
                }
            }

            if (isSeries) {
                when {
                    state.isDetailsLoading -> {
                        item(key = "seasons_loading") {
                            Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
                            }
                        }
                    }
                    state.seasons.isNotEmpty() -> {
                        item(key = "seasons") {
                            SeasonsSection(
                                seasons = state.seasons,
                                onEpisodePlayClick = { episodeTitle, sources ->
                                    val availableSources = sources.filter { it.url.isNotBlank() }
                                    when (availableSources.size) {
                                        0 -> Unit
                                        1 -> navigateToPlayer(navController, episodeTitle, availableSources.first())
                                        else -> {
                                            pendingTitle = episodeTitle
                                            pendingSources = availableSources
                                            showQualityDialog = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                    else -> {
                        item(key = "no_seasons") {
                            Text(
                                state.detailsError ?: "No episodes are available for this series yet.",
                                color = OwlyMuted,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Choose streaming quality", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pendingSources.filter { it.url.isNotBlank() }.forEach { source ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showQualityDialog = false
                                navigateToPlayer(navController, "$pendingTitle (${source.quality})", source)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = OwlySurfaceSoft
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(source.quality.ifBlank { "Standard" }, color = OwlyInk, style = MaterialTheme.typography.titleSmall)
                                    Text(source.type.uppercase(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                                }
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = OwlyAccent)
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
}

@Composable
private fun DetailHero(
    movie: Movie,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    playEnabled: Boolean,
    isSeries: Boolean
) {
    Box(
        modifier = Modifier.fillMaxWidth().height(510.dp).background(OwlyDark)
    ) {
        AsyncImage(
            model = movie.cover.ifEmpty { movie.image },
            contentDescription = movie.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.45f),
                    0.30f to Color.Black.copy(alpha = 0.04f),
                    0.57f to Color.Black.copy(alpha = 0.30f),
                    1f to Color.Black.copy(alpha = 0.94f)
                )
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            IconButton(onClick = onFavorite, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove from watchlist" else "Add to watchlist",
                    tint = if (isFavorite) OwlyAccent else Color.White
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 22.dp, vertical = 25.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text(
                if (isSeries) "OWLY SERIES" else "OWLY ORIGINALS & PICKS",
                color = Color.White.copy(alpha = 0.78f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                movie.title,
                color = Color.White,
                style = MaterialTheme.typography.displayMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (movie.year > 0) Text(movie.year.toString(), color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelLarge)
                if (movie.year > 0 && movie.duration != null) Text("·", color = Color.White.copy(alpha = 0.7f))
                movie.duration?.let { Text(it, color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelLarge) }
                if (movie.imdb > 0.0) {
                    Text("·", color = Color.White.copy(alpha = 0.7f))
                    Icon(Icons.Filled.Star, contentDescription = null, tint = OwlyRating, modifier = Modifier.size(14.dp))
                    Text(String.format("%.1f", movie.imdb), color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
            Button(
                onClick = onPlay,
                enabled = playEnabled,
                modifier = Modifier.fillMaxWidth().height(54.dp).padding(top = 2.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = OwlyInk,
                    disabledContainerColor = Color.White.copy(alpha = 0.75f),
                    disabledContentColor = OwlyMuted
                )
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        !playEnabled -> "Playback unavailable"
                        isSeries -> "Play first episode"
                        else -> "Play movie"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InfoPill(content: @Composable () -> Unit) {
    Surface(color = OwlySurface, shape = RoundedCornerShape(10.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { content() }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SeasonsSection(
    seasons: List<Season>,
    onEpisodePlayClick: (String, List<Source>) -> Unit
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
                            text = season.title.ifBlank { "Season ${index + 1}" },
                            color = if (selectedSeasonIndex == index) OwlyAccent else OwlyMuted,
                            fontWeight = if (selectedSeasonIndex == index) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (currentSeason != null && currentSeason.episodes.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                currentSeason.episodes.forEachIndexed { index, episode ->
                    EpisodeCard(
                        episode = episode,
                        episodeNumber = index + 1,
                        onPlayClick = { onEpisodePlayClick(episode.title, episode.sources) }
                    )
                }
            }
        } else {
            Text(
                "No episodes in this season.",
                color = OwlyMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp)
            )
        }
    }
}

@Composable
fun EpisodeCard(episode: Episode, episodeNumber: Int, onPlayClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = episode.sources.any { it.url.isNotBlank() }, onClick = onPlayClick),
        colors = CardDefaults.cardColors(containerColor = OwlySurface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(116.dp, 76.dp).clip(RoundedCornerShape(11.dp)).background(OwlySurfaceSoft),
                contentAlignment = Alignment.Center
            ) {
                if (episode.image.isNotBlank()) {
                    AsyncImage(
                        model = episode.image,
                        contentDescription = episode.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.16f)))
                Surface(color = Color.Black.copy(alpha = 0.56f), shape = CircleShape, modifier = Modifier.size(35.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play episode", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("EPISODE $episodeNumber", color = OwlyAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(episode.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                episode.duration?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                }
                if (episode.sources.isEmpty()) {
                    Text("Unavailable", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (episode.sources.isNotEmpty()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = OwlyAccent, modifier = Modifier.padding(horizontal = 5.dp))
            }
        }
    }
}

private fun navigateToPlayer(navController: NavController, title: String, source: Source) {
    val streamUrl = source.url.trim()
    if (streamUrl.isBlank()) return

    // Keep the original URL intact. Stream URLs frequently contain signed query
    // parameters (&, =, %, #) and should not be transported inside a route string.
    navController.currentBackStackEntry?.savedStateHandle?.apply {
        set("owly_player_title", title)
        set("owly_player_url", streamUrl)
    }
    navController.navigate("Player screen")
}
