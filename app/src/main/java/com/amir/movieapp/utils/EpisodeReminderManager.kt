package com.amir.movieapp.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.amir.movieapp.MainActivity
import com.amir.movieapp.R
import com.amir.movieapp.models.Season
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

internal data class FollowedSeries(
    val seriesId: Int,
    val title: String,
    val poster: String,
    val knownEpisodeKeys: Set<String>,
    val knownSeasonKeys: Set<String> = emptySet()
)

/** User-controlled release reminders. A baseline snapshot is saved when the user opts in. */
object EpisodeReminderManager {
    private const val PREFS = "owly_episode_reminders_v1"
    private const val KEY_FOLLOWED = "followed_series"
    private const val UNIQUE_WORK = "owly_episode_release_checks"
    private const val CHANNEL_ID = "owly_new_episodes"
    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isFollowing(context: Context, seriesId: Int): Boolean =
        getFollowed(context).any { it.seriesId == seriesId }

    fun follow(
        context: Context,
        seriesId: Int,
        title: String,
        poster: String,
        seasons: List<Season>
    ): Boolean = synchronized(lock) {
        // Never save an empty baseline: if the season API is still loading, that would
        // incorrectly make every existing episode look new on the first background check.
        if (seriesId <= 0 || title.isBlank() || seasons.isEmpty()) return@synchronized false
        createChannel(context)
        if (!canPostNotifications(context)) return@synchronized false
        val followed = getFollowed(context).associateBy { it.seriesId }.toMutableMap()
        val previous = followed[seriesId]
        // The current catalogue state becomes the baseline. Existing seasons/episodes
        // never trigger an immediate notification when the user first opts in.
        followed[seriesId] = FollowedSeries(
            seriesId = seriesId,
            title = title,
            poster = poster,
            knownEpisodeKeys = episodeKeys(seriesId, seasons),
            knownSeasonKeys = seasonKeys(seasons)
        )
        saveFollowed(context, followed.values.toList())
        if (!schedule(context)) {
            if (previous == null) followed.remove(seriesId) else followed[seriesId] = previous
            saveFollowed(context, followed.values.toList())
            return@synchronized false
        }
        true
    }

    fun unfollow(context: Context, seriesId: Int) = synchronized(lock) {
        val remaining = getFollowed(context).filterNot { it.seriesId == seriesId }
        saveFollowed(context, remaining)
        if (remaining.isEmpty()) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK) }
        }
    }

    internal fun getFollowed(context: Context): List<FollowedSeries> = synchronized(lock) {
        val raw = runCatching { prefs(context).getString(KEY_FOLLOWED, null) }.getOrNull() ?: return@synchronized emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return@synchronized emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optInt("seriesId")
                val title = item.optString("title")
                if (id <= 0 || title.isBlank()) continue
                val keys = item.optJSONArray("knownEpisodeKeys")?.let { keysArray ->
                    buildSet {
                        for (keyIndex in 0 until keysArray.length()) {
                            keysArray.optString(keyIndex).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.orEmpty()
                val seasons = item.optJSONArray("knownSeasonKeys")?.let { seasonArray ->
                    buildSet {
                        for (keyIndex in 0 until seasonArray.length()) {
                            seasonArray.optString(keyIndex).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.orEmpty()
                add(FollowedSeries(id, title, item.optString("poster"), keys, seasons))
            }
        }
    }

    internal fun updateKnownSnapshot(
        context: Context,
        seriesId: Int,
        latestEpisodeKeys: Set<String>,
        latestSeasonKeys: Set<String>
    ) = synchronized(lock) {
        val items = getFollowed(context)
        val current = items.firstOrNull { it.seriesId == seriesId } ?: return@synchronized
        val merged = current.copy(
            knownEpisodeKeys = EpisodeTrackerRules.mergeKnownKeys(current.knownEpisodeKeys, latestEpisodeKeys),
            knownSeasonKeys = EpisodeTrackerRules.mergeKnownKeys(current.knownSeasonKeys, latestSeasonKeys)
        )
        saveFollowed(context, items.map { if (it.seriesId == seriesId) merged else it })
    }

    internal fun episodeKeys(seriesId: Int, seasons: List<Season>): Set<String> = buildSet {
        seasons.forEachIndexed { seasonIndex, season ->
            season.episodes.forEachIndexed { episodeIndex, episode ->
                add(EpisodeTrackerManager.progressKey(
                    seriesId = seriesId,
                    seasonId = season.id,
                    episodeId = episode.id,
                    seasonNumber = seasonIndex + 1,
                    episodeNumber = episodeIndex + 1,
                    episodeTitle = episode.title
                ))
            }
        }
    }

    internal fun seasonKeys(seasons: List<Season>): Set<String> = buildSet {
        seasons.forEachIndexed { index, season ->
            add(EpisodeTrackerRules.stableSeasonKey(season.id, index + 1, season.title))
        }
    }

    internal fun notifyNewContent(
        context: Context,
        series: FollowedSeries,
        newEpisodeTitles: List<String>,
        newSeasonTitles: List<String>
    ): Boolean {
        createChannel(context)
        if (!canPostNotifications(context)) return false

        val hasNewSeason = newSeasonTitles.isNotEmpty()
        val notificationTitle = when {
            hasNewSeason && newEpisodeTitles.isNotEmpty() -> "New season and episodes"
            hasNewSeason -> "New season available"
            newEpisodeTitles.size == 1 -> "New episode available"
            else -> "New episodes available"
        }
        val detailParts = buildList {
            if (newSeasonTitles.isNotEmpty()) add("Season: ${newSeasonTitles.take(2).joinToString(", ")}")
            if (newEpisodeTitles.isNotEmpty()) {
                add("Episodes: ${newEpisodeTitles.take(3).joinToString(", ")}${if (newEpisodeTitles.size > 3) " and ${newEpisodeTitles.size - 3} more" else ""}")
            }
        }
        val details = detailParts.joinToString(" · ").ifBlank { "New episodes are available for ${series.title}." }
        val openSeriesIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(
                "owly://details/serie/${series.seriesId}?title=${Uri.encode(series.title)}&poster=${Uri.encode(series.poster)}"
            )
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            episodeNotificationId(series.seriesId),
            openSeriesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("${series.title}: $notificationTitle")
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(episodeNotificationId(series.seriesId), notification)
            true
        }.getOrDefault(false)
    }

    private fun episodeNotificationId(seriesId: Int): Int = 2_000_000 + (seriesId % 1_000_000)

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "New episodes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Updates when followed TV series add new episodes or seasons."
            }
        )
    }

    private fun saveFollowed(context: Context, items: List<FollowedSeries>) {
        val json = JSONArray().apply {
            items.forEach { item ->
                put(JSONObject().apply {
                    put("seriesId", item.seriesId)
                    put("title", item.title)
                    put("poster", item.poster)
                    put("knownEpisodeKeys", JSONArray(item.knownEpisodeKeys.toList()))
                    put("knownSeasonKeys", JSONArray(item.knownSeasonKeys.toList()))
                })
            }
        }
        prefs(context).edit().putString(KEY_FOLLOWED, json.toString()).apply()
    }

    private fun schedule(context: Context): Boolean {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<EpisodeReleaseReminderWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        return runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
            true
        }.getOrDefault(false)
    }
}
