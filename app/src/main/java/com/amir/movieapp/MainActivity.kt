package com.amir.movieapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import com.amir.movieapp.navigation.navigation
import com.amir.movieapp.ui.theme.MovieappTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val preferences = remember {
                getSharedPreferences("owly_preferences", MODE_PRIVATE)
            }
            var isDarkTheme by rememberSaveable {
                mutableStateOf(preferences.getBoolean("dark_theme", false))
            }

            MovieappTheme(darkTheme = isDarkTheme) {
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    navigation(
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = {
                            val nextTheme = !isDarkTheme
                            isDarkTheme = nextTheme
                            preferences.edit().putBoolean("dark_theme", nextTheme).apply()
                        }
                    )
                }
            }
        }
    }
}
