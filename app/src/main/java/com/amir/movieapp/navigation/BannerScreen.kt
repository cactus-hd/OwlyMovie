package com.amir.movieapp.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.amir.movieapp.R
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk

@Composable
fun bannerscreen(navController: NavController) {
    Column(
        modifier = Modifier.fillMaxSize().background(OwlyBackground).padding(vertical = 42.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Welcome to Owly Movie", style = MaterialTheme.typography.headlineLarge, color = OwlyInk)
        Spacer(Modifier.height(12.dp))
        Text("Discover stories worth staying in for.", style = MaterialTheme.typography.bodyMedium, color = OwlyAccent)
        Spacer(Modifier.height(24.dp))
        LoaderAnimation(modifier = Modifier.size(320.dp), anim = R.raw.sleeping)
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = {
                    navController.navigate("Home screen") {
                        popUpTo("Banner Screen") { inclusive = true }
                        launchSingleTop = true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OwlyInk),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Start exploring", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
