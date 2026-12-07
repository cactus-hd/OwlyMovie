package com.amir.movieapp.models

enum class FilterType {
    DEFAULT,
    BY_YEAR,
    BY_IMDB
}

enum class ContentType {
    MOVIES,
    SERIES
}

data class Genre(
    val id: Int,
    val title: String
)

data class Source(
    val id: Int,
    val quality: String,
    val type: String,
    val url: String
)

data class Country(
    val id: Int,
    val title: String,
    val image: String
)

data class Movie(
    val id: Int,
    val type: String = "movie",
    val title: String,
    val description: String = "",
    val year: Int = 0,
    val imdb: Double = 0.0,
    val rating: Double = 0.0,
    val duration: String? = null,
    val image: String = "",
    val cover: String = "",
    val genres: List<Genre> = emptyList(),
    val sources: List<Source> = emptyList(),
    val country: List<Country> = emptyList()
)

data class Series(
    val id: Int,
    val type: String = "serie",
    val title: String,
    val description: String = "",
    val year: Int = 0,
    val imdb: Double = 0.0,
    val rating: Double = 0.0,
    val duration: String? = null,
    val image: String = "",
    val cover: String = "",
    val genres: List<Genre> = emptyList(),
    val country: List<Country> = emptyList()
) {
    fun toMovie(): Movie {
        return Movie(
            id = id,
            type = type,
            title = title,
            description = description,
            year = year,
            imdb = imdb,
            rating = rating,
            duration = duration,
            image = image,
            cover = cover,
            genres = genres,
            sources = emptyList(),
            country = country
        )
    }
}

data class Season(
    val id: Int,
    val title: String,
    val episodes: List<Episode> = emptyList()
)

data class Episode(
    val id: Int,
    val title: String,
    val description: String = "",
    val duration: String? = null,
    val image: String = "",
    val sources: List<Source> = emptyList()
)

data class Poster(
    val id: Int,
    val title: String,
    val type: String,
    val description: String = "",
    val year: Int = 0,
    val imdb: Double = 0.0,
    val rating: Double = 0.0,
    val duration: String? = null,
    val image: String = "",
    val cover: String = "",
    val genres: List<Genre> = emptyList(),
    val sources: List<Source> = emptyList(),
    val country: List<Country> = emptyList()
) {
    fun toMovie(): Movie {
        return Movie(
            id = id,
            type = type,
            title = title,
            description = description,
            year = year,
            imdb = imdb,
            rating = rating,
            duration = duration,
            image = image,
            cover = cover,
            genres = genres,
            sources = sources,
            country = country
        )
    }

    fun isMovie(): Boolean = type == "movie"
    fun isSeries(): Boolean = type == "serie"
}

data class SearchResult(
    val posters: List<Poster> = emptyList()
)


/**
 * CCloud sometimes injects promotional/announcement entries with a fake 10/10 IMDb score.
 * Real catalogue titles are kept below 10.0; unknown scores (0.0) remain valid.
 */
fun isAllowedImdbScore(score: Double): Boolean = score.isFinite() && score < 10.0

fun Movie.isAllowedCatalogueItem(): Boolean = isAllowedImdbScore(imdb)
fun Series.isAllowedCatalogueItem(): Boolean = isAllowedImdbScore(imdb)
fun Poster.isAllowedCatalogueItem(): Boolean = isAllowedImdbScore(imdb)
