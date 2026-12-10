package com.amir.movieapp.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil.compose.AsyncImage
import com.amir.movieapp.models.Movie
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyLine
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.utils.CustomCollection
import com.amir.movieapp.utils.CustomCollectionManager
import com.amir.movieapp.viewModel.MovieViewModel

private enum class LibraryTab(val label: String) {
    WATCHLIST("Watchlist"), COLLECTIONS("Collections")
}

@Composable
fun WatchlistScreen(navController: NavController, movieViewModel: MovieViewModel) {
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val saved = movieViewModel.state.watchlistMovies
    val movies = remember(saved) { saved.filter { it.type == "movie" } }
    val series = remember(saved) { saved.filter { it.type == "serie" } }
    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.WATCHLIST.name) }
    var collections by remember { mutableStateOf(CustomCollectionManager.getCollections(context)) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var collectionName by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }

    fun refreshCollections() {
        collections = CustomCollectionManager.getCollections(context)
    }

    LaunchedEffect(Unit) { movieViewModel.loadWatchlist(context) }
    // Refresh when returning from a collection or title detail screen.
    LaunchedEffect(backStackEntry) { refreshCollections() }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 18.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Your library", color = OwlyInk, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Everything you want to keep close.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                }
                Surface(
                    shape = CircleShape,
                    color = OwlySurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.72f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CollectionsBookmark, contentDescription = "Your collections", tint = OwlyAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(15.dp)).background(OwlySurfaceSoft).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LibraryTab.entries.forEach { tab ->
                    val selected = selectedTab == tab.name
                    val tabColor by animateColorAsState(
                        targetValue = if (selected) OwlyAccent else Color.Transparent,
                        label = "library-tab-color"
                    )
                    Surface(
                        modifier = Modifier.weight(1f).height(43.dp).clip(RoundedCornerShape(12.dp)).clickable { selectedTab = tab.name },
                        color = tabColor,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                tab.label,
                                color = if (selected) Color.White else OwlyMuted,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "library-content"
            ) { target ->
                if (target == LibraryTab.WATCHLIST.name) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 22.dp, bottom = 30.dp),
                        verticalArrangement = Arrangement.spacedBy(27.dp)
                    ) {
                        item(key = "watchlist_movies") {
                            WatchlistSection(
                                title = "Movies",
                                subtitle = "Films saved for another night",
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
                                subtitle = "Shows waiting for your next binge",
                                icon = { Icon(Icons.Rounded.Tv, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(19.dp)) },
                                movies = series,
                                emptyMessage = "Series you save will appear here",
                                onOpen = { movie -> openDetails(navController, movie.type, movie.id) },
                                onRemove = { movieViewModel.toggleWatchlist(context, it) }
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 21.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Made by you", color = OwlyInk, style = MaterialTheme.typography.titleLarge)
                                Text("Group titles around your own plans.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = { collectionName = ""; nameError = null; showCreateDialog = true },
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("New list", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }

                        if (collections.isEmpty()) {
                            CollectionEmptyState(onCreate = { showCreateDialog = true })
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(13.dp),
                                verticalArrangement = Arrangement.spacedBy(15.dp)
                            ) {
                                items(collections, key = { it.id }) { collection ->
                                    CollectionCard(collection = collection) {
                                        navController.navigate("Collection screen/${collection.id}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New collection", color = OwlyInk, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Give this list a name you'll recognize.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = collectionName,
                        onValueChange = { collectionName = it.take(36); nameError = null },
                        singleLine = true,
                        placeholder = { Text("e.g. Weekend movies", color = OwlyMuted) },
                        isError = nameError != null,
                        supportingText = { nameError?.let { Text(it, color = MaterialTheme.colorScheme.error) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val created = CustomCollectionManager.createCollection(context, collectionName)
                    if (created == null) {
                        nameError = "Enter a unique collection name."
                    } else {
                        refreshCollections()
                        showCreateDialog = false
                        selectedTab = LibraryTab.COLLECTIONS.name
                        collectionName = ""
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
                    Text("Create", color = Color.White)
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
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
            Surface(color = OwlyAccentSoft, shape = RoundedCornerShape(11.dp), modifier = Modifier.size(39.dp)) {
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
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 19.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(20.dp))
                    Text(emptyMessage, style = MaterialTheme.typography.bodyMedium, color = OwlyMuted)
                }
            }
        } else {
            androidx.compose.foundation.lazy.LazyRow(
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
        Box(modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(OwlySurfaceSoft)) {
            AsyncImage(
                model = movie.image.ifBlank { movie.cover },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(33.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = "Remove from Watchlist", tint = OwlyAccent, modifier = Modifier.size(18.dp))
            }
        }
        Text(movie.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(movie.year.takeIf { it > 0 }?.toString(), if (movie.type == "serie") "TV Series" else "Movie").joinToString(" · "),
            color = OwlyMuted,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun CollectionCard(collection: CustomCollection, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "collection-card-scale"
    )
    Column(
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp)).background(OwlySurface)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(142.dp).clip(RoundedCornerShape(13.dp)).background(OwlySurfaceSoft)) {
            val covers = collection.movies.take(4)
            when (covers.size) {
                0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(32.dp))
                }
                1 -> AsyncImage(
                    model = covers.first().image.ifBlank { covers.first().cover },
                    contentDescription = covers.first().title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    covers.forEach { movie ->
                        AsyncImage(model = movie.image.ifBlank { movie.cover }, contentDescription = movie.title, modifier = Modifier.weight(1f).fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        covers.take(2).forEach { movie ->
                            AsyncImage(model = movie.image.ifBlank { movie.cover }, contentDescription = movie.title, modifier = Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Crop)
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        covers.drop(2).forEach { movie ->
                            AsyncImage(model = movie.image.ifBlank { movie.cover }, contentDescription = movie.title, modifier = Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("${collection.movies.size}", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(collection.name, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${collection.movies.size} titles", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CollectionEmptyState(onCreate: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Surface(shape = CircleShape, color = OwlyAccentSoft, modifier = Modifier.size(66.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(29.dp))
            }
        }
        Text("Start with a collection", color = OwlyInk, style = MaterialTheme.typography.titleLarge)
        Text("Make a list for movie nights, favourites, or anything you're planning to watch.", color = OwlyMuted, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onCreate, shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("Create collection", color = Color.White)
        }
    }
}
