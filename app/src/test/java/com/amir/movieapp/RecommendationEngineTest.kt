package com.amir.movieapp

import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import com.amir.movieapp.utils.RecommendationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val action = Genre(1, "Action")
    private val drama = Genre(2, "Drama")
    private val comedy = Genre(3, "Comedy")

    @Test
    fun `prefers candidates with more shared genres`() {
        val lastWatched = Movie(id = 10, type = "movie", title = "Watched", genres = listOf(action, drama))
        val oneMatch = Movie(id = 11, type = "movie", title = "One match", genres = listOf(action), imdb = 9.8)
        val twoMatches = Movie(id = 12, type = "serie", title = "Two matches", genres = listOf(action, drama), imdb = 7.0)

        val result = RecommendationEngine.recommend(lastWatched, listOf(oneMatch, twoMatches))

        assertEquals(listOf(twoMatches, oneMatch), result)
    }

    @Test
    fun `excludes the watched title and duplicate catalogue entries`() {
        val watched = Movie(id = 10, type = "serie", title = "Watched", genres = listOf(action))
        val sameTitle = watched.copy()
        val candidate = Movie(id = 11, type = "serie", title = "Candidate", genres = listOf(action, comedy))

        val result = RecommendationEngine.recommend(watched, listOf(sameTitle, candidate, candidate))

        assertEquals(listOf(candidate), result)
    }

    @Test
    fun `returns no recommendations when watched title has no genres`() {
        val watched = Movie(id = 10, type = "movie", title = "Unknown genres")
        val candidate = Movie(id = 11, type = "movie", title = "Candidate", genres = listOf(action))

        assertTrue(RecommendationEngine.recommend(watched, listOf(candidate)).isEmpty())
    }
}
