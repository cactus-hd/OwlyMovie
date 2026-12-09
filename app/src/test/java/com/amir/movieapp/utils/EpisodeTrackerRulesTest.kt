package com.amir.movieapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeTrackerRulesTest {
    @Test fun completionRequiresNinetyPercentOrMore() {
        assertFalse(EpisodeTrackerRules.isCompleted(89_999, 100_000))
        assertTrue(EpisodeTrackerRules.isCompleted(90_000, 100_000))
        assertFalse(EpisodeTrackerRules.isCompleted(10_000, 0))
    }

    @Test fun episodeIdentityUsesStableApiIdsWhenAvailable() {
        assertEquals(
            "42:s7:e905",
            EpisodeTrackerRules.stableKey(42, 7, 905, 2, 5, "The Example")
        )
    }

    @Test fun episodeIdentityHasDeterministicFallbackWhenApiIdsAreMissing() {
        assertEquals(
            EpisodeTrackerRules.stableKey(42, 0, 0, 2, 5, "A New Episode"),
            EpisodeTrackerRules.stableKey(42, 0, 0, 2, 5, "A New Episode")
        )
        assertTrue(EpisodeTrackerRules.stableKey(42, 0, 0, 2, 5, "A New Episode").startsWith("42:sn2:n5-"))
    }

    @Test fun onlyNewEpisodeKeysAreNotified() {
        assertEquals(setOf("S1:E4", "S2:E1"), EpisodeTrackerRules.newEpisodeKeys(
            current = setOf("S1:E1", "S1:E2", "S1:E4", "S2:E1"),
            previouslyKnown = setOf("S1:E1", "S1:E2")
        ))
    }
    @Test fun seasonIdentityPrefersApiIdAndHasStableFallback() {
        assertEquals("season:81", EpisodeTrackerRules.stableSeasonKey(81, 2, "Season Two"))
        assertEquals("season:2:season-two", EpisodeTrackerRules.stableSeasonKey(0, 2, "Season Two"))
    }

    @Test fun newSeasonDetectionDoesNotNotifyForExistingSeasons() {
        assertEquals(
            setOf("season:3"),
            EpisodeTrackerRules.newSeasonKeys(
                current = setOf("season:1", "season:2", "season:3"),
                previouslyKnown = setOf("season:1", "season:2")
            )
        )
    }

    @Test fun nextEpisodePrefersMostRecentlyResumedPlayableEpisode() {
        assertEquals(
            2,
            EpisodeTrackerRules.chooseNextEpisodeIndex(
                playable = listOf(true, true, true, false),
                watched = listOf(false, false, false, false),
                positionsMs = listOf(0L, 50_000L, 20_000L, 90_000L),
                updatedAtMs = listOf(0L, 100L, 200L, 999L)
            )
        )
    }

    @Test fun nextEpisodeSkipsUnplayableEpisodesAndAlreadyWatchedEpisodes() {
        assertEquals(
            2,
            EpisodeTrackerRules.chooseNextEpisodeIndex(
                playable = listOf(true, false, true, true),
                watched = listOf(true, false, false, false),
                positionsMs = listOf(100L, 0L, 0L, 0L),
                updatedAtMs = listOf(20L, 0L, 0L, 0L)
            )
        )
    }

    @Test fun allWatchedReturnsCaughtUpUnlessReplayIsExplicitlyAllowed() {
        val playable = listOf(true, false, true)
        val watched = listOf(true, false, true)
        val positions = listOf(100L, 0L, 100L)
        val updated = listOf(1L, 0L, 2L)
        assertEquals(null, EpisodeTrackerRules.chooseNextEpisodeIndex(playable, watched, positions, updated))
        assertEquals(0, EpisodeTrackerRules.chooseNextEpisodeIndex(playable, watched, positions, updated, allowReplay = true))
    }

    @Test fun reminderSnapshotNeverForgetsPreviouslySeenEpisodesWhenApiTemporarilyOmitsThem() {
        assertEquals(
            setOf("episode-1", "episode-2", "episode-3"),
            EpisodeTrackerRules.mergeKnownKeys(
                previouslyKnown = setOf("episode-1", "episode-2"),
                latest = setOf("episode-2", "episode-3")
            )
        )
    }

    @Test fun olderAsyncCheckpointCannotOverwriteNewerProgress() {
        assertFalse(EpisodeTrackerRules.shouldAcceptCheckpoint(2_000L, 1_000L))
        assertTrue(EpisodeTrackerRules.shouldAcceptCheckpoint(1_000L, 2_000L))
        assertFalse(EpisodeTrackerRules.shouldAcceptCheckpoint(2_000L, 2_000L))
        // Pause and STATE_ENDED can fire in the same millisecond. The terminal
        // callback must still be allowed to mark the episode complete.
        assertTrue(EpisodeTrackerRules.shouldAcceptCheckpoint(2_000L, 2_000L, completed = true))
    }

    @Test fun noPlayableEpisodesHasNoNextEpisode() {
        assertEquals(
            null,
            EpisodeTrackerRules.chooseNextEpisodeIndex(
                playable = listOf(false, false),
                watched = listOf(false, false),
                positionsMs = listOf(0L, 0L),
                updatedAtMs = listOf(0L, 0L)
            )
        )
    }

    @Test fun zeroDurationCallbackPreservesKnownDuration() {
        assertEquals(2_400_000L, EpisodeTrackerRules.effectiveDuration(0L, 2_400_000L))
        assertEquals(3_600_000L, EpisodeTrackerRules.effectiveDuration(3_600_000L, 2_400_000L))
        assertEquals(0L, EpisodeTrackerRules.effectiveDuration(-1L, null))
    }

    @Test fun emptyInitialPlayerCallbackDoesNotCreateFalseHistory() {
        assertFalse(EpisodeTrackerRules.shouldPersistCheckpoint(0L, 0L, false, false))
        assertTrue(EpisodeTrackerRules.shouldPersistCheckpoint(1L, 0L, false, false))
        assertTrue(EpisodeTrackerRules.shouldPersistCheckpoint(0L, 2_400_000L, false, false))
        assertTrue(EpisodeTrackerRules.shouldPersistCheckpoint(0L, 0L, true, false))
    }

    @Test fun stableEpisodeKeysRemainIsolatedBetweenSeries() {
        val first = EpisodeTrackerRules.stableKey(10, 4, 8, 1, 2, "Pilot")
        val second = EpisodeTrackerRules.stableKey(11, 4, 8, 1, 2, "Pilot")
        assertFalse(first == second)
    }
}
