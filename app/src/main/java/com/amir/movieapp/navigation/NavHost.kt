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
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
    val icon: ImageVector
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
        MainDestination("Home screen", "Home", Icons.Rounded.Home),
        MainDestination("Search screen", "Search", Icons.Rounded.Search),
        MainDestination("Favorites screen", "My List", Icons.Rounded.Favorite),
        MainDestination("Downloads screen", "Downloads", Icons.Rounded.Download)
    )
    val showBottomBar = destinations.any { it.route == currentRoute }
    val isPlayerRoute = currentRoute == "Player screen"

    Scaffold(
        containerColor = OwlyBackground,
        // Browsing screens use Material 3's standard insets. The player opts out
        // because it handles immersive system bars itself.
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
            composable("Favorites screen") {
                FavoritesScreen(navController = navController, movieViewModel = movieViewModel)
            }
            composable("Downloads screen") {
                DownloadsScreen(navController = navController)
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
            // The complete stream URL is passed through SavedStateHandle rather than
            // embedding it in a navigation route (stream URLs often contain query strings).
            composable("Player screen") {
                val sourceEntry = navController.previousBackStackEntry
                PlayerScreen(
                    navController = navController,
                    encodedTitle = sourceEntry?.savedStateHandle?.get<String>("owly_player_title").orEmpty(),
                    encodedUrl = sourceEntry?.savedStateHandle?.get<String>("owly_player_url").orEmpty(),
                    availableSourcesJson = sourceEntry?.savedStateHandle?.get<String>("owly_player_sources").orEmpty(),
                    isDarkTheme = isDarkTheme,
                    isOfflinePlayback = sourceEntry?.savedStateHandle?.get<Boolean>("owly_player_offline") == true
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
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) OwlyAccent else OwlyMuted,
                        label = "navigation-content"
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
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp)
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
