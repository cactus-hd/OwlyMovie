package com.amir.movieapp.utils

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.amir.movieapp.models.Country
import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.Source
import com.amir.movieapp.models.isAllowedCatalogueItem
import java.util.Locale
import java.util.UUID

/** A user-owned list. Collections are deliberately stored separately from Watchlist. */
data class CustomCollection(
    val id: String,
    val name: String,
    val movies: List<Movie>,
    val updatedAt: Long
)

/**
 * Defensive local persistence for custom collections.
 * A collection has its own stable ID; movie membership is keyed by type + catalogue ID.
 */
object CustomCollectionManager {
    private const val PREFS_NAME = "owly_custom_collections"
    private const val KEY_COLLECTIONS = "collections_v1"
    private const val MAX_COLLECTIONS = 60
    private const val MAX_NAME_LENGTH = 36
    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCollections(context: Context): List<CustomCollection> = synchronized(lock) {
        val raw = runCatching { prefs(context).getString(KEY_COLLECTIONS, null) }.getOrNull()
            ?: return@synchronized emptyList()
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val id = obj.optString("id").trim()
                    val name = normalizeName(obj.optString("name"))
                    if (id.isBlank() || name.isBlank()) continue
                    val movies = obj.optJSONArray("movies").toMovieList()
                    add(
                        CustomCollection(
                            id = id,
                            name = name,
                            movies = movies.distinctBy { movieKey(it.type, it.id) },
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }.distinctBy { it.id }
        }.getOrElse { emptyList() }
    }

    fun getCollection(context: Context, collectionId: String): CustomCollection? =
        getCollections(context).firstOrNull { it.id == collectionId }

    /** Returns null for an invalid name, a duplicate, or the collection limit. */
    fun createCollection(context: Context, name: String): CustomCollection? = synchronized(lock) {
        val normalizedName = normalizeName(name)
        if (normalizedName.isBlank() || getCollections(context).size >= MAX_COLLECTIONS) return@synchronized null
        val current = getCollections(context)
        if (current.any { it.name.equals(normalizedName, ignoreCase = true) }) return@synchronized null
        val collection = CustomCollection(
            id = UUID.randomUUID().toString(),
            name = normalizedName,
            movies = emptyList(),
            updatedAt = System.currentTimeMillis()
        )
        if (persist(context, current + collection)) collection else null
    }

    fun renameCollection(context: Context, collectionId: String, newName: String): Boolean = synchronized(lock) {
        val normalizedName = normalizeName(newName)
        if (normalizedName.isBlank()) return@synchronized false
        val current = getCollections(context)
        if (current.any { it.id != collectionId && it.name.equals(normalizedName, ignoreCase = true) }) {
            return@synchronized false
        }
        val targetIndex = current.indexOfFirst { it.id == collectionId }
        if (targetIndex < 0) return@synchronized false
        val updated = current.toMutableList().apply {
            this[targetIndex] = this[targetIndex].copy(name = normalizedName, updatedAt = System.currentTimeMillis())
        }
        persist(context, updated)
    }

    fun deleteCollection(context: Context, collectionId: String): Boolean = synchronized(lock) {
        val current = getCollections(context)
        if (current.none { it.id == collectionId }) return@synchronized false
        persist(context, current.filterNot { it.id == collectionId })
    }

    /** Returns true when added, false when removed or rejected. */
    fun toggleMovie(context: Context, collectionId: String, movie: Movie): Boolean = synchronized(lock) {
        if (!isValidMovie(movie)) return@synchronized false
        val current = getCollections(context)
        val targetIndex = current.indexOfFirst { it.id == collectionId }
        if (targetIndex < 0) return@synchronized false
        val updated = current.toMutableList()
        val collection = updated[targetIndex]
        val exists = collection.movies.any { it.id == movie.id && it.type == movie.type }
        val nextMovies = if (exists) {
            collection.movies.filterNot { it.id == movie.id && it.type == movie.type }
        } else {
            collection.movies + movie.copy(
                genres = movie.genres.orEmpty(),
                sources = movie.sources.orEmpty(),
                country = movie.country.orEmpty()
            )
        }
        updated[targetIndex] = collection.copy(movies = nextMovies, updatedAt = System.currentTimeMillis())
        if (persist(context, updated)) !exists else false
    }

    fun removeMovie(context: Context, collectionId: String, movie: Movie): Boolean = synchronized(lock) {
        val current = getCollections(context)
        val targetIndex = current.indexOfFirst { it.id == collectionId }
        if (targetIndex < 0) return@synchronized false
        val collection = current[targetIndex]
        val nextMovies = collection.movies.filterNot { it.id == movie.id && it.type == movie.type }
        if (nextMovies.size == collection.movies.size) return@synchronized false
        val updated = current.toMutableList()
        updated[targetIndex] = collection.copy(movies = nextMovies, updatedAt = System.currentTimeMillis())
        persist(context, updated)
    }

    private fun persist(context: Context, collections: List<CustomCollection>): Boolean = runCatching {
        val encoded = JSONArray().apply {
            collections.forEach { collection ->
                put(
                    JSONObject()
                        .put("id", collection.id)
                        .put("name", collection.name)
                        .put("updatedAt", collection.updatedAt)
                        .put("movies", JSONArray().apply { collection.movies.forEach { put(it.toJson()) } })
                )
            }
        }.toString()
        prefs(context).edit().putString(KEY_COLLECTIONS, encoded).commit()
    }.getOrDefault(false)

    private fun normalizeName(value: String): String = value.trim().replace(Regex("\\s+"), " ")
        .take(MAX_NAME_LENGTH)

    private fun isValidMovie(movie: Movie): Boolean =
        movie.id > 0 && movie.title.isNotBlank() && movie.title != "Title unavailable" &&
            movie.type in setOf("movie", "serie") && movie.isAllowedCatalogueItem()

    private fun movieKey(type: String, id: Int) = "${type.lowercase(Locale.ROOT)}_$id"

    private fun Movie.toJson() = JSONObject().apply {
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
            genres.orEmpty().forEach { put(JSONObject().put("id", it.id).put("title", it.title)) }
        })
        put("sources", JSONArray().apply {
            sources.orEmpty().forEach {
                put(JSONObject().put("id", it.id).put("quality", it.quality).put("type", it.type).put("url", it.url))
            }
        })
        put("country", JSONArray().apply {
            country.orEmpty().forEach {
                put(JSONObject().put("id", it.id).put("title", it.title).put("image", it.image))
            }
        })
    }

    private fun JSONArray?.toMovieList(): List<Movie> {
        val array = this ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val movie = runCatching { item.toMovie() }.getOrNull() ?: continue
                if (isValidMovie(movie)) add(movie)
            }
        }
    }

    private fun JSONObject.toMovie(): Movie {
        val contentType = optString("type")
        require(contentType == "movie" || contentType == "serie")
        val genres = optJSONArray("genres").toObjectList().mapNotNull {
            runCatching { Genre(it.optInt("id"), it.optString("title")) }.getOrNull()
        }
        val sources = optJSONArray("sources").toObjectList().mapNotNull {
            runCatching {
                Source(it.optInt("id"), it.optString("quality"), it.optString("type"), it.optString("url"))
            }.getOrNull()
        }
        val countries = optJSONArray("country").toObjectList().mapNotNull {
            runCatching { Country(it.optInt("id"), it.optString("title"), it.optString("image")) }.getOrNull()
        }
        val storedImdb = optDouble("imdb", 0.0).let { if (it.isFinite()) it else 0.0 }
        val storedRating = optDouble("rating", 0.0).let { if (it.isFinite()) it else 0.0 }
        return Movie(
            id = optInt("id"),
            type = contentType,
            title = optString("title"),
            description = optString("description"),
            year = optInt("year"),
            imdb = storedImdb,
            rating = storedRating,
            duration = if (isNull("duration")) null else optString("duration").ifBlank { null },
            image = optString("image"),
            cover = optString("cover"),
            genres = genres,
            sources = sources,
            country = countries
        )
    }

    private fun JSONArray?.toObjectList(): List<JSONObject> {
        val array = this ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) array.optJSONObject(index)?.let(::add)
        }
    }
}
