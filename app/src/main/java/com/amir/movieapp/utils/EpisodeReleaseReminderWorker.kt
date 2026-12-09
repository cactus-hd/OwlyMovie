package com.amir.movieapp.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.amir.movieapp.repository.SeasonsRepository
import kotlinx.coroutines.CancellationException

class EpisodeReleaseReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val followed = EpisodeReminderManager.getFollowed(applicationContext)
        if (followed.isEmpty()) return Result.success()

        val repository = SeasonsRepository()
        var failedChecks = 0

        for (series in followed) {
            try {
                val seasons = repository.getSeasonsStrict(series.seriesId)
                // An empty response can also be caused by a temporarily incomplete catalogue
                // record; do not erase the baseline or emit notifications from it.
                if (seasons.isEmpty()) {
                    continue
                }
                // Re-read the follow record after the network request. The user may have
                // disabled reminders or reset the baseline while this worker was fetching.
                val latestFollow = EpisodeReminderManager.getFollowed(applicationContext)
                    .firstOrNull { it.seriesId == series.seriesId }
                    ?: continue
                val currentKeys = EpisodeReminderManager.episodeKeys(series.seriesId, seasons)
                val currentSeasonKeys = EpisodeReminderManager.seasonKeys(seasons)
                val newKeys = currentKeys - latestFollow.knownEpisodeKeys
                val newSeasonKeys = EpisodeTrackerRules.newSeasonKeys(currentSeasonKeys, latestFollow.knownSeasonKeys)
                if (newKeys.isNotEmpty() || newSeasonKeys.isNotEmpty()) {
                    val newTitles = buildList {
                        seasons.forEachIndexed { seasonIndex, season ->
                            season.episodes.forEachIndexed { episodeIndex, episode ->
                                val key = EpisodeTrackerManager.progressKey(
                                    seriesId = series.seriesId,
                                    seasonId = season.id,
                                    episodeId = episode.id,
                                    seasonNumber = seasonIndex + 1,
                                    episodeNumber = episodeIndex + 1,
                                    episodeTitle = episode.title
                                )
                                if (key in newKeys) add(episode.title)
                            }
                        }
                    }.distinct()
                    val newSeasonTitles = seasons.mapIndexedNotNull { index, season ->
                        val key = EpisodeTrackerRules.stableSeasonKey(season.id, index + 1, season.title)
                        if (key in newSeasonKeys) season.title.ifBlank { "Season ${index + 1}" } else null
                    }
                    val notified = EpisodeReminderManager.notifyNewContent(
                        applicationContext, latestFollow, newTitles, newSeasonTitles
                    )
                    // Keep the old snapshot when notifications are disabled/permission is
                    // revoked. The newly released content can then be reported if permission
                    // is granted again before the next scheduled check.
                    if (notified) {
                        EpisodeReminderManager.updateKnownSnapshot(
                            applicationContext, latestFollow.seriesId, currentKeys, currentSeasonKeys
                        )
                    }
                } else {
                    EpisodeReminderManager.updateKnownSnapshot(
                        applicationContext, latestFollow.seriesId, currentKeys, currentSeasonKeys
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failedChecks++
            }
        }

        return if (failedChecks > 0) Result.retry() else Result.success()
    }
}
