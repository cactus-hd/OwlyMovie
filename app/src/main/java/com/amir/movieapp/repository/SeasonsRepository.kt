package com.amir.movieapp.repository

import com.amir.movieapp.models.Episode
import com.amir.movieapp.models.Season
import com.amir.movieapp.models.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class SeasonsRepository : BaseRepository() {
    private val BASE_URL = "https://server-hi-speed-iran.info/api/season/by/serie"

    suspend fun getSeasons(seriesId: Int): List<Season> = try {
        getSeasonsStrict(seriesId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }

    /** Strict variant for background release checks: network/API failures must not look like
     * a successful empty season list, otherwise reminders could lose their baseline. */
    suspend fun getSeasonsStrict(seriesId: Int): List<Season> {
        require(seriesId > 0) { "Invalid series id" }
        return withContext(Dispatchers.IO) {
            val url = "$BASE_URL/$seriesId/$API_KEY/"
            val jsonData = executeRequest(url) { Request.Builder().url(it).build() }
            parseSeasons(jsonData)
        }
    }

    private fun parseSeasons(jsonData: String): List<Season> {
        val seasons = mutableListOf<Season>()
        val jsonArray = JSONArray(jsonData)
        for (i in 0 until jsonArray.length()) {
            try {
                val seasonObj = jsonArray.getJSONObject(i)
                val season = parseSeason(seasonObj)
                seasons.add(season)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                continue
            }
        }
        return seasons
    }

    private fun parseSeason(seasonObj: JSONObject): Season {
        return Season(
            id = seasonObj.optInt("id", 0),
            title = seasonObj.optString("title", "Unknown Season"),
            episodes = try {
                parseEpisodes(seasonObj.getJSONArray("episodes"))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                emptyList()
            }
        )
    }

    private fun parseEpisodes(episodesArray: JSONArray): List<Episode> {
        val episodes = mutableListOf<Episode>()
        for (i in 0 until episodesArray.length()) {
            try {
                val episodeObj = episodesArray.getJSONObject(i)
                episodes.add(
                    Episode(
                        id = episodeObj.optInt("id", 0),
                        title = episodeObj.optString("title", "Episode ${i + 1}"),
                        description = episodeObj.optString("description", ""),
                        duration = if (episodeObj.has("duration") && !episodeObj.isNull("duration")) episodeObj.optString("duration", "").takeIf { it.isNotEmpty() && it != "null" } else null,
                        image = episodeObj.optString("image", ""),
                        sources = try {
                            parseSources(episodeObj.getJSONArray("sources"))
                        } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                            emptyList()
                        }
                    )
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                continue
            }
        }
        return episodes
    }

    private fun parseSources(sourcesArray: JSONArray): List<Source> {
        val sources = mutableListOf<Source>()
        for (i in 0 until sourcesArray.length()) {
            try {
                val sourceObj = sourcesArray.getJSONObject(i)
                sources.add(
                    Source(
                        id = sourceObj.optInt("id", 0),
                        quality = sourceObj.optString("quality", "Unknown"),
                        type = sourceObj.optString("type", "Unknown"),
                        url = sourceObj.optString("url", "")
                    )
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                continue
            }
        }
        return sources
    }
}
