package com.amir.movieapp.utils

import com.amir.movieapp.domain.Apiinterface
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitInstance {
    val api: Apiinterface by lazy {
        Retrofit.Builder()
            .baseUrl(Util.BaseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(Apiinterface::class.java)
    }
}
