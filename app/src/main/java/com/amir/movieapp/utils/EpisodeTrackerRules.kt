package com.amir.movieapp.utils

/** Pure rules shared by progress storage, the episode list and release checks. */
object EpisodeTrackerRules {
    const val COMPLETION_THRESHOLD = 0.90f

    fun isCompleted(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0L && positionMs.coerceAtLeast(0L).toDouble() / durationMs.toDouble() >= COMPLETION_THRESHOLD

    fun newEpisodeKeys(current: Set<String>, previouslyKnown: Set<String>): Set<String> =
        current - previouslyKnown

    /** Preserve every previously seen key across temporary or partial catalogue responses. */
    fun mergeKnownKeys(previouslyKnown: Set<String>, latest: Set<String>): Set<String> =
        previouslyKnown + latest

    /** Reject an asynchronous checkpoint that was captured before a newer saved action. */
    fun shouldAcceptCheckpoint(
        previousUpdatedAtMs: Long,
        capturedAtMs: Long,
        completed: Boolean = false
    ): Boolean = capturedAtMs > previousUpdatedAtMs || (completed && capturedAtMs == previousUpdatedAtMs)

    /** Preserve a known duration when Media3 briefly reports TIME_UNSET/zero. */
    fun effectiveDuration(incomingDurationMs: Long, previousDurationMs: Long?): Long =
        (incomingDurationMs.takeIf { it > 0L } ?: previousDurationMs ?: 0L).coerceAtLeast(0L)

    /** Ignore an empty first callback before the player has resolved its timeline. */
    fun shouldPersistCheckpoint(
        positionMs: Long,
        durationMs: Long,
        hasPreviousProgress: Boolean,
        completed: Boolean
    ): Boolean =
        positionMs > 0L || durationMs > 0L || hasPreviousProgress || completed

    /**
     * Picks the most recently resumed playable episode. If none is in progress,
     * returns the first playable, un-watched episode in catalogue order. When
     * [allowReplay] is true, the first playable episode is returned after the
     * whole series has been completed; otherwise null means "all caught up".
     */
    fun chooseNextEpisodeIndex(
        playable: List<Boolean>,
        watched: List<Boolean>,
        positionsMs: List<Long>,
        updatedAtMs: List<Long>,
        allowReplay: Boolean = false
    ): Int? {
        val size = minOf(playable.size, watched.size, positionsMs.size, updatedAtMs.size)
        if (size == 0) return null
        val inProgress = (0 until size)
            .filter { index -> playable[index] && !watched[index] && positionsMs[index] > 0L }
            .maxWithOrNull(compareBy<Int> { updatedAtMs[it] }.thenByDescending { it })
        if (inProgress != null) return inProgress
        val firstUnwatched = (0 until size).firstOrNull { playable[it] && !watched[it] }
        if (firstUnwatched != null) return firstUnwatched
        return if (allowReplay) (0 until size).firstOrNull { playable[it] } else null
    }

    fun stableSeasonKey(seasonId: Int, seasonNumber: Int, seasonTitle: String): String {
        if (seasonId > 0) return "season:$seasonId"
        val titlePart = seasonTitle.trim().lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')
        return "season:${seasonNumber.coerceAtLeast(1)}:${titlePart.ifBlank { "season" }}"
    }

    fun newSeasonKeys(current: Set<String>, previouslyKnown: Set<String>): Set<String> =
        current - previouslyKnown

    fun stableKey(
        seriesId: Int,
        seasonId: Int,
        episodeId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String
    ): String {
        val seasonPart = if (seasonId > 0) "s$seasonId" else "sn${seasonNumber.coerceAtLeast(1)}"
        val episodePart = if (episodeId > 0) "e$episodeId" else {
            val titlePart = episodeTitle.trim().lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "-").take(48)
            "n${episodeNumber.coerceAtLeast(1)}-${titlePart.ifBlank { "episode" }}"
        }
        return "$seriesId:$seasonPart:$episodePart"
    }
}
