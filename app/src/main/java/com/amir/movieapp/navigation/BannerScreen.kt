package com.amir.movieapp.navigation

import androidx.compose.foundation.Image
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.airbnb.lottie.compose.LottieAnimatable
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.amir.movieapp.R
import java.nio.file.WatchEvent

@Composable
fun bannerscreen(navController: NavController) {
    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF1C1C1C))
            .padding(vertical = 55.dp)
        , horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Welcome, Stranger !",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(modifier = Modifier.height(50.dp))

        val composition by rememberLottieComposition(
            spec = LottieCompositionSpec.RawRes(R.raw.sleeping)
        )

        LottieAnimation(
            composition = composition,
            Modifier.size(500.dp),
            iterations = LottieConstants.IterateForever
        )


        Column(modifier = Modifier.fillMaxSize(),verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally) {


            Button(
                {
                    navController.navigate("Home screen")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 17.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE5E5E5)
                ),
                shape = RoundedCornerShape(20.dp)

            ) {
                Text("Get in",
                    color = Color.Black,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(8.dp)

                    )
            }

        }


    }

}