package com.amir.movieapp.navigation

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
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

@Composable
fun CollectionDetailScreen(navController: NavController, collectionId: String) {
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    var collection by remember(collectionId) { mutableStateOf(CustomCollectionManager.getCollection(context, collectionId)) }
    var showRenameDialog by rememberSaveable(collectionId) { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable(collectionId) { mutableStateOf(false) }
    var editedName by rememberSaveable(collectionId) { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        collection = CustomCollectionManager.getCollection(context, collectionId)
    }

    // The detail route stays on the back stack while a movie detail is opened.
    // Refresh on back-stack changes so additions made there appear immediately.
    LaunchedEffect(collectionId, backStackEntry) { refresh() }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        if (collection == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text("This collection isn't available", color = OwlyInk, style = MaterialTheme.typography.titleLarge)
                Text("It may have been deleted.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { navController.popBackStack() }) { Text("Back to library", color = OwlyAccent) }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = OwlyInk)
                    }
                    Column(modifier = Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(collection!!.name, color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${collection!!.movies.size} titles", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { editedName = collection!!.name; renameError = null; showRenameDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename collection", tint = OwlyMuted)
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete collection", tint = OwlyMuted)
                    }
                }

                if (collection!!.movies.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(shape = CircleShape, color = OwlyAccentSoft, modifier = Modifier.size(68.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Movie, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.height(13.dp))
                        Text("Your list is ready", color = OwlyInk, style = MaterialTheme.typography.titleLarge)
                        Text("Open any movie or series and use Add to collection to put it here.", color = OwlyMuted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(17.dp))
                        Button(onClick = { navController.navigate("Search screen") }, shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Find a title", color = Color.White)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(17.dp)
                    ) {
                        items(collection!!.movies, key = { "${it.type}_${it.id}" }) { movie ->
                            CollectionMoviePoster(
                                movie = movie,
                                onOpen = { openDetails(navController, movie.type, movie.id) },
                                onRemove = {
                                    CustomCollectionManager.removeMovie(context, collectionId, movie)
                                    refresh()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && collection != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename collection", color = OwlyInk) },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it.take(36); renameError = null },
                    singleLine = true,
                    isError = renameError != null,
                    supportingText = { renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) } }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val success = CustomCollectionManager.renameCollection(context, collectionId, editedName)
                    if (success) {
                        showRenameDialog = false
                        refresh()
                    } else renameError = "Enter a unique collection name."
                }, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }

    if (showDeleteDialog && collection != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete collection?", color = OwlyInk) },
            text = { Text("\"${collection!!.name}\" will be deleted. The titles themselves won't be removed from your Watchlist.", color = OwlyMuted) },
            confirmButton = {
                Button(onClick = {
                    CustomCollectionManager.deleteCollection(context, collectionId)
                    showDeleteDialog = false
                    navController.popBackStack()
                }, colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent, contentColor = Color.White)) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel", color = OwlyMuted) } },
            containerColor = OwlySurface
        )
    }
}

@Composable
private fun CollectionMoviePoster(movie: Movie, onOpen: () -> Unit, onRemove: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "collection-poster-scale"
    )
    Column(
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(13.dp)).background(OwlySurfaceSoft)) {
            AsyncImage(
                model = movie.image.ifBlank { movie.cover },
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(29.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from collection", tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Text(movie.title, color = OwlyInk, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(movie.year.takeIf { it > 0 }?.toString(), if (movie.type == "serie") "Series" else "Movie").joinToString(" · "),
            color = OwlyMuted,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
