package com.amir.movieapp.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.models.ContentType
import com.amir.movieapp.models.FilterType
import com.amir.movieapp.models.Movie
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyDark
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyLine
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.amir.movieapp.viewModel.MovieViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun homescreen(
    navController: NavController,
    movieViewModel: MovieViewModel,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {}
) {
    val context = LocalContext.current
    val state = movieViewModel.state
    var showFilters by remember { mutableStateOf(false) }
    var pendingFilterType by remember { mutableStateOf(state.filterType) }
    var pendingGenreId by remember { mutableIntStateOf(state.selectedGenreId) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        movieViewModel.loadFavorites(context)
    }

    val featuredMovie = remember(state.movies) {
        state.movies.maxByOrNull { it.imdb.takeIf { rating -> rating > 0.0 } ?: 0.0 }
            ?: state.movies.firstOrNull()
    }
    val topRated = remember(state.movies, featuredMovie) {
        state.movies.asSequence()
            .filter { it.imdb > 0.0 && it.id != featuredMovie?.id }
            .sortedByDescending { it.imdb }
            .take(12)
            .toList()
    }

    Scaffold(
        containerColor = OwlyBackground,
        topBar = {
            HomeHeader(
                onSearch = { navController.navigate("Search screen") },
                onWatchlist = { navController.navigate("Favorites screen") },
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item(key = "content_type") {
                ContentTypeSwitcher(
                    selected = state.contentType,
                    onSelect = movieViewModel::onContentTypeChanged,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            item(key = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (state.filterType) {
                            FilterType.DEFAULT -> "Latest releases"
                            FilterType.BY_IMDB -> "Highest rated"
                            FilterType.BY_YEAR -> "By release year"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = OwlyMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = OwlySurface,
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 1.dp,
                        modifier = Modifier.clickable {
                            pendingFilterType = state.filterType
                            pendingGenreId = state.selectedGenreId
                            showFilters = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(Icons.Filled.FilterAlt, contentDescription = null, tint = OwlyInk, modifier = Modifier.size(17.dp))
                            Text("Filter", color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (state.movies.isEmpty() && state.isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = OwlyAccent, strokeWidth = 3.dp)
                    }
                }
            } else if (state.movies.isEmpty()) {
                item(key = "empty") {
                    EmptyCatalog(
                        title = if (state.error != null) "We couldn't load the catalog" else "Nothing here yet",
                        description = state.error ?: "Try changing the filters or check your connection.",
                        actionLabel = "Try again",
                        onAction = movieViewModel::retryCatalog
                    )
                }
            } else {
                if (featuredMovie != null) {
                    item(key = "featured") {
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn() + slideInVertically { it / 10 }
                        ) {
                            FeaturedMovieCard(
                                movie = featuredMovie,
                                isFavorite = movieViewModel.isFavorite(featuredMovie.id, featuredMovie.type),
                                onOpen = { openDetails(navController, featuredMovie.type, featuredMovie.id) },
                                onFavorite = { movieViewModel.toggleFavorite(context, featuredMovie) },
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }

                item(key = "recent_section") {
                    MovieSection(
                        title = "Freshly added",
                        subtitle = "New stories worth your time",
                        movies = state.movies.filter { it.id != featuredMovie?.id }.take(14),
                        navController = navController,
                        movieViewModel = movieViewModel
                    )
                }

                if (topRated.size >= 3) {
                    item(key = "top_rated_section") {
                        MovieSection(
                            title = "Top rated",
                            subtitle = "Loved by movie fans",
                            movies = topRated,
                            navController = navController,
                            movieViewModel = movieViewModel
                        )
                    }
                }

                item(key = "catalog_heading") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text(
                            text = "Explore the catalog",
                            style = MaterialTheme.typography.headlineSmall,
                            color = OwlyInk
                        )
                        Text(
                            text = "A little something for every mood",
                            style = MaterialTheme.typography.bodySmall,
                            color = OwlyMuted,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }

                val gridRows = state.movies.chunked(2)
                itemsIndexed(
                    items = gridRows,
                    key = { _, row -> "catalog_${row.firstOrNull()?.id ?: 0}" }
                ) { rowIndex, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { movie ->
                            MoviePosterCard(
                                movie = movie,
                                isFavorite = movieViewModel.isFavorite(movie.id, movie.type),
                                onOpen = { openDetails(navController, movie.type, movie.id) },
                                onFavorite = { movieViewModel.toggleFavorite(context, movie) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    if (rowIndex >= gridRows.size - 2 && !state.isEndReached && !state.isLoading) {
                        movieViewModel.loadNextItems()
                    }
                }

                if (state.isLoading) {
                    item(key = "pagination_loading") {
                        Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = OwlyAccent, modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                state.error?.let { errorMessage ->
                    item(key = "pagination_error") {
                        TextButton(
                            onClick = movieViewModel::loadNextItems,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Couldn't load more titles · Tap to retry", color = OwlyAccent)
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = sheetState,
            containerColor = OwlySurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tune your feed", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text("Choose a type, genre or sorting order", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                    }
                    TextButton(onClick = {
                        pendingFilterType = FilterType.DEFAULT
                        pendingGenreId = 0
                    }) { Text("Reset", color = OwlyAccent) }
                }

                Text("Sort by", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pendingFilterType == FilterType.DEFAULT,
                        onClick = { pendingFilterType = FilterType.DEFAULT },
                        label = { Text("Recently added") },
                        colors = owlyFilterChipColors()
                    )
                    FilterChip(
                        selected = pendingFilterType == FilterType.BY_IMDB,
                        onClick = { pendingFilterType = FilterType.BY_IMDB },
                        label = { Text("IMDb rating") },
                        colors = owlyFilterChipColors()
                    )
                    FilterChip(
                        selected = pendingFilterType == FilterType.BY_YEAR,
                        onClick = { pendingFilterType = FilterType.BY_YEAR },
                        label = { Text("Release year") },
                        colors = owlyFilterChipColors()
                    )
                }

                Text("Genres", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pendingGenreId == 0,
                        onClick = { pendingGenreId = 0 },
                        label = { Text("All genres") },
                        colors = owlyFilterChipColors()
                    )
                    state.genres.forEach { genre ->
                        FilterChip(
                            selected = pendingGenreId == genre.id,
                            onClick = { pendingGenreId = genre.id },
                            label = { Text(genre.title) },
                            colors = owlyFilterChipColors()
                        )
                    }
                }
                Button(
                    onClick = {
                        movieViewModel.onCatalogFiltersChanged(
                            filterType = pendingFilterType,
                            genreId = pendingGenreId
                        )
                        showFilters = false
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OwlyInk)
                ) {
                    Text("Show results", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    onSearch: () -> Unit,
    onWatchlist: () -> Unit,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(OwlyBackground)
            .padding(start = 22.dp, end = 14.dp, top = 13.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("owly", style = MaterialTheme.typography.headlineLarge, color = OwlyInk, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(5.dp))
                Text("MOVIE", style = MaterialTheme.typography.labelSmall, color = OwlyAccent, fontWeight = FontWeight.Bold)
            }
            Text("Find your next favourite", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
        }
        HeaderAction(icon = Icons.Filled.Search, description = "Search", onClick = onSearch)
        HeaderAction(
            icon = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            description = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme",
            onClick = onToggleTheme
        )
        HeaderAction(icon = Icons.Filled.FavoriteBorder, description = "Watchlist", onClick = onWatchlist)
    }
}

@Composable
private fun HeaderAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = description, tint = OwlyInk)
    }
}

@Composable
private fun ContentTypeSwitcher(
    selected: ContentType,
    onSelect: (ContentType) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxWidth(), color = OwlySurface, shape = RoundedCornerShape(17.dp), shadowElevation = 1.dp) {
        Row(modifier = Modifier.padding(5.dp)) {
            ContentTypeOption(
                text = "Movies",
                icon = { Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(17.dp)) },
                selected = selected == ContentType.MOVIES,
                onClick = { onSelect(ContentType.MOVIES) },
                modifier = Modifier.weight(1f)
            )
            ContentTypeOption(
                text = "TV Series",
                icon = { Icon(Icons.Filled.Tv, contentDescription = null, modifier = Modifier.size(17.dp)) },
                selected = selected == ContentType.SERIES,
                onClick = { onSelect(ContentType.SERIES) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ContentTypeOption(
    text: String,
    icon: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background by animateColorAsState(if (selected) OwlyInk else Color.Transparent, label = "contentTypeBackground")
    val foreground by animateColorAsState(if (selected) Color.White else OwlyMuted, label = "contentTypeForeground")
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(19.dp), contentAlignment = Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides foreground
            ) { icon() }
        }
        Spacer(Modifier.width(7.dp))
        Text(text, color = foreground, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun FeaturedMovieCard(
    movie: Movie,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(360.dp)
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(27.dp),
        colors = CardDefaults.cardColors(containerColor = OwlyDark),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = movie.cover.ifEmpty { movie.image },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.08f),
                        0.42f to Color.Black.copy(alpha = 0.16f),
                        1f to Color.Black.copy(alpha = 0.88f)
                    )
                )
            )
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
                color = Color.White.copy(alpha = 0.92f),
                shape = RoundedCornerShape(9.dp)
            ) {
                Text("OWLY PICK", color = OwlyInk, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
            }
            IconButton(
                onClick = onFavorite,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f))
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove from watchlist" else "Add to watchlist",
                    tint = if (isFavorite) OwlyAccent else Color.White
                )
            }
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 21.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(if (movie.type == "serie") "SERIES" else "FEATURED MOVIE", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    if (movie.imdb > 0.0) {
                        Text("·", color = Color.White.copy(alpha = 0.72f))
                        Icon(Icons.Filled.Star, contentDescription = null, tint = OwlyRating, modifier = Modifier.size(14.dp))
                        Text(String.format("%.1f", movie.imdb), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    if (movie.year > 0) Text("· ${movie.year}", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = movie.title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = movie.description.ifBlank { "A story waiting to be discovered." },
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = OwlyInk),
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 17.dp, vertical = 9.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Explore title", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MovieSection(
    title: String,
    subtitle: String,
    movies: List<Movie>,
    navController: NavController,
    movieViewModel: MovieViewModel,
) {
    if (movies.isEmpty()) return
    val context = LocalContext.current

    AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 12 }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(movies, key = { "${it.type}_${it.id}_$title" }) { movie ->
                    MoviePosterCard(
                        movie = movie,
                        isFavorite = movieViewModel.isFavorite(movie.id, movie.type),
                        onOpen = { openDetails(navController, movie.type, movie.id) },
                        onFavorite = { movieViewModel.toggleFavorite(context, movie) },
                        modifier = Modifier.width(144.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MoviePosterCard(
    movie: Movie,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "posterPressScale"
    )

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = cardScale; scaleY = cardScale }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onOpen
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(205.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(OwlyLine)
        ) {
            AsyncImage(
                model = movie.image.ifEmpty { movie.cover },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                color = Color.Black.copy(alpha = 0.42f),
                shape = CircleShape
            ) {
                IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from watchlist" else "Add to watchlist",
                        tint = if (isFavorite) OwlyAccent else Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            if (movie.type == "serie") {
                Surface(
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Text("SERIES", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                }
            }
        }
        Text(
            movie.title,
            style = MaterialTheme.typography.titleSmall,
            color = OwlyInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, start = 2.dp, end = 2.dp)
        )
        Row(
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (movie.imdb > 0.0) {
                Icon(Icons.Filled.Star, contentDescription = "IMDb rating", tint = OwlyRating, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text(String.format("%.1f", movie.imdb), style = MaterialTheme.typography.labelSmall, color = OwlyMuted)
                Spacer(Modifier.width(8.dp))
            }
            if (movie.year > 0) Text(movie.year.toString(), style = MaterialTheme.typography.labelSmall, color = OwlyMuted)
            if (movie.duration != null) {
                Spacer(Modifier.width(7.dp))
                Text(movie.duration, style = MaterialTheme.typography.labelSmall, color = OwlyMuted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EmptyCatalog(title: String, description: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 50.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Surface(color = OwlyAccentSoft, shape = CircleShape, modifier = Modifier.size(68.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Movie, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(30.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = OwlyInk)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
        Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = OwlyInk), shape = RoundedCornerShape(13.dp)) {
            Text(actionLabel, color = Color.White)
        }
    }
}

@Composable
fun ItemUi(movie: Movie, navController: NavController, movieViewModel: MovieViewModel) {
    val context = LocalContext.current
    MoviePosterCard(
        movie = movie,
        isFavorite = movieViewModel.isFavorite(movie.id, movie.type),
        onOpen = { openDetails(navController, movie.type, movie.id) },
        onFavorite = { movieViewModel.toggleFavorite(context, movie) },
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 8.dp)
    )
}

@Composable
fun HomeTopBar(
    navController: NavController,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {}
) {
    HomeHeader(
        onSearch = { navController.navigate("Search screen") },
        onWatchlist = { navController.navigate("Favorites screen") },
        isDarkTheme = isDarkTheme,
        onToggleTheme = onToggleTheme
    )
}

@Composable
fun owlyFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OwlyInk,
    selectedLabelColor = Color.White,
    containerColor = OwlySurfaceSoft,
    labelColor = OwlyMuted,
    selectedLeadingIconColor = Color.White
)

fun openDetails(navController: NavController, type: String, id: Int) {
    navController.navigate("Details screen/$type/$id")
}
