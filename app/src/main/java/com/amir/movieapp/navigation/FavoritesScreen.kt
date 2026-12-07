package com.amir.movieapp.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.viewModel.MovieViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(navController: NavController, movieViewModel: MovieViewModel) {
    val context = LocalContext.current
    val state = movieViewModel.state

    LaunchedEffect(Unit) {
        movieViewModel.loadFavorites(context)
    }

    Scaffold(
        containerColor = OwlyBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text("My List", style = MaterialTheme.typography.headlineSmall, color = OwlyInk)
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OwlyInk)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OwlyBackground)
            )
        }
    ) { innerPadding ->
        if (state.favoriteMovies.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.FavoriteBorder, contentDescription = null, tint = OwlyAccent, modifier = Modifier.padding(bottom = 12.dp).size(52.dp))
                    Text("Your list is waiting", style = MaterialTheme.typography.titleLarge, color = OwlyInk)
                    Text(
                        "Save films and series you want to come back to. They will show up here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OwlyMuted,
                        modifier = Modifier.padding(top = 7.dp)
                    )
                    TextButton(onClick = { navController.navigate("Home screen") }) {
                        Text("Explore titles", color = OwlyAccent)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(state.favoriteMovies, key = { "${it.type}_${it.id}" }) { movie ->
                    ItemUi(movie = movie, navController = navController, movieViewModel = movieViewModel)
                }
            }
        }
    }
}
