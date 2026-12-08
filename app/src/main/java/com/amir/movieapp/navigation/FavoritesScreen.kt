package com.amir.movieapp.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.amir.movieapp.viewModel.MovieViewModel

/**
 * Backward-compatible entry point for projects that still reference the old
 * FavoritesScreen name. The screen itself is now the Watchlist experience.
 */
@Composable
fun FavoritesScreen(navController: NavController, movieViewModel: MovieViewModel) {
    WatchlistScreen(navController = navController, movieViewModel = movieViewModel)
}
