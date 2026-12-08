package com.amir.movieapp.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.models.Movie
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(navController: NavController, movieViewModel: MovieViewModel) {
    val context = LocalContext.current
    val saved = movieViewModel.state.watchlistMovies
    val movies = saved.filter { it.type == "movie" }
    val series = saved.filter { it.type == "serie" }

    LaunchedEffect(Unit) { movieViewModel.loadWatchlist(context) }

    Scaffold(
        containerColor = OwlyBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Watchlist", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text("Titles you plan to watch", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = OwlyInk)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OwlyBackground)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            item(key = "watchlist_movies") {
                WatchlistSection(
                    title = "Movies",
                    subtitle = "Films saved for later",
                    icon = { Icon(Icons.Rounded.Movie, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(19.dp)) },
                    movies = movies,
                    emptyMessage = "Movies you save will appear here",
                    onOpen = { movie -> openDetails(navController, movie.type, movie.id) },
                    onRemove = { movieViewModel.toggleWatchlist(context, it) }
                )
            }
            item(key = "watchlist_series") {
                WatchlistSection(
                    title = "TV Series",
                    subtitle = "Series queued for your next binge",
                    icon = { Icon(Icons.Rounded.Tv, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(19.dp)) },
                    movies = series,
                    emptyMessage = "Series you save will appear here",
                    onOpen = { movie -> openDetails(navController, movie.type, movie.id) },
                    onRemove = { movieViewModel.toggleWatchlist(context, it) }
                )
            }
        }
    }
}

@Composable
private fun WatchlistSection(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    movies: List<Movie>,
    emptyMessage: String,
    onOpen: (Movie) -> Unit,
    onRemove: (Movie) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = OwlyAccentSoft, shape = RoundedCornerShape(11.dp), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) { icon() }
            }
            Column(modifier = Modifier.weight(1f).padding(start = 11.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OwlyInk, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
            }
            Text(movies.size.toString(), style = MaterialTheme.typography.labelLarge, color = OwlyMuted)
        }

        if (movies.isEmpty()) {
            Surface(
                color = OwlySurface,
                shape = RoundedCornerShape(15.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(20.dp))
                    Text(emptyMessage, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                items(movies, key = { "${it.type}_${it.id}" }) { movie ->
                    WatchlistPoster(movie = movie, onOpen = { onOpen(movie) }, onRemove = { onRemove(movie) })
                }
            }
        }
    }
}

@Composable
private fun WatchlistPoster(movie: Movie, onOpen: () -> Unit, onRemove: () -> Unit) {
    Column(
        modifier = Modifier.width(132.dp).clickable(onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp)).background(OwlySurfaceSoft)
        ) {
            AsyncImage(
                model = movie.image.ifBlank { movie.cover },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(33.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = "Remove from Watchlist", tint = OwlyAccent, modifier = Modifier.size(18.dp))
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                color = Color.Black.copy(alpha = 0.64f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    if (movie.type == "serie") "SERIES" else "MOVIE",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }
        Text(movie.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (movie.imdb > 0.0) Text("IMDb ${String.format("%.1f", movie.imdb)}", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
            if (movie.year > 0) Text(movie.year.toString(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
