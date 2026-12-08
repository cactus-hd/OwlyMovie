package com.amir.movieapp.utils

import android.content.Context
import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import org.json.JSONArray
import org.json.JSONObject

/** Persists the most recently played movie/series locally for personalized recommendations. */
object LastWatchedManager {
    private const val PREF_NAME = "owly_recommendations"
    private const val KEY_LAST_WATCHED = "last_watched_title"
    private val lock = Any()

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, movie: Movie): Boolean = synchronized(lock) {
        if (movie.id <= 0 || movie.title.isBlank() || movie.title == "Title unavailable" ||
            movie.type !in setOf("movie", "serie")
        ) return@synchronized false

        val json = movie.toCompactJson().toString()
        runCatching {
            preferences(context).edit().putString(KEY_LAST_WATCHED, json).apply()
        }.isSuccess
    }

    fun load(context: Context): Movie? = synchronized(lock) {
        val raw = runCatching { preferences(context).getString(KEY_LAST_WATCHED, null) }.getOrNull()
            ?: return@synchronized null
        runCatching { JSONObject(raw).toMovie() }.getOrNull()
    }

    private fun Movie.toCompactJson() = JSONObject().apply {
        put("id", id)
        put("type", type)
        put("title", title)
        put("description", description)
        put("year", year)
        put("imdb", imdb.takeIf { it.isFinite() } ?: 0.0)
        put("image", image)
        put("cover", cover)
        put("genres", JSONArray().apply {
            genres.orEmpty().forEach { genre ->
                put(JSONObject().put("id", genre.id).put("title", genre.title))
            }
        })
    }

    private fun JSONObject.toMovie(): Movie {
        val itemType = optString("type", "")
        require(itemType == "movie" || itemType == "serie")
        val parsedGenres = optJSONArray("genres")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val genreId = item.optInt("id", 0)
                    val genreTitle = item.optString("title", "")
                    if (genreId > 0 || genreTitle.isNotBlank()) add(Genre(genreId, genreTitle))
                }
            }
        }.orEmpty()

        return Movie(
            id = optInt("id", 0),
            type = itemType,
            title = optString("title", ""),
            description = optString("description", ""),
            year = optInt("year", 0),
            imdb = optDouble("imdb", 0.0).let { if (it.isFinite()) it else 0.0 },
            image = optString("image", ""),
            cover = optString("cover", ""),
            genres = parsedGenres
        ).also { require(it.id > 0 && it.title.isNotBlank()) }
    }
}
