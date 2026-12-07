package com.amir.movieapp.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun navigation() {

    val navController = rememberNavController()

    NavHost(navController, startDestination = "Splash") {

        composable("Splash") {
            SplashScreen(navController = navController)
        }

        composable("Banner Screen") {
            bannerscreen(navController)
        }
        composable("Home screen") {
            homescreen(navController)
        }
        composable("Favorites screen") {
            FavoritesScreen(navController)
        }
        composable(
            "Details screen/{id}",
            arguments = listOf(
                navArgument("id") {
                    type = NavType.IntType
                }
            )
        ) { id ->
            id.arguments?.getInt("id")?.let { id1 ->
                DetailsScreen(id = id1)
            }
        }
    }
}
