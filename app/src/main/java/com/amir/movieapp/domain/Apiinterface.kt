package com.amir.movieapp.domain

import com.amir.movieapp.models.MoviesList
import retrofit2.http.GET
import retrofit2.http.Query

interface Apiinterface {
    @GET("movies")
    suspend fun getMovies(
        @Query("page")page: Int
    ): retrofit2.Response<MoviesList>

}
