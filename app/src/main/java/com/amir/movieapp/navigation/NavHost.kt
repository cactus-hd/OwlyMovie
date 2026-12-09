package com.amir.movieapp.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.amir.movieapp.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import com.amir.movieapp.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyLine
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.viewModel.MovieViewModel

private data class MainDestination(
    val route: String,
    val label: String,
    val normalIcon: Int,
    val selectedIcon: Int
)

@Composable
fun navigation(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val navController = rememberNavController()
    val movieViewModel: MovieViewModel = viewModel()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val destinations = listOf(
        MainDestination("Home screen", "Home", R.drawable.ic_nav_home_normal, R.drawable.ic_nav_home_selected),
        MainDestination("Search screen", "Search", R.drawable.ic_nav_search_normal, R.drawable.ic_nav_search_selected),
        MainDestination("Watchlist screen", "Watchlist", R.drawable.ic_nav_watchlist_normal, R.drawable.ic_nav_watchlist_selected),
        MainDestination("Downloads screen", "Downloads", R.drawable.ic_nav_downloads_normal, R.drawable.ic_nav_downloads_selected)
    )
    val showBottomBar = destinations.any { it.route == currentRoute }
    val isPlayerRoute = currentRoute == "Player screen"

    Scaffold(
        containerColor = OwlyBackground,
        contentWindowInsets = if (isPlayerRoute) {
            WindowInsets(0, 0, 0, 0)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        bottomBar = {
            if (showBottomBar) {
                FloatingBottomNavigation(
                    destinations = destinations,
                    selectedRoute = currentRoute,
                    onSelect = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo("Home screen") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "Splash",
            modifier = Modifier
                .fillMaxSize()
                .then(if (isPlayerRoute) Modifier else Modifier.padding(innerPadding))
        ) {
            composable("Splash") {
                SplashScreen(navController = navController)
            }
            composable("Banner Screen") {
                bannerscreen(navController = navController)
            }
            composable("Home screen") {
                homescreen(
                    navController = navController,
                    movieViewModel = movieViewModel,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme
                )
            }
            composable("Search screen") {
                SearchScreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable("Watchlist screen") {
                FavoritesScreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable("Downloads screen") {
                DownloadsScreen(navController = navController)
            }
            composable(
                route = "Details screen/{type}/{id}?title={title}&poster={poster}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType; defaultValue = "movie" },
                    navArgument("id") { type = NavType.IntType },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("poster") { type = NavType.StringType; defaultValue = "" }
                ),
                deepLinks = listOf(
                    navDeepLink { uriPattern = "owly://details/{type}/{id}?title={title}&poster={poster}" }
                )
            ) { entry ->
                DetailsScreen(
                    navController = navController,
                    type = entry.arguments?.getString("type") ?: "movie",
                    id = entry.arguments?.getInt("id") ?: 0,
                    movieViewModel = movieViewModel,
                    fallbackTitle = entry.arguments?.getString("title").orEmpty(),
                    fallbackPoster = entry.arguments?.getString("poster").orEmpty()
                )
            }
            composable(
                route = "Person screen/{personId}/{role}",
                arguments = listOf(
                    navArgument("personId") { type = NavType.StringType },
                    navArgument("role") { type = NavType.StringType; defaultValue = "cast" }
                )
            ) { entry ->
                PersonScreen(
                    navController = navController,
                    personId = entry.arguments?.getString("personId").orEmpty(),
                    role = entry.arguments?.getString("role") ?: "cast",
                    movieViewModel = movieViewModel
                )
            }
            composable("Player screen") {
                val sourceEntry = navController.previousBackStackEntry
                PlayerScreen(
                    navController = navController,
                    encodedTitle = sourceEntry?.savedStateHandle?.get<String>("owly_player_title").orEmpty(),
                    encodedUrl = sourceEntry?.savedStateHandle?.get<String>("owly_player_url").orEmpty(),
                    availableSourcesJson = sourceEntry?.savedStateHandle?.get<String>("owly_player_sources").orEmpty(),
                    isDarkTheme = isDarkTheme,
                    isOfflinePlayback = sourceEntry?.savedStateHandle?.get<Boolean>("owly_player_offline") == true,
                    episodeTrackingJson = sourceEntry?.savedStateHandle?.get<String>("owly_episode_tracking").orEmpty(),
                    movieViewModel = movieViewModel
                )
            }
        }
    }
}

@Composable
private fun FloatingBottomNavigation(
    destinations: List<MainDestination>,
    selectedRoute: String?,
    onSelect: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
            .padding(top = 7.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(25.dp),
            color = OwlySurface,
            contentColor = OwlyInk,
            shadowElevation = 12.dp,
            tonalElevation = 3.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, OwlyLine.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                destinations.forEach { destination ->
                    val selected = destination.route == selectedRoute
                    val indicatorColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        label = "navigation-indicator"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(19.dp))
                            .clickable { onSelect(destination.route) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            color = indicatorColor,
                            shape = CircleShape
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 58.dp, height = 34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(
                                        if (selected) destination.selectedIcon else destination.normalIcon
                                    ),
                                    contentDescription = destination.label,
                                    // Keep the 128px source artwork crisp, but render it at a
                                    // standard compact bottom-navigation icon size.
                                    modifier = Modifier.size(24.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                        Text(
                            text = destination.label,
                            color = if (selected) OwlyInk else OwlyMuted,
                            fontSize = 10.sp,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        }
    }
}
