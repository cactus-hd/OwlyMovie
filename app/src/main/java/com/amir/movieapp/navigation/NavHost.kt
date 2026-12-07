package com.amir.movieapp.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amir.movieapp.viewModel.MovieViewModel
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface

private data class MainDestination(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun navigation() {
    val navController = rememberNavController()
    val movieViewModel: MovieViewModel = viewModel()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val destinations = listOf(
        MainDestination("Home screen", "Home", Icons.Filled.Home),
        MainDestination("Search screen", "Search", Icons.Filled.Search),
        MainDestination("Favorites screen", "My List", Icons.Filled.FavoriteBorder)
    )
    val showBottomBar = destinations.any { it.route == currentRoute }

    Scaffold(
        containerColor = OwlyBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = OwlySurface,
                    contentColor = OwlyInk,
                    tonalElevation = 0.dp
                ) {
                    destinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(destination.route) {
                                        popUpTo("Home screen") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    destination.icon,
                                    contentDescription = destination.label
                                )
                            },
                            label = { Text(destination.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = OwlyAccent,
                                selectedTextColor = OwlyInk,
                                indicatorColor = Color(0xFFFFE8EE),
                                unselectedIconColor = OwlyMuted,
                                unselectedTextColor = OwlyMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "Splash",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("Splash") {
                SplashScreen(navController = navController)
            }
            composable("Banner Screen") {
                bannerscreen(navController = navController)
            }
            composable("Home screen") {
                homescreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable("Search screen") {
                SearchScreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable("Favorites screen") {
                FavoritesScreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable(
                route = "Details screen/{type}/{id}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType; defaultValue = "movie" },
                    navArgument("id") { type = NavType.IntType }
                )
            ) { entry ->
                DetailsScreen(
                    navController = navController,
                    type = entry.arguments?.getString("type") ?: "movie",
                    id = entry.arguments?.getInt("id") ?: 0,
                    movieViewModel = movieViewModel
                )
            }
            composable(
                route = "Player screen?title={title}&url={url}",
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("url") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                PlayerScreen(
                    navController = navController,
                    encodedTitle = entry.arguments?.getString("title") ?: "",
                    encodedUrl = entry.arguments?.getString("url") ?: ""
                )
            }
        }
    }
}
