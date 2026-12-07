package com.amir.movieapp.repository

import com.amir.movieapp.models.Genre
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray

class GenreRepository : BaseRepository() {
    private val GENRE_URL = "https://server-hi-speed-iran.info/api/genre/all"

    suspend fun getGenres(): List<Genre> {
        return withContext(Dispatchers.IO) {
            try {
                val url = "$GENRE_URL/$API_KEY"
                val jsonData = executeRequest(url) { Request.Builder().url(it).build() }
                parseGenres(jsonData)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    private fun parseGenres(jsonData: String): List<Genre> {
        val genres = mutableListOf<Genre>()
        val jsonArray = JSONArray(jsonData)
        for (i in 0 until jsonArray.length()) {
            try {
                val genreObj = jsonArray.getJSONObject(i)
                val genre = Genre(
                    id = genreObj.optInt("id", 0),
                    title = genreObj.optString("title", "Unknown")
                )
                genres.add(genre)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                continue
            }
        }
        return genres.sortedBy { it.title }
    }
}
