package com.amir.movieapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amir.movieapp.models.Movie
import com.amir.movieapp.utils.CustomCollectionManager
import com.amir.movieapp.utils.WatchlistManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomCollectionManagerTest {
    @Test
    fun collectionLifecyclePersistsAndKeepsMembershipIndependent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("owly_custom_collections", 0).edit().clear().commit()
        context.getSharedPreferences("movie_favorites_pref", 0).edit().clear().commit()

        val movie = Movie(
            id = 42,
            type = "movie",
            title = "A Test Film",
            year = 2024,
            imdb = 8.1,
            image = "https://example.com/poster.jpg"
        )

        val created = CustomCollectionManager.createCollection(context, "  Weekend   films  ")
        assertNotNull(created)
        assertEquals("Weekend films", created!!.name)
        assertNull(CustomCollectionManager.createCollection(context, "weekend films"))

        assertTrue(WatchlistManager.toggleWatchlist(context, movie))
        assertTrue(CustomCollectionManager.toggleMovie(context, created.id, movie))
        val persisted = CustomCollectionManager.getCollection(context, created.id)
        assertNotNull(persisted)
        assertEquals(listOf(movie), persisted!!.movies)

        // Removing a title from Watchlist must not remove it from a custom list.
        assertFalse(WatchlistManager.toggleWatchlist(context, movie))
        assertEquals(listOf(movie), CustomCollectionManager.getCollection(context, created.id)?.movies)

        assertTrue(CustomCollectionManager.renameCollection(context, created.id, "Movie night"))
        assertEquals("Movie night", CustomCollectionManager.getCollection(context, created.id)?.name)

        assertTrue(CustomCollectionManager.removeMovie(context, created.id, movie))
        assertTrue(CustomCollectionManager.getCollection(context, created.id)?.movies.isNullOrEmpty())
        assertFalse(CustomCollectionManager.removeMovie(context, created.id, movie))

        assertTrue(CustomCollectionManager.deleteCollection(context, created.id))
        assertNull(CustomCollectionManager.getCollection(context, created.id))
    }
}
