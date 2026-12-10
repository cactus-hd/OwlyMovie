package com.amir.movieapp.viewModel

import com.amir.movieapp.models.MoviesList
import com.amir.movieapp.utils.RetrofitInstance

class Repository {

    suspend fun getMovieList(page: Int): retrofit2.Response<MoviesList>{
        return RetrofitInstance.api.getMovies(page)
    }
}
