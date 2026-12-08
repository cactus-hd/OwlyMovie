package com.amir.movieapp.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.amir.movieapp.ui.components.AppText as Text
import com.amir.movieapp.ui.components.PersianScriptVisualTransformation
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.amir.movieapp.models.Poster
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyAccentSoft
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlyRating
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(navController: NavController, movieViewModel: MovieViewModel) {
    val state = movieViewModel.state
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showFilters by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf("All") }
    var selectedGenreId by remember { mutableStateOf(0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    androidx.compose.runtime.LaunchedEffect(Unit) { movieViewModel.loadWatchlist(context) }

    val filteredResults = remember(state.searchResults, selectedType, selectedGenreId) {
        state.searchResults.filter { poster ->
            val matchesType = when (selectedType) {
                "Movies" -> poster.isMovie()
                "TV Series" -> poster.isSeries()
                else -> true
            }
            val matchesGenre = selectedGenreId == 0 || poster.genres.any { it.id == selectedGenreId }
            matchesType && matchesGenre
        }
    }
    val activeFilterCount = (if (selectedType == "All") 0 else 1) + (if (selectedGenreId == 0) 0 else 1)

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = OwlyInk)
                }
                Column(modifier = Modifier.weight(1f).padding(start = 7.dp)) {
                    Text("Discover", style = MaterialTheme.typography.headlineMedium, color = OwlyInk)
                    Text("Find a film or series to fall into", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = movieViewModel::onSearchQueryChanged,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                visualTransformation = PersianScriptVisualTransformation,
                placeholder = { Text("Search titles, people, genres...", color = OwlyMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = OwlyMuted) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { movieViewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = OwlyMuted)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                shape = RoundedCornerShape(17.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OwlyAccent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = OwlySurface,
                    unfocusedContainerColor = OwlySurface,
                    focusedTextColor = OwlyInk,
                    unfocusedTextColor = OwlyInk,
                    cursorColor = OwlyAccent
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.searchQuery.isBlank()) "Explore" else if (state.isSearchLoading) "Searching..." else "Search results",
                    style = MaterialTheme.typography.titleMedium,
                    color = OwlyInk
                )
                Surface(
                    color = OwlySurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { showFilters = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(Icons.Rounded.FilterList, contentDescription = null, tint = OwlyInk, modifier = Modifier.size(17.dp))
                        Text(if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters", style = MaterialTheme.typography.labelLarge, color = OwlyInk)
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isSearchLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = OwlyAccent,
                            strokeWidth = 3.dp
                        )
                    }
                    state.searchQuery.isBlank() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(color = OwlyAccentSoft, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(32.dp))
                                }
                            }
                            Text("What are you in the mood for?", style = MaterialTheme.typography.titleLarge, color = OwlyInk)
                            Text(
                                "Search the catalog and use filters to narrow down your next watch.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = OwlyMuted
                            )
                        }
                    }
                    filteredResults.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text("No titles found", style = MaterialTheme.typography.titleLarge, color = OwlyInk)
                            Text(
                                state.searchError ?: if (state.searchResults.isEmpty()) "Try a different title or spelling." else "Try removing one of your filters.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = OwlyMuted
                            )
                            if (activeFilterCount > 0) {
                                TextButton(onClick = { selectedType = "All"; selectedGenreId = 0 }) {
                                    Text("Clear filters", color = OwlyAccent)
                                }
                            }
                        }
                    }
                    else -> {
                        AnimatedSearchResults {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 5.dp, bottom = 26.dp),
                                horizontalArrangement = Arrangement.spacedBy(13.dp),
                                verticalArrangement = Arrangement.spacedBy(17.dp)
                            ) {
                                items(filteredResults, key = { "${it.type}_${it.id}" }) { poster ->
                                    SearchPosterCard(
                                        poster = poster,
                                        isInWatchlist = movieViewModel.isInWatchlist(poster.id, poster.type),
                                        onClick = { openDetails(navController, poster.type, poster.id) },
                                        onWatchlist = { movieViewModel.toggleWatchlist(context, poster.toMovie()) }
                                    )
                                }
                            }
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Filter results", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                        Text("Keep it broad or get specific", style = MaterialTheme.typography.bodySmall, color = OwlyMuted)
                    }
                    TextButton(onClick = { selectedType = "All"; selectedGenreId = 0 }) {
                        Text("Reset", color = OwlyAccent)
                    }
                }
                Text("Content type", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Movies", "TV Series").forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type) },
                            colors = searchFilterChipColors()
                        )
                    }
                }
                Text("Genre", style = MaterialTheme.typography.titleMedium, color = OwlyInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedGenreId == 0,
                        onClick = { selectedGenreId = 0 },
                        label = { Text("All genres") },
                        colors = searchFilterChipColors()
                    )
                    state.genres.forEach { genre ->
                        FilterChip(
                            selected = selectedGenreId == genre.id,
                            onClick = { selectedGenreId = genre.id },
                            label = { Text(genre.title) },
                            colors = searchFilterChipColors()
                        )
                    }
                }
                Button(
                    onClick = { showFilters = false },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Show ${filteredResults.size} results", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SearchPosterCard(poster: Poster, isInWatchlist: Boolean, onClick: () -> Unit, onWatchlist: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "searchPosterPressScale"
    )
    Column(
        modifier = Modifier
            .graphicsLayer { scaleX = cardScale; scaleY = cardScale }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Card(
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = OwlySurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(225.dp).background(OwlySurfaceSoft)
            ) {
                AsyncImage(
                    model = poster.image.ifEmpty { poster.cover },
                    contentDescription = poster.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    shape = RoundedCornerShape(7.dp),
                    color = Color.Black.copy(alpha = 0.60f)
                ) {
                    Text(
                        if (poster.isSeries()) "SERIES" else "MOVIE",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                IconButton(
                    onClick = onWatchlist,
                    modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(36.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = 0.48f))
                ) {
                    Icon(
                        if (isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isInWatchlist) "Remove from Watchlist" else "Add to Watchlist",
                        tint = if (isInWatchlist) OwlyAccent else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        Text(
            poster.title,
            style = MaterialTheme.typography.titleSmall,
            color = OwlyInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, start = 2.dp)
        )
        Row(
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (poster.imdb > 0.0) {
                Icon(Icons.Rounded.Star, contentDescription = "IMDb rating", tint = OwlyRating, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(String.format("%.1f", poster.imdb), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(8.dp))
            }
            if (poster.year > 0) Text(poster.year.toString(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}


@Composable
private fun AnimatedSearchResults(content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically { it / 14 }
    ) {
        content()
    }
}


@Composable
private fun searchFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OwlyAccent,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    containerColor = OwlySurfaceSoft,
    labelColor = OwlyMuted,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
)
