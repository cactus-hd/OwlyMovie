package com.amir.movieapp.people

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Cast/crew metadata is resolved independently from OWLY's catalogue IDs.
 * The catalogue's integer IDs are never treated as IMDb IDs.
 *
 * Wikidata's Action API performs title/alias search and its SPARQL service supplies
 * credits, person facts and filmography. Catalogue integer IDs are never used as external IDs.
 * Wikidata coverage can be incomplete, so requests fail soft and the UI handles empty results.
 */
class PeopleRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(16, TimeUnit.SECONDS)
        .build()

    private data class CacheEntry<T>(val value: T, val savedAt: Long = System.currentTimeMillis())

    private val titleIdCache = ConcurrentHashMap<String, CacheEntry<WikidataTitleCandidate>>()
    private val creditsCache = ConcurrentHashMap<String, CacheEntry<TitleCredits>>()
    private val personCache = ConcurrentHashMap<String, CacheEntry<PersonProfile>>()
    private val filmographyCache = ConcurrentHashMap<String, CacheEntry<List<FilmographyItem>>>()
    private val collaboratorCache = ConcurrentHashMap<String, CacheEntry<List<PersonCredit>>>()

    @Volatile
    private var wikimediaCooldownUntilMillis: Long = 0L

    suspend fun getTitleCredits(title: String, year: Int, contentType: String): TitleCredits? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val normalizedType = normalizeContentType(contentType)
        val titleKey = "${normalizedType}_${normalizeTitle(cleanTitle)}_$year"

        return withContext(Dispatchers.IO) {
            try {
                val candidate = titleIdCache[titleKey]
                    ?.takeIf { !it.isExpired(TITLE_CACHE_TTL) }
                    ?.value
                    ?: resolveWikidataTitle(cleanTitle, year, normalizedType)?.also {
                        titleIdCache[titleKey] = CacheEntry(it)
                    }
                    ?: return@withContext null

                creditsCache[candidate.wikidataId]
                    ?.takeIf { !it.isExpired(METADATA_CACHE_TTL) }
                    ?.value
                    ?: fetchCredits(candidate)?.also {
                        creditsCache[candidate.wikidataId] = CacheEntry(it)
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun getPersonPage(wikidataId: String, role: String): PersonPageData? {
        val safeId = wikidataId.trim().uppercase()
        if (!WIKIDATA_ID.matches(safeId)) return null

        return withContext(Dispatchers.IO) {
            try {
                val profile = personCache[safeId]
                    ?.takeIf { !it.isExpired(METADATA_CACHE_TTL) }
                    ?.value
                    ?: fetchPerson(safeId)?.also { personCache[safeId] = CacheEntry(it) }
                    ?: return@withContext null

                val filmography = filmographyCache[safeId]
                    ?.takeIf { !it.isExpired(METADATA_CACHE_TTL) }
                    ?.value
                    ?: (fetchFilmography(safeId)?.also { filmographyCache[safeId] = CacheEntry(it) } ?: emptyList())

                val normalizedRole = normalizeRole(role)
                val collaboratorKey = "${safeId}_$normalizedRole"
                val collaborators = collaboratorCache[collaboratorKey]
                    ?.takeIf { !it.isExpired(METADATA_CACHE_TTL) }
                    ?.value
                    ?: (fetchCollaborators(safeId, normalizedRole)?.also {
                        collaboratorCache[collaboratorKey] = CacheEntry(it)
                    } ?: emptyList())

                PersonPageData(profile, filmography, collaborators)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun resolveWikidataTitle(
        title: String,
        year: Int,
        contentType: String
    ): WikidataTitleCandidate? {
        val searchMatches = searchWikidataTitles(title)
        if (searchMatches.isEmpty()) return null

        val values = searchMatches.joinToString(" ") { "wd:${it.wikidataId}" }
        val query = """
            SELECT DISTINCT ?item ?itemLabel ?imdb ?releaseDate ?startDate ?inception ?contentType WHERE {
              VALUES ?item { $values }
              OPTIONAL { ?item wdt:P345 ?imdb }
              OPTIONAL { ?item wdt:P577 ?releaseDate }
              OPTIONAL { ?item wdt:P580 ?startDate }
              OPTIONAL { ?item wdt:P571 ?inception }
              BIND(
                IF(EXISTS { ?item wdt:P31/wdt:P279* wd:Q5398426 }, "series",
                  IF(EXISTS { ?item wdt:P31/wdt:P279* wd:Q11424 }, "movie", "other")
                ) AS ?contentType
              )
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            LIMIT 100
        """.trimIndent()

        val rows = sparqlBindings(query) ?: return null
        val searchOrder = searchMatches.associate { it.wikidataId to it.searchRank }
        val rowsByItem = rows.mapNotNull { row ->
            val qid = row.value("item")?.substringAfterLast('/')?.takeIf(WIKIDATA_ID::matches)
                ?: return@mapNotNull null
            qid to row
        }.groupBy({ it.first }, { it.second })

        val candidates = rowsByItem.mapNotNull { (qid, itemRows) ->
            val itemLabel = itemRows.firstNotNullOfOrNull { it.value("itemLabel") }
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val itemType = itemRows.firstNotNullOfOrNull { it.value("contentType") }
                ?: return@mapNotNull null
            val releaseYears = itemRows.flatMap { row ->
                listOfNotNull(
                    row.value("releaseDate")?.take(4)?.toIntOrNull(),
                    row.value("startDate")?.take(4)?.toIntOrNull(),
                    row.value("inception")?.take(4)?.toIntOrNull()
                )
            }.distinct()
            val matchedYear = if (year > 0) {
                releaseYears.minByOrNull { kotlin.math.abs(it - year) }
            } else {
                releaseYears.minOrNull()
            }
            WikidataTitleCandidate(
                wikidataId = qid,
                title = itemLabel,
                imdbId = itemRows.firstNotNullOfOrNull { it.value("imdb") }?.takeIf(IMDB_TITLE_ID::matches),
                year = matchedYear,
                contentType = itemType,
                searchRank = searchOrder[qid] ?: Int.MAX_VALUE
            )
        }.filter { candidate ->
            candidate.contentType == contentType &&
                (year <= 0 || (candidate.year != null && kotlin.math.abs(candidate.year - year) <= 1))
        }.sortedWith(
            compareBy<WikidataTitleCandidate> { if (year > 0 && it.year == year) 0 else 1 }
                .thenBy { it.searchRank }
        )

        // Never guess when the title/year/type match is ambiguous. This is especially
        // important for remakes and films/series sharing an English title.
        if (hasAmbiguousTitleMatch(year, candidates.map { it.year })) return null
        return candidates.firstOrNull()
    }

    private fun searchWikidataTitles(title: String): List<WikidataSearchMatch> {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("www.wikidata.org")
            .addPathSegment("w")
            .addPathSegment("api.php")
            .addQueryParameter("action", "wbsearchentities")
            .addQueryParameter("search", title)
            .addQueryParameter("language", "en")
            .addQueryParameter("uselang", "en")
            .addQueryParameter("type", "item")
            .addQueryParameter("limit", "15")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .addQueryParameter("maxlag", "5")
            .build()
        val matches = getJson(url.toString())
            .optJSONArray("search")
            ?: return emptyList()
        val desired = normalizeTitle(title)
        return (0 until matches.length()).mapNotNull { index ->
            val item = matches.optJSONObject(index) ?: return@mapNotNull null
            val qid = item.optString("id").takeIf(WIKIDATA_ID::matches)
                ?: return@mapNotNull null
            val label = item.optString("label").takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            val matchedText = item.optJSONObject("match")?.optString("text").orEmpty()
            if (normalizeTitle(label) != desired && normalizeTitle(matchedText) != desired) {
                return@mapNotNull null
            }
            WikidataSearchMatch(qid, index)
        }.distinctBy { it.wikidataId }
    }

    private fun fetchCredits(candidate: WikidataTitleCandidate): TitleCredits? {
        if (!WIKIDATA_ID.matches(candidate.wikidataId)) return null
        val query = """
            SELECT ?person ?personLabel ?personDescription ?imdb ?img ?role WHERE {
              VALUES ?film { wd:${candidate.wikidataId} }
              { ?film wdt:P161 ?person . BIND("cast" AS ?role) }
              UNION { ?film wdt:P57 ?person . BIND("director" AS ?role) }
              UNION { ?film wdt:P58 ?person . BIND("writer" AS ?role) }
              UNION { ?film wdt:P86 ?person . BIND("composer" AS ?role) }
              UNION { ?film wdt:P162 ?person . BIND("producer" AS ?role) }
              UNION { ?film wdt:P344 ?person . BIND("cinematographer" AS ?role) }
              UNION { ?film wdt:P1040 ?person . BIND("editor" AS ?role) }
              UNION { ?film wdt:P2554 ?person . BIND("production designer" AS ?role) }
              UNION { ?film wdt:P2515 ?person . BIND("costume designer" AS ?role) }
              OPTIONAL { ?person wdt:P345 ?imdb }
              OPTIONAL { ?person wdt:P18 ?img }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            LIMIT 120
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        val people = bindings.mapNotNull { row -> row.toCredit() }
        if (people.isEmpty()) return null

        return TitleCredits(
            wikidataId = candidate.wikidataId,
            imdbId = candidate.imdbId,
            cast = people.filter { it.role == "cast" }.distinctBy { it.wikidataId }.take(30),
            crew = people.filter { it.role != "cast" }
                .distinctBy { "${it.wikidataId}_${it.role}" }
                .sortedBy { crewRoleOrder(it.role) }
                .take(28)
        ).takeIf { it.cast.isNotEmpty() || it.crew.isNotEmpty() }
    }

    private fun fetchPerson(wikidataId: String): PersonProfile? {
        val query = """
            SELECT ?personLabel ?personDescription ?imdb ?img ?birth ?death ?site ?article WHERE {
              VALUES ?person { wd:$wikidataId }
              OPTIONAL { ?person wdt:P345 ?imdb }
              OPTIONAL { ?person wdt:P18 ?img }
              OPTIONAL { ?person wdt:P569 ?birth }
              OPTIONAL { ?person wdt:P570 ?death }
              OPTIONAL { ?person wdt:P856 ?site }
              OPTIONAL { ?article schema:about ?person ; schema:isPartOf <https://en.wikipedia.org/> . }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            LIMIT 1
        """.trimIndent()
        val row = sparqlBindings(query)?.firstOrNull() ?: return null
        val name = row.value("personLabel")?.takeIf { it.isNotBlank() && it != wikidataId } ?: return null
        val articleUrl = row.value("article")
        val wikiTitle = articleUrl?.substringAfter("/wiki/")?.takeIf { it.isNotBlank() }
            ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
        val wiki = wikiTitle?.let { fetchWikipediaSummary(it) }
        val image = commonsImage(row.value("img"), 500)

        return PersonProfile(
            wikidataId = wikidataId,
            name = name,
            description = row.value("personDescription"),
            // Prefer a Commons image with a direct file-page attribution. If no Commons
            // image is linked from Wikidata, use the neutral in-app placeholder.
            imageUrl = image,
            born = row.value("birth")?.take(10),
            died = row.value("death")?.take(10),
            imdbId = row.value("imdb")?.takeIf(IMDB_NAME_ID::matches),
            officialSite = row.value("site")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            wikipediaUrl = wiki?.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
                ?.takeIf(String::isNotBlank) ?: articleUrl,
            biography = wiki?.optString("extract")?.takeIf(String::isNotBlank),
            imageSourceUrl = commonsFilePage(row.value("img"))
        )
    }

    private fun fetchFilmography(wikidataId: String): List<FilmographyItem>? {
        val query = """
            SELECT DISTINCT ?work ?workLabel ?workDate ?imdb ?image ?role ?contentType WHERE {
              { ?work wdt:P161 wd:$wikidataId . BIND("Actor" AS ?role) }
              UNION { ?work wdt:P57 wd:$wikidataId . BIND("Director" AS ?role) }
              UNION { ?work wdt:P58 wd:$wikidataId . BIND("Writer" AS ?role) }
              UNION { ?work wdt:P162 wd:$wikidataId . BIND("Producer" AS ?role) }
              UNION { ?work wdt:P86 wd:$wikidataId . BIND("Composer" AS ?role) }
              UNION { ?work wdt:P344 wd:$wikidataId . BIND("Cinematographer" AS ?role) }
              UNION { ?work wdt:P1040 wd:$wikidataId . BIND("Editor" AS ?role) }
              UNION { ?work wdt:P2554 wd:$wikidataId . BIND("Production designer" AS ?role) }
              UNION { ?work wdt:P2515 wd:$wikidataId . BIND("Costume designer" AS ?role) }
              FILTER(
                EXISTS { ?work wdt:P31/wdt:P279* wd:Q5398426 } ||
                EXISTS { ?work wdt:P31/wdt:P279* wd:Q11424 }
              )
              OPTIONAL { ?work wdt:P577 ?releaseDate }
              OPTIONAL { ?work wdt:P580 ?startDate }
              OPTIONAL { ?work wdt:P571 ?inception }
              OPTIONAL { ?work wdt:P345 ?imdb }
              OPTIONAL { ?work wdt:P18 ?image }
              BIND(COALESCE(?releaseDate, ?startDate, ?inception) AS ?workDate)
              BIND(
                IF(EXISTS { ?work wdt:P31/wdt:P279* wd:Q5398426 }, "series", "movie")
                AS ?contentType
              )
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            ORDER BY DESC(?workDate)
            LIMIT 50
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        return bindings.mapNotNull { row ->
            val name = row.value("workLabel")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val workImdbId = row.value("imdb")?.takeIf(IMDB_TITLE_ID::matches)
            val id = workImdbId ?: row.value("work")?.substringAfterLast('/') ?: return@mapNotNull null
            val year = row.value("workDate")?.take(4)?.toIntOrNull()
            val image = commonsImage(row.value("image"), 300)
            FilmographyItem(
                id = id,
                title = name,
                year = year,
                role = row.value("role") ?: "Contributor",
                contentType = row.value("contentType") ?: "movie",
                posterUrl = image,
                posterSourceUrl = commonsFilePage(row.value("image")),
                description = null
            )
        }.distinctBy { it.id }.take(40)
    }

    private fun fetchCollaborators(wikidataId: String, role: String): List<PersonCredit>? {
        val relation = when (normalizeRole(role)) {
            "director" -> "?work wdt:P57 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "writer" -> "?work wdt:P58 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "producer" -> "?work wdt:P162 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "composer" -> "?work wdt:P86 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "cinematographer" -> "?work wdt:P344 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "editor" -> "?work wdt:P1040 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "production designer" -> "?work wdt:P2554 wd:$wikidataId ; wdt:P161 ?collaborator ."
            "costume designer" -> "?work wdt:P2515 wd:$wikidataId ; wdt:P161 ?collaborator ."
            else -> "?work wdt:P161 wd:$wikidataId ; wdt:P161 ?collaborator ."
        }
        val query = """
            SELECT ?collaborator ?collaboratorLabel ?collaboratorDescription ?imdb ?img (COUNT(DISTINCT ?work) AS ?sharedWorks) WHERE {
              $relation
              FILTER(?collaborator != wd:$wikidataId)
              OPTIONAL { ?collaborator wdt:P345 ?imdb }
              OPTIONAL { ?collaborator wdt:P18 ?img }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?collaborator ?collaboratorLabel ?collaboratorDescription ?imdb ?img
            ORDER BY DESC(?sharedWorks)
            LIMIT 12
        """.trimIndent()
        return sparqlBindings(query)?.mapNotNull { row ->
            row.toCredit(defaultRole = "cast")?.copy(
                sharedWorks = row.value("sharedWorks")?.toIntOrNull()
            )
        }?.distinctBy { it.wikidataId }
    }

    private fun fetchWikipediaSummary(title: String): JSONObject? {
        val encoded = encodePathSegment(title.replace(' ', '_'))
        return runCatching {
            getJson("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded?redirect=true")
        }.getOrNull()
    }

    private fun sparqlBindings(query: String): List<JSONObject>? {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("query.wikidata.org")
            .addPathSegment("sparql")
            .addQueryParameter("query", query)
            .addQueryParameter("format", "json")
            .build()
        val json = getJson(url.toString(), accept = "application/sparql-results+json")
        val rows = json.optJSONObject("results")?.optJSONArray("bindings") ?: return null
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    @Synchronized
    private fun getJson(url: String, accept: String = "application/json"): JSONObject {
        val isWikimediaRequest = url.contains("wikidata.org", ignoreCase = true) ||
            url.contains("wikipedia.org", ignoreCase = true)
        if (isWikimediaRequest) {
            val waitMillis = wikimediaCooldownUntilMillis - System.currentTimeMillis()
            if (waitMillis > 0) {
                throw IllegalStateException("Wikimedia metadata service is temporarily rate-limited. Try again shortly.")
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (isWikimediaRequest && response.code == 429) {
                    val retryAfterSeconds = response.header("Retry-After")
                        ?.toLongOrNull()
                        ?.coerceIn(30L, 300L)
                        ?: 60L
                    wikimediaCooldownUntilMillis = System.currentTimeMillis() + retryAfterSeconds * 1_000L
                }
                throw IllegalStateException("Metadata source returned ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("Metadata source returned an empty response")
            return JSONObject(body)
        }
    }

    private fun JSONObject.toCredit(defaultRole: String? = null): PersonCredit? {
        val qid = value("person")?.substringAfterLast('/')
            ?: value("collaborator")?.substringAfterLast('/')
            ?: return null
        if (!WIKIDATA_ID.matches(qid)) return null
        val name = value("personLabel") ?: value("collaboratorLabel") ?: return null
        val role = value("role") ?: defaultRole ?: "Contributor"
        return PersonCredit(
            wikidataId = qid,
            imdbId = value("imdb")?.takeIf(IMDB_NAME_ID::matches),
            name = name,
            role = role,
            imageUrl = commonsImage(value("img"), 320),
            description = value("personDescription") ?: value("collaboratorDescription")
        )
    }

    private fun JSONObject.value(key: String): String? =
        optJSONObject(key)?.optString("value")?.takeIf { it.isNotBlank() && it != "null" }

    private fun normalizeContentType(value: String): String =
        if (value.equals("serie", true) || value.equals("series", true) || value.equals("tv", true)) "series" else "movie"

    private fun normalizeRole(value: String): String = value.trim().lowercase().replace('_', ' ')

    private fun crewRoleOrder(role: String): Int = when (role) {
        "director" -> 0
        "writer" -> 1
        "producer" -> 2
        "composer" -> 3
        "cinematographer" -> 4
        "editor" -> 5
        "production designer" -> 6
        "costume designer" -> 7
        else -> 8
    }

    private fun commonsImage(value: String?, width: Int): String? {
        if (value.isNullOrBlank() || !value.contains("Special:FilePath", true)) return null
        val https = value.replaceFirst("http://", "https://")
        return "$https${if ('?' in https) "&" else "?"}width=$width"
    }

    private fun commonsFilePage(value: String?): String? {
        if (value.isNullOrBlank() || !value.contains("Special:FilePath", true)) return null
        val fileName = value.substringAfter("Special:FilePath/", missingDelimiterValue = "")
            .substringBefore('?')
            .takeIf { it.isNotBlank() } ?: return null
        val decodedName = runCatching { URLDecoder.decode(fileName, StandardCharsets.UTF_8.name()) }
            .getOrDefault(fileName)
        return "https://commons.wikimedia.org/wiki/File:${encodePathSegment(decodedName)}"
    }

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private data class WikidataSearchMatch(
        val wikidataId: String,
        val searchRank: Int
    )

    private data class WikidataTitleCandidate(
        val wikidataId: String,
        val title: String,
        val imdbId: String?,
        val year: Int?,
        val contentType: String,
        val searchRank: Int
    )

    private fun CacheEntry<*>.isExpired(ttlMillis: Long): Boolean =
        System.currentTimeMillis() - savedAt > ttlMillis

    companion object {
        private const val USER_AGENT = "OWLY-Android/1.0 (Android movie and TV metadata client)"
        private const val TITLE_CACHE_TTL = 24L * 60L * 60L * 1000L
        private const val METADATA_CACHE_TTL = 7L * 24L * 60L * 60L * 1000L
        private val WIKIDATA_ID = Regex("^Q[1-9][0-9]*$")
        private val IMDB_TITLE_ID = Regex("^tt[0-9]+$")
        private val IMDB_NAME_ID = Regex("^nm[0-9]+$")

        internal fun normalizeTitle(value: String): String {
            val withoutDiacritics = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
            return withoutDiacritics.lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "")
        }

        internal fun isYearCompatible(requestedYear: Int?, candidateYear: Int): Boolean =
            requestedYear == null || requestedYear <= 0 ||
                (candidateYear > 0 && kotlin.math.abs(candidateYear - requestedYear) <= 1)

        internal fun hasAmbiguousTitleMatch(requestedYear: Int, candidateYears: List<Int?>): Boolean {
            if (candidateYears.size <= 1) return false
            if (requestedYear <= 0) return true
            val bestDistance = candidateYears.filterNotNull()
                .minOfOrNull { kotlin.math.abs(it - requestedYear) } ?: return true
            return candidateYears.count { it != null && kotlin.math.abs(it - requestedYear) == bestDistance } > 1
        }
    }
}
