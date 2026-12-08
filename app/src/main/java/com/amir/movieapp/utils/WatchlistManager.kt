package com.amir.movieapp.utils

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.amir.movieapp.models.Country
import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.Source
import com.amir.movieapp.models.isAllowedCatalogueItem

/**
 * Small, defensive local persistence for the user's watch-later list.
 * The preference keys intentionally remain compatible with the previous
 * saved-list implementation so existing saved titles are migrated in place.
 */
object WatchlistManager {
    private const val PREF_NAME = "movie_favorites_pref"
    private const val KEY_WATCHLIST = "favorite_movies"
    private val lock = Any()

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getWatchlist(context: Context): List<Movie> = synchronized(lock) {
        val raw = runCatching { preferences(context).getString(KEY_WATCHLIST, null) }.getOrNull()
            ?: return@synchronized emptyList()
        try {
            val json = JSONArray(raw)
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.optJSONObject(index) ?: continue
                    val movie = runCatching { item.toMovie() }.getOrNull() ?: continue
                    if (movie.id > 0 && movie.title.isNotBlank() && movie.isAllowedCatalogueItem()) {
                        add(movie)
                    }
                }
            }.distinctBy { "${it.type}_${it.id}" }
        } catch (_: Exception) {
            // A malformed old preference must never take down app startup.
            emptyList()
        }
    }

    fun isInWatchlist(context: Context, movieId: Int, type: String? = null): Boolean =
        getWatchlist(context).any { it.id == movieId && (type == null || it.type == type) }

    /** Returns true when the title was added, false when it was removed/invalid. */
    fun toggleWatchlist(context: Context, movie: Movie): Boolean = synchronized(lock) {
        if (movie.id <= 0 || movie.title.isBlank() || movie.title == "Title unavailable" ||
            movie.type !in setOf("movie", "serie") || !movie.isAllowedCatalogueItem()
        ) {
            return@synchronized false
        }

        val current = getWatchlist(context).toMutableList()
        val existingIndex = current.indexOfFirst { it.id == movie.id && it.type == movie.type }
        val added = if (existingIndex >= 0) {
            current.removeAt(existingIndex)
            false
        } else {
            current.add(movie.copy(
                genres = movie.genres.orEmpty(),
                sources = movie.sources.orEmpty(),
                country = movie.country.orEmpty()
            ))
            true
        }

        val encoded = runCatching {
            JSONArray().apply { current.forEach { put(it.toJson()) } }.toString()
        }.getOrNull() ?: return@synchronized false
        runCatching { preferences(context).edit().putString(KEY_WATCHLIST, encoded).apply() }
            .getOrElse { return@synchronized false }
        added
    }

    private fun Movie.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type)
        put("title", title)
        put("description", description)
        put("year", year)
        put("imdb", if (imdb.isFinite()) imdb else 0.0)
        put("rating", if (rating.isFinite()) rating else 0.0)
        put("duration", duration ?: JSONObject.NULL)
        put("image", image)
        put("cover", cover)
        put("genres", JSONArray().apply {
            genres.orEmpty().forEach { genre ->
                put(JSONObject().put("id", genre.id).put("title", genre.title))
            }
        })
        put("sources", JSONArray().apply {
            sources.orEmpty().forEach { source ->
                put(JSONObject()
                    .put("id", source.id)
                    .put("quality", source.quality)
                    .put("type", source.type)
                    .put("url", source.url))
            }
        })
        put("country", JSONArray().apply {
            country.orEmpty().forEach { countryItem ->
                put(JSONObject()
                    .put("id", countryItem.id)
                    .put("title", countryItem.title)
                    .put("image", countryItem.image))
            }
        })
    }

    private fun JSONObject.toMovie(): Movie {
        val contentType = stringValue("type")
        require(contentType == "movie" || contentType == "serie") { "Unknown catalogue item type" }
        val genres = arrayValue("genres").mapNotNull { item ->
            runCatching { Genre(item.optInt("id"), item.stringValue("title")) }.getOrNull()
        }
        val sources = arrayValue("sources").mapNotNull { item ->
            runCatching {
                Source(
                    id = item.optInt("id"),
                    quality = item.stringValue("quality"),
                    type = item.stringValue("type"),
                    url = item.stringValue("url")
                )
            }.getOrNull()
        }
        val countries = arrayValue("country").mapNotNull { item ->
            runCatching {
                Country(
                    id = item.optInt("id"),
                    title = item.stringValue("title"),
                    image = item.stringValue("image")
                )
            }.getOrNull()
        }
        val storedImdb = optDouble("imdb", 0.0).let { if (it.isFinite()) it else 0.0 }
        val storedRating = optDouble("rating", 0.0).let { if (it.isFinite()) it else 0.0 }

        return Movie(
            id = optInt("id"),
            type = contentType,
            title = stringValue("title"),
            description = stringValue("description"),
            year = optInt("year"),
            imdb = storedImdb,
            rating = storedRating,
            duration = if (isNull("duration")) null else stringValue("duration").ifBlank { null },
            image = stringValue("image"),
            cover = stringValue("cover"),
            genres = genres,
            sources = sources,
            country = countries
        )
    }

    private fun JSONObject.arrayValue(key: String): List<JSONObject> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(::add)
            }
        }
    }

    private fun JSONObject.stringValue(key: String): String =
        if (isNull(key)) "" else optString(key, "")
}
