package com.amir.movieapp.navigation

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.amir.movieapp.R
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import kotlinx.coroutines.delay

internal const val OWLY_PREFERENCES = "owly_preferences"
internal const val HAS_SEEN_BANNER = "has_seen_banner"

@Composable
fun SplashScreen(navController: NavHostController) {
    val context = LocalContext.current
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(650))
        delay(850)
        val hasSeenBanner = context.getSharedPreferences(OWLY_PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(HAS_SEEN_BANNER, false)
        navController.navigate(if (hasSeenBanner) "Home screen" else "Banner Screen") {
            popUpTo("Splash") { inclusive = true }
            launchSingleTop = true
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(OwlyBackground),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.owly_logo),
            contentDescription = "Owly Movie logo",
            modifier = Modifier.size(156.dp)
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = "owly movie",
            modifier = Modifier.alpha(alpha.value),
            style = MaterialTheme.typography.displayMedium,
            color = OwlyInk
        )
        Text(
            text = "Your next story starts here",
            modifier = Modifier.alpha(alpha.value),
            fontSize = 14.sp,
            color = OwlyAccent
        )
    }
}

@Composable
fun LoaderAnimation(modifier: Modifier, anim: Int) {
    val composition by rememberLottieComposition(spec = LottieCompositionSpec.RawRes(anim))
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = modifier
    )
}
