package com.amir.movieapp.utils

import android.content.Context
import android.content.SharedPreferences
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.isAllowedCatalogueItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object FavoriteManager {
    private const val PREF_NAME = "movie_favorites_pref"
    private const val KEY_FAVORITES = "favorite_movies"
    private val gson = Gson()

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getFavorites(context: Context): List<Movie> {
        val json = getPrefs(context).getString(KEY_FAVORITES, null) ?: return emptyList()
        val type = object : TypeToken<List<Movie>>() {}.type
        return try {
            (gson.fromJson<List<Movie>>(json, type) ?: emptyList()).filter { it.isAllowedCatalogueItem() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun isFavorite(context: Context, movieId: Int, type: String? = null): Boolean {
        return getFavorites(context).any { favorite ->
            favorite.id == movieId && (type == null || favorite.type == type)
        }
    }

    fun toggleFavorite(context: Context, movie: Movie): Boolean {
        if (!movie.isAllowedCatalogueItem()) return false
        val currentList = getFavorites(context).toMutableList()
        val existingIndex = currentList.indexOfFirst {
            it.id == movie.id && it.type == movie.type
        }
        val isNowFavorite = if (existingIndex >= 0) {
            currentList.removeAt(existingIndex)
            false
        } else {
            currentList.add(movie)
            true
        }
        val json = gson.toJson(currentList)
        getPrefs(context).edit().putString(KEY_FAVORITES, json).apply()
        return isNowFavorite
    }
}
