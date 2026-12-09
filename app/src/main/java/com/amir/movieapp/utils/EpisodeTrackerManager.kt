package com.amir.movieapp.utils

import android.content.Context
import com.amir.movieapp.models.Episode
import com.amir.movieapp.models.Season
import org.json.JSONArray
import org.json.JSONObject

/** Stable launch metadata passed from a series episode card to the player. */
data class EpisodeTrackingLaunch(
    val seriesId: Int,
    val seriesTitle: String,
    val seriesPoster: String,
    val seasonId: Int,
    val seasonNumber: Int,
    val seasonTitle: String,
    val episodeId: Int,
    val episodeNumber: Int,
    val episodeTitle: String,
    val progressKey: String
) {
    fun toJson(): String = JSONObject().apply {
        put("seriesId", seriesId)
        put("seriesTitle", seriesTitle)
        put("seriesPoster", seriesPoster)
        put("seasonId", seasonId)
        put("seasonNumber", seasonNumber)
        put("seasonTitle", seasonTitle)
        put("episodeId", episodeId)
        put("episodeNumber", episodeNumber)
        put("episodeTitle", episodeTitle)
        put("progressKey", progressKey)
    }.toString()

    companion object {
        fun fromJson(raw: String?): EpisodeTrackingLaunch? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val json = JSONObject(raw)
                EpisodeTrackingLaunch(
                    seriesId = json.optInt("seriesId"),
                    seriesTitle = json.optString("seriesTitle"),
                    seriesPoster = json.optString("seriesPoster"),
                    seasonId = json.optInt("seasonId"),
                    seasonNumber = json.optInt("seasonNumber"),
                    seasonTitle = json.optString("seasonTitle"),
                    episodeId = json.optInt("episodeId"),
                    episodeNumber = json.optInt("episodeNumber"),
                    episodeTitle = json.optString("episodeTitle"),
                    progressKey = json.optString("progressKey")
                ).takeIf { it.seriesId > 0 && it.progressKey.isNotBlank() }
            }.getOrNull()
        }
    }
}

data class EpisodeProgress(
    val key: String,
    val seriesId: Int,
    val seasonId: Int,
    val episodeId: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String,
    val positionMs: Long,
    val durationMs: Long,
    val watched: Boolean,
    val updatedAt: Long
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Local, offline-first episode progress storage. Writes are small SharedPreferences JSON
 * updates; video position is checkpointed every few seconds by PlayerScreen.
 */
object EpisodeTrackerManager {
    private const val PREFS = "owly_episode_tracker_v1"
    private const val KEY_PROGRESS = "episode_progress"
    private const val MAX_RECORDS = 1_500
    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun progressKey(
        seriesId: Int,
        seasonId: Int,
        episodeId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String
    ): String {
        return EpisodeTrackerRules.stableKey(
            seriesId, seasonId, episodeId, seasonNumber, episodeNumber, episodeTitle
        )
    }

    fun trackingFor(
        seriesId: Int,
        seriesTitle: String,
        seriesPoster: String,
        season: Season,
        seasonNumber: Int,
        episode: Episode,
        episodeNumber: Int
    ) = EpisodeTrackingLaunch(
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        seriesPoster = seriesPoster,
        seasonId = season.id,
        seasonNumber = seasonNumber,
        seasonTitle = season.title.ifBlank { "Season $seasonNumber" },
        episodeId = episode.id,
        episodeNumber = episodeNumber,
        episodeTitle = episode.title,
        progressKey = progressKey(
            seriesId = seriesId,
            seasonId = season.id,
            episodeId = episode.id,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episode.title
        )
    )

    fun getSeriesProgress(context: Context, seriesId: Int): Map<String, EpisodeProgress> = synchronized(lock) {
        readAll(context).filter { it.seriesId == seriesId }.associateBy { it.key }
    }

    fun getProgress(context: Context, key: String): EpisodeProgress? = synchronized(lock) {
        readAll(context).firstOrNull { it.key == key }
    }

    fun recordPlayback(
        context: Context,
        tracking: EpisodeTrackingLaunch,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean = false,
        capturedAtMs: Long = System.currentTimeMillis()
    ) = synchronized(lock) {
        if (tracking.seriesId <= 0 || tracking.progressKey.isBlank()) return@synchronized
        val all = readAll(context).associateBy { it.key }.toMutableMap()
        val previous = all[tracking.progressKey]
        // A delayed IO write from an older five-second checkpoint must never overwrite
        // a newer pause/end checkpoint or a user's manual Watched/Unwatched action.
        if (previous != null && !EpisodeTrackerRules.shouldAcceptCheckpoint(
                previous.updatedAt, capturedAtMs, completed = completed
            )) return@synchronized
        // Media3 may briefly report TIME_UNSET/0 while transitioning between buffering,
        // pause and release callbacks. Never let that transient value erase a duration
        // already captured for this episode.
        val safeDuration = EpisodeTrackerRules.effectiveDuration(durationMs, previous?.durationMs)
        val safePosition = if (safeDuration > 0L) {
            positionMs.coerceIn(0L, safeDuration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        // A completely empty initial callback is not useful progress and should not create
        // a fake history row before Media3 has resolved the media timeline.
        if (!EpisodeTrackerRules.shouldPersistCheckpoint(
                safePosition, safeDuration, hasPreviousProgress = previous != null, completed = completed
            )
        ) return@synchronized
        val reachedEnd = EpisodeTrackerRules.isCompleted(safePosition, safeDuration)
        val watched = previous?.watched == true || completed || reachedEnd
        val savedPosition = if (watched && safeDuration > 0L) safeDuration else safePosition

        all[tracking.progressKey] = EpisodeProgress(
            key = tracking.progressKey,
            seriesId = tracking.seriesId,
            seasonId = tracking.seasonId,
            episodeId = tracking.episodeId,
            seasonNumber = tracking.seasonNumber,
            episodeNumber = tracking.episodeNumber,
            episodeTitle = tracking.episodeTitle,
            positionMs = savedPosition,
            durationMs = safeDuration,
            watched = watched,
            updatedAt = capturedAtMs.coerceAtLeast(previous?.updatedAt ?: 0L)
        )
        writeAll(context, all.values.sortedByDescending { it.updatedAt }.take(MAX_RECORDS))
    }

    fun setWatched(context: Context, tracking: EpisodeTrackingLaunch, watched: Boolean) = synchronized(lock) {
        if (tracking.seriesId <= 0 || tracking.progressKey.isBlank()) return@synchronized
        val all = readAll(context).associateBy { it.key }.toMutableMap()
        val previous = all[tracking.progressKey]
        val actionTimestamp = maxOf(
            System.currentTimeMillis(),
            (previous?.updatedAt ?: 0L).let { if (it == Long.MAX_VALUE) it else it + 1L }
        )
        all[tracking.progressKey] = EpisodeProgress(
            key = tracking.progressKey,
            seriesId = tracking.seriesId,
            seasonId = tracking.seasonId,
            episodeId = tracking.episodeId,
            seasonNumber = tracking.seasonNumber,
            episodeNumber = tracking.episodeNumber,
            episodeTitle = tracking.episodeTitle,
            positionMs = if (watched) (previous?.durationMs ?: 0L) else 0L,
            durationMs = previous?.durationMs ?: 0L,
            watched = watched,
            updatedAt = actionTimestamp
        )
        writeAll(context, all.values.sortedByDescending { it.updatedAt }.take(MAX_RECORDS))
    }

    fun watchedCount(progress: Map<String, EpisodeProgress>): Int = progress.values.count { it.watched }

    private fun readAll(context: Context): List<EpisodeProgress> {
        val raw = runCatching { prefs(context).getString(KEY_PROGRESS, null) }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key")
                val seriesId = item.optInt("seriesId")
                if (key.isBlank() || seriesId <= 0) continue
                add(
                    EpisodeProgress(
                        key = key,
                        seriesId = seriesId,
                        seasonId = item.optInt("seasonId"),
                        episodeId = item.optInt("episodeId"),
                        seasonNumber = item.optInt("seasonNumber", 1).coerceAtLeast(1),
                        episodeNumber = item.optInt("episodeNumber", 1).coerceAtLeast(1),
                        episodeTitle = item.optString("episodeTitle"),
                        positionMs = item.optLong("positionMs").coerceAtLeast(0L),
                        durationMs = item.optLong("durationMs").coerceAtLeast(0L),
                        watched = item.optBoolean("watched"),
                        updatedAt = item.optLong("updatedAt").coerceAtLeast(0L)
                    )
                )
            }
        }
    }

    private fun writeAll(context: Context, progress: Collection<EpisodeProgress>) {
        val json = JSONArray().apply {
            progress.forEach { item ->
                put(JSONObject().apply {
                    put("key", item.key)
                    put("seriesId", item.seriesId)
                    put("seasonId", item.seasonId)
                    put("episodeId", item.episodeId)
                    put("seasonNumber", item.seasonNumber)
                    put("episodeNumber", item.episodeNumber)
                    put("episodeTitle", item.episodeTitle)
                    put("positionMs", item.positionMs)
                    put("durationMs", item.durationMs)
                    put("watched", item.watched)
                    put("updatedAt", item.updatedAt)
                })
            }
        }
        prefs(context).edit().putString(KEY_PROGRESS, json.toString()).apply()
    }
}
