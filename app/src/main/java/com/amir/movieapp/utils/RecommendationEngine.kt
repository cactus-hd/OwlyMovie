package com.amir.movieapp.utils

import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.isAllowedCatalogueItem

/** Simple, deterministic genre-overlap recommender. */
object RecommendationEngine {
    fun recommend(
        lastWatched: Movie?,
        candidates: List<Movie>,
        limit: Int = 14
    ): List<Movie> {
        if (lastWatched == null || limit <= 0) return emptyList()
        val watchedKey = "${lastWatched.type}_${lastWatched.id}"
        val watchedGenreIds = lastWatched.genres.orEmpty().mapTo(mutableSetOf()) { it.id }.filterTo(mutableSetOf()) { it > 0 }
        if (watchedGenreIds.isEmpty()) return emptyList()

        return candidates
            .asSequence()
            .filter { it.isAllowedCatalogueItem() && it.id > 0 && it.title.isNotBlank() }
            .distinctBy { "${it.type}_${it.id}" }
            .filter { "${it.type}_${it.id}" != watchedKey }
            .map { movie ->
                val commonGenres = movie.genres.orEmpty().count { it.id in watchedGenreIds && it.id > 0 }
                movie to commonGenres
            }
            .filter { (_, overlap) -> overlap > 0 }
            .sortedWith(
                compareByDescending<Pair<Movie, Int>> { it.second }
                    .thenByDescending { it.first.imdb.takeIf(Double::isFinite) ?: 0.0 }
                    .thenByDescending { it.first.year }
            )
            .take(limit)
            .map { it.first }
            .toList()
    }
}
