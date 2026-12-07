package com.amir.movieapp.domain

import com.amir.movieapp.models.Details
import com.amir.movieapp.models.MoviesList
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface Apiinterface {
    @GET("movies")
    suspend fun getMovies(
        @Query("page")page: Int
    ): retrofit2.Response<MoviesList>


    @GET("movies/{movie_id}")
    suspend fun getDetailsById(
        @Path("movie_id")id: Int
    ):retrofit2.Response<Details>

}
