package com.amir.movieapp.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.amir.movieapp.ui.components.AppText as Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.R
import com.amir.movieapp.models.ContentType
import com.amir.movieapp.models.FilterType
import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.isAllowedCatalogueItem
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyLine
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel
import com.amir.movieapp.utils.RecommendationEngine
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    var pendingFilterType by remember(state.filterType) { mutableStateOf(state.filterType) }
    var pendingGenreId by remember(state.selectedGenreId) { mutableIntStateOf(state.selectedGenreId) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        movieViewModel.loadWatchlist(context)
        movieViewModel.loadLastWatched(context)
    }

    val distinctMovies = remember(state.movies) {
        state.movies.filter { it.isAllowedCatalogueItem() }.distinctBy { "${it.type}_${it.id}" }
    }
    val featuredPicks = remember(distinctMovies) {
        val rated = distinctMovies.filter { it.imdb in 0.1..9.9 }.sortedByDescending { it.imdb }
        (rated + distinctMovies.filterNot { movie -> rated.any { it.id == movie.id && it.type == movie.type } })
            .distinctBy { "${it.type}_${it.id}" }
            .take(5)
    }
    val pagerState = rememberPagerState(pageCount = { featuredPicks.size.coerceAtLeast(1) })

    LaunchedEffect(featuredPicks.size) {
        if (featuredPicks.size > 1) {
            while (true) {
                delay(3_000)
                val nextPage = (pagerState.currentPage + 1) % featuredPicks.size
                pagerState.animateScrollToPage(nextPage)
            }
        }
    }

    val recommendationCandidates = remember(
        state.recommendationPool,
        distinctMovies,
        state.watchlistMovies,
        state.searchResults
    ) {
        (state.recommendationPool + distinctMovies + state.watchlistMovies + state.searchResults.map { it.toMovie() })
            .filter { it.isAllowedCatalogueItem() }
            .distinctBy { "${it.type}_${it.id}" }
    }
    val recommendedMovies = remember(state.lastWatchedMovie, recommendationCandidates) {
        RecommendationEngine.recommend(
            lastWatched = state.lastWatchedMovie,
            candidates = recommendationCandidates,
            limit = 14
        )
    }

    val topRated = remember(distinctMovies) {
        distinctMovies.filter { it.imdb in 7.0..9.9 }
            .sortedByDescending { it.imdb }
            .take(14)
    }
    val genreRows = remember(distinctMovies, state.genres) {
        state.genres.mapNotNull { genre ->
            val matching = distinctMovies.filter { item -> item.genres.any { it.id == genre.id } }
            if (matching.size >= 3) genre to matching.take(16) else null
        }
    }

    Scaffold(
        containerColor = OwlyBackground,
        topBar = {
            HomeHeader(
                onSearch = { navController.navigate("Search screen") },
                onDownloads = { navController.navigate("Downloads screen") },
                onWatchlist = { navController.navigate("Watchlist screen") },
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(25.dp)
        ) {
            item(key = "content_type") {
                ContentTypeSwitcher(
                    selected = state.contentType,
                    onSelect = movieViewModel::onContentTypeChanged,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            item(key = "catalog_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            when (state.filterType) {
                                FilterType.DEFAULT -> "Latest releases"
                                FilterType.BY_IMDB -> "Highest rated"
                                FilterType.BY_YEAR -> "By release year"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = OwlyInk
                        )
                        Text(
                            if (state.selectedGenreId == 0) "A handpicked mix from the catalogue" else state.genres.firstOrNull { it.id == state.selectedGenreId }?.title.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = OwlyMuted
                        )
                    }
                    Surface(
                        color = OwlySurface,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.72f)),
                        modifier = Modifier.clickable {
                            pendingFilterType = state.filterType
                            pendingGenreId = state.selectedGenreId
                            showFilters = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.FilterList, contentDescription = null, tint = OwlyInk, modifier = Modifier.size(16.dp))
                            Text("Filter", color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (distinctMovies.isEmpty() && state.isLoading) {
                item(key = "initial_loading") {
                    Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
                    }
                }
            } else if (distinctMovies.isEmpty()) {
                item(key = "empty_catalog") {
                    EmptyCatalog(
                        title = if (state.error != null) "We couldn't load the catalogue" else "Nothing here yet",
                        description = state.error ?: "Try changing the filters or check your connection.",
                        actionLabel = "Try again",
                        onAction = movieViewModel::retryCatalog
                    )
                }
            } else {
                if (featuredPicks.isNotEmpty()) {
                    item(key = "owly_picks") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 21.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("OWLY PICK", style = MaterialTheme.typography.labelLarge, color = OwlyAccent, letterSpacing = 1.2.sp)
                                    Text("A few worth your evening", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                                }
                                if (featuredPicks.size > 1) {
                                    Text("${pagerState.currentPage + 1} / ${featuredPicks.size}", style = MaterialTheme.typography.labelMedium, color = OwlyMuted)
                                }
                            }
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxWidth().height(370.dp),
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                pageSpacing = 12.dp,
                                key = { page -> featuredPicks.getOrNull(page)?.let { "${it.type}_${it.id}" } ?: page }
                            ) { page ->
                                featuredPicks.getOrNull(page)?.let { movie ->
                                    FeaturedMovieCard(
                                        movie = movie,
                                        isInWatchlist = movieViewModel.isInWatchlist(movie.id, movie.type),
                                        onOpen = { openDetails(navController, movie.type, movie.id) },
                                        onWatchlist = { movieViewModel.toggleWatchlist(context, movie) }
                                    )
                                }
                            }
                            if (featuredPicks.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(featuredPicks.size) { index ->
                                        val selected = pagerState.currentPage == index
                                        Box(
                                            Modifier
                                                .padding(horizontal = 3.dp)
                                                .size(width = if (selected) 19.dp else 6.dp, height = 6.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) OwlyAccent else OwlyLine)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "fresh_section") {
                    MovieSection(
                        title = "Freshly added",
                        subtitle = "New arrivals to add to your list",
                        movies = distinctMovies.take(16),
                        navController = navController,
                        movieViewModel = movieViewModel
                    )
                }

                item(key = "recommended_for_you") {
                    RecommendedForYouSection(
                        lastWatched = state.lastWatchedMovie,
                        recommendations = recommendedMovies,
                        isLoading = state.isRecommendationLoading,
                        navController = navController,
                        movieViewModel = movieViewModel
                    )
                }

                if (topRated.size >= 3) {
                    item(key = "top_rated_section") {
                        MovieSection(
                            title = "Top rated",
                            subtitle = "Highly rated by IMDb users",
                            movies = topRated,
                            navController = navController,
                            movieViewModel = movieViewModel
                        )
                    }
                }

                genreRows.forEach { (genre, movies) ->
                    item(key = "genre_${genre.id}") {
                        MovieSection(
                            title = genre.title,
                            subtitle = "Explore ${genre.title.lowercase()} stories",
                            movies = movies,
                            navController = navController,
                            movieViewModel = movieViewModel
                        )
                    }
                }

                item(key = "catalog_heading") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Explore all", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text("Keep scrolling and see what you find.", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                    }
                }

                val gridRows = distinctMovies.chunked(2)
                itemsIndexed(
                    items = gridRows,
                    key = { _, row -> "catalog_${row.firstOrNull()?.type}_${row.firstOrNull()?.id ?: 0}" }
                ) { rowIndex, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        row.forEach { movie ->
                            MoviePosterCard(
                                movie = movie,
                                isInWatchlist = movieViewModel.isInWatchlist(movie.id, movie.type),
                                onOpen = { openDetails(navController, movie.type, movie.id) },
                                onWatchlist = { movieViewModel.toggleWatchlist(context, movie) },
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
                            CircularProgressIndicator(color = OwlyAccent, modifier = Modifier.size(25.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                state.error?.let { message ->
                    item(key = "pagination_error") {
                        TextButton(onClick = movieViewModel::loadNextItems, modifier = Modifier.fillMaxWidth()) {
                            Text("Couldn't load more · Tap to retry", color = OwlyAccent)
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        ModalBottomSheet(onDismissRequest = { showFilters = false }, sheetState = sheetState, containerColor = OwlySurface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Tune your feed", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text("Choose the kind of story you want", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                    }
                    TextButton(onClick = {
                        pendingFilterType = FilterType.DEFAULT
                        pendingGenreId = 0
                    }) { Text("Reset", color = OwlyAccent) }
                }
                Text("Sort by", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(pendingFilterType == FilterType.DEFAULT, { pendingFilterType = FilterType.DEFAULT }, label = { Text("Recently added") }, colors = owlyFilterChipColors())
                    FilterChip(pendingFilterType == FilterType.BY_IMDB, { pendingFilterType = FilterType.BY_IMDB }, label = { Text("IMDb rating") }, colors = owlyFilterChipColors())
                    FilterChip(pendingFilterType == FilterType.BY_YEAR, { pendingFilterType = FilterType.BY_YEAR }, label = { Text("Release year") }, colors = owlyFilterChipColors())
                }
                Text("Genres", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(pendingGenreId == 0, { pendingGenreId = 0 }, label = { Text("All genres") }, colors = owlyFilterChipColors())
                    state.genres.forEach { genre ->
                        FilterChip(pendingGenreId == genre.id, { pendingGenreId = genre.id }, label = { Text(genre.title) }, colors = owlyFilterChipColors())
                    }
                }
                Button(
                    onClick = {
                        movieViewModel.onCatalogFiltersChanged(pendingFilterType, pendingGenreId)
                        showFilters = false
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Show results", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    onSearch: () -> Unit,
    onDownloads: () -> Unit,
    onWatchlist: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(OwlyBackground)
            .padding(start = 15.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
    ) {
        val compact = maxWidth < 430.dp
        val veryCompact = maxWidth < 340.dp
        val logoSize = when {
            veryCompact -> 36.dp
            compact -> 40.dp
            else -> 46.dp
        }
        val actionSize = 48.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AsyncImage(
                model = R.drawable.owly_logo,
                contentDescription = "Owly Movie logo",
                modifier = Modifier.size(logoSize),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = 7.dp, end = 3.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    if (compact) "OWLY" else "OWLY MOVIE",
                    style = MaterialTheme.typography.titleLarge,
                    color = OwlyInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 17.sp else 20.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = 0.15.sp
                )
                if (!compact) {
                    Text(
                        "Find your next favourite",
                        style = MaterialTheme.typography.bodySmall,
                        color = OwlyMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HeaderAction(Icons.Rounded.Search, "Search", onSearch, actionSize)
            HeaderAction(
                if (isDarkTheme) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                "Switch theme",
                onToggleTheme,
                actionSize
            )
            HeaderAction(Icons.Rounded.Download, "Downloads", onDownloads, actionSize)
            HeaderAction(Icons.Rounded.BookmarkBorder, "Watchlist", onWatchlist, actionSize)
        }
    }
}

@Composable
private fun HeaderAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = OwlyInk,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun ContentTypeSwitcher(selected: ContentType, onSelect: (ContentType) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = OwlySurface, shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.65f))) {
        Row(modifier = Modifier.padding(5.dp)) {
            ContentTypeOption("Movies", Icons.Rounded.Movie, selected == ContentType.MOVIES, { onSelect(ContentType.MOVIES) }, Modifier.weight(1f))
            ContentTypeOption("TV Series", Icons.Rounded.Tv, selected == ContentType.SERIES, { onSelect(ContentType.SERIES) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ContentTypeOption(text: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val background by animateColorAsState(if (selected) OwlyAccent else Color.Transparent, label = "content-type-background")
    val foreground by animateColorAsState(if (selected) MaterialTheme.colorScheme.onPrimary else OwlyMuted, label = "content-type-foreground")
    Row(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(background).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = foreground, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun FeaturedMovieCard(
    movie: Movie,
    isInWatchlist: Boolean,
    onOpen: () -> Unit,
    onWatchlist: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxSize().clickable(onClick = onOpen),
        shape = RoundedCornerShape(25.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF11151D)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = movie.cover.ifEmpty { movie.image },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.12f),
                        0.36f to Color.Black.copy(alpha = 0.08f),
                        1f to Color.Black.copy(alpha = 0.90f)
                    )
                )
            )
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(15.dp),
                color = OwlyAccent,
                shape = RoundedCornerShape(9.dp)
            ) {
                Text("OWLY PICK", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
            }
            IconButton(
                onClick = onWatchlist,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.40f))
            ) {
                Icon(if (isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, contentDescription = if (isInWatchlist) "Remove from Watchlist" else "Add to Watchlist", tint = if (isInWatchlist) OwlyAccent else Color.White)
            }
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 19.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(if (movie.type == "serie") "SERIES" else "FEATURED FILM", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    if (movie.imdb > 0.0) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = OwlyRating, modifier = Modifier.size(13.dp))
                        Text(String.format("%.1f", movie.imdb), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    if (movie.year > 0) Text("· ${movie.year}", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
                }
                Text(movie.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(movie.description.ifBlank { "A story worth discovering." }, color = Color.White.copy(alpha = 0.84f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF202226)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("View title", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RecommendedForYouSection(
    lastWatched: Movie?,
    recommendations: List<Movie>,
    isLoading: Boolean,
    navController: NavController,
    movieViewModel: MovieViewModel
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("Recommended for you", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
            Text(
                lastWatched?.let { "Because you watched ${it.title}" }
                    ?: "A personal row built around the genres you watch",
                style = MaterialTheme.typography.bodySmall,
                color = OwlyMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (recommendations.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp),
                color = OwlySurfaceSoft,
                border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = OwlyAccentSoft, shape = CircleShape, modifier = Modifier.size(40.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            when {
                                lastWatched == null -> "Start watching to personalize this row"
                                isLoading -> "Finding titles for you"
                                lastWatched.genres.isEmpty() -> "No genre information available yet"
                                else -> "No similar titles found yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = OwlyInk
                        )
                        Text(
                            when {
                                lastWatched == null -> "Play a movie or an episode and we’ll recommend titles with matching genres."
                                isLoading -> "We’re checking movies and series with similar genres."
                                lastWatched.genres.isEmpty() -> "This title has no genre tags, so we can’t build a reliable match."
                                else -> "Try again after the catalogue has more titles in these genres."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = OwlyMuted
                        )
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(recommendations, key = { "recommended_${it.type}_${it.id}" }) { movie ->
                    MoviePosterCard(
                        movie = movie,
                        isInWatchlist = movieViewModel.isInWatchlist(movie.id, movie.type),
                        onOpen = { openDetails(navController, movie.type, movie.id) },
                        onWatchlist = { movieViewModel.toggleWatchlist(context, movie) },
                        modifier = Modifier.width(145.dp)
                    )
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
    movieViewModel: MovieViewModel
) {
    if (movies.isEmpty()) return
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(movies, key = { "${title}_${it.type}_${it.id}" }) { movie ->
                MoviePosterCard(
                    movie = movie,
                    isInWatchlist = movieViewModel.isInWatchlist(movie.id, movie.type),
                    onOpen = { openDetails(navController, movie.type, movie.id) },
                    onWatchlist = { movieViewModel.toggleWatchlist(context, movie) },
                    modifier = Modifier.width(145.dp)
                )
            }
        }
    }
}

@Composable
private fun MoviePosterCard(movie: Movie, isInWatchlist: Boolean, onOpen: () -> Unit, onWatchlist: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "poster-scale")
    Column(
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = interactionSource, indication = null, onClick = onOpen)
    ) {
        Box(Modifier.fillMaxWidth().height(205.dp).clip(RoundedCornerShape(16.dp)).background(OwlySurfaceSoft)) {
            AsyncImage(model = movie.image.ifEmpty { movie.cover }, contentDescription = movie.title, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            IconButton(
                onClick = onWatchlist,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))
            ) {
                Icon(if (isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, contentDescription = if (isInWatchlist) "Remove from Watchlist" else "Add to Watchlist", tint = if (isInWatchlist) OwlyAccent else Color.White, modifier = Modifier.size(17.dp))
            }
            if (movie.type == "serie") {
                Surface(modifier = Modifier.align(Alignment.BottomStart).padding(7.dp), color = Color.Black.copy(alpha = 0.60f), shape = RoundedCornerShape(7.dp)) {
                    Text("SERIES", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                }
            }
        }
        Text(movie.title, style = MaterialTheme.typography.titleSmall, color = OwlyInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
        Row(modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (movie.imdb > 0.0) {
                Icon(Icons.Rounded.Star, contentDescription = "IMDb rating", tint = OwlyRating, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(String.format("%.1f", movie.imdb), style = MaterialTheme.typography.labelSmall, color = OwlyMuted)
                Spacer(Modifier.width(7.dp))
            }
            if (movie.year > 0) Text(movie.year.toString(), style = MaterialTheme.typography.labelSmall, color = OwlyMuted)
            movie.duration?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.width(7.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = OwlyMuted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EmptyCatalog(title: String, description: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(color = OwlyAccentSoft, shape = CircleShape, modifier = Modifier.size(68.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Movie, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(29.dp)) }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = OwlyInk)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
        Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = MaterialTheme.colorScheme.onPrimary), shape = RoundedCornerShape(13.dp)) {
            Text(actionLabel, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
fun ItemUi(movie: Movie, navController: NavController, movieViewModel: MovieViewModel) {
    val context = LocalContext.current
    MoviePosterCard(
        movie = movie,
        isInWatchlist = movieViewModel.isInWatchlist(movie.id, movie.type),
        onOpen = { openDetails(navController, movie.type, movie.id) },
        onWatchlist = { movieViewModel.toggleWatchlist(context, movie) },
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 8.dp)
    )
}

@Composable
fun HomeTopBar(navController: NavController, isDarkTheme: Boolean = false, onToggleTheme: () -> Unit = {}) {
    HomeHeader(
        onSearch = { navController.navigate("Search screen") },
        onDownloads = { navController.navigate("Downloads screen") },
        onWatchlist = { navController.navigate("Watchlist screen") },
        isDarkTheme = isDarkTheme,
        onToggleTheme = onToggleTheme
    )
}

@Composable
private fun owlyFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OwlyAccent,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    containerColor = OwlySurfaceSoft,
    labelColor = OwlyMuted,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
)

fun openDetails(navController: NavController, type: String, id: Int) {
    navController.navigate("Details screen/$type/$id")
}
