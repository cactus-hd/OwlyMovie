package com.amir.movieapp.viewModel

import com.amir.movieapp.models.Details
import com.amir.movieapp.models.MoviesList
import com.amir.movieapp.utils.RetrofitInstance
import okhttp3.Response

class Repository {

    suspend fun getMovieList(page: Int): retrofit2.Response<MoviesList>{
        return RetrofitInstance.api.getMovies(page)
    }
    suspend fun getDetailsById(id:Int): retrofit2.Response<Details>{
        return RetrofitInstance.api.getDetailsById(id = id)
    }

}
