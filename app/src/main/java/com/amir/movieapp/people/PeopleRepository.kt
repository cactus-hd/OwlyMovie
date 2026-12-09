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
    private val commonsImageCache = ConcurrentHashMap<String, CacheEntry<String>>()
    private val wikipediaImageCache = ConcurrentHashMap<String, CacheEntry<String>>()

    // Rate limits are host-specific. A 429 from WDQS must not suppress the
    // independent Wikipedia/Commons image fallback requests.
    private val hostCooldownUntilMillis = ConcurrentHashMap<String, Long>()

    suspend fun getTitleCredits(title: String, year: Int, contentType: String): TitleCredits? {
        // Catalogue titles can contain Persian release labels such as
        // "(نسخه پرده ای)", "(دوبله فارسی)" or technical quality suffixes.
        // Those are not part of the original title and must never be sent to
        // Wikidata's exact-title matcher.
        val cleanTitle = cleanCatalogueTitle(title)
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
        // Prefer the indexed Wikidata search API, but do not rely on its search index
        // alone: newly published titles can be missing from the index temporarily.
        // An exact English label/alias lookup provides an independent fallback.
        val indexedMatches = runCatching { searchWikidataTitles(title) }
            .getOrDefault(emptyList())
        // Newly published titles may not be present in the wbsearchentities index.
        // Only then query exact English labels/aliases through SPARQL; this avoids an
        // unnecessary extra WDQS request for normal catalogue entries.
        val searchMatches = if (indexedMatches.isNotEmpty()) {
            indexedMatches
        } else {
            runCatching { searchExactWikidataTitles(title) }.getOrDefault(emptyList())
        }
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
                IF(
                  EXISTS { ?item wdt:P31/wdt:P279* wd:Q5398426 },
                  "series",
                  IF(
                    EXISTS { ?item wdt:P31/wdt:P279* wd:Q11424 } ||
                    EXISTS { ?item wdt:P31/wdt:P279* wd:Q18011172 },
                    "movie",
                    "other"
                  )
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
                    parseWikidataYear(row.value("releaseDate")),
                    parseWikidataYear(row.value("startDate")),
                    parseWikidataYear(row.value("inception"))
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

    private fun searchExactWikidataTitles(title: String): List<WikidataSearchMatch> {
        val literal = sparqlStringLiteral(cleanCatalogueTitle(title))
        val query = """
            SELECT DISTINCT ?item WHERE {
              { ?item rdfs:label ?label }
              UNION
              { ?item skos:altLabel ?label }
              FILTER(LANG(?label) = "en" && LCASE(STR(?label)) = LCASE($literal))
            }
            LIMIT 30
        """.trimIndent()
        return sparqlBindings(query).orEmpty().mapIndexedNotNull { index, row ->
            val qid = row.value("item")?.substringAfterLast('/')
                ?.takeIf(WIKIDATA_ID::matches)
                ?: return@mapIndexedNotNull null
            WikidataSearchMatch(qid, index - 1)
        }.distinctBy { it.wikidataId }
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
        val desired = normalizeTitle(cleanCatalogueTitle(title))
        return (0 until matches.length()).mapNotNull { index ->
            val item = matches.optJSONObject(index) ?: return@mapNotNull null
            val qid = item.optString("id").takeIf(WIKIDATA_ID::matches)
                ?: return@mapNotNull null
            val label = item.optString("label").takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            val matchedText = item.optJSONObject("match")?.optString("text").orEmpty()
            if (normalizeTitle(cleanCatalogueTitle(label)) != desired &&
                normalizeTitle(cleanCatalogueTitle(matchedText)) != desired
            ) {
                return@mapNotNull null
            }
            WikidataSearchMatch(qid, index)
        }.distinctBy { it.wikidataId }
    }

    private fun fetchCredits(candidate: WikidataTitleCandidate): TitleCredits? {
        if (!WIKIDATA_ID.matches(candidate.wikidataId)) return null
        val query = """
            SELECT ?person ?personLabel ?personDescription ?imdb ?img ?article ?role WHERE {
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
              OPTIONAL { ?article schema:about ?person ; schema:isPartOf <https://en.wikipedia.org/> . }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            LIMIT 120
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        // P18 is a Commons file reference, not a guaranteed direct image URL. Resolve it
        // through MediaWiki imageinfo so Coil receives the actual upload.wikimedia.org
        // thumbnail URL rather than a Special:FilePath redirect.
        val imageUrls = resolveCommonsImages(bindings.mapNotNull { it.value("img") }, 480)
        val wikipediaImages = resolveWikipediaThumbnails(bindings.mapNotNull { it.value("article") }, 480)
        val people = bindings.mapNotNull { row ->
            val commonsImage = resolveCommonsImage(row.value("img"), imageUrls)
            val wikipediaImage = resolvedWikipediaThumbnail(row.value("article"), wikipediaImages)
            row.toCredit(imageUrl = commonsImage ?: wikipediaImage, fallbackImageUrl = if (commonsImage != null) wikipediaImage else null)
        }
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
        val wikiTitle = wikipediaPageTitle(articleUrl)
        val wiki = wikiTitle?.let { fetchWikipediaSummary(it) }
        val profileImageMap = resolveCommonsImages(listOfNotNull(row.value("img")), 700)
        val commonsImage = resolveCommonsImage(row.value("img"), profileImageMap)
        val summaryThumbnail = normalizeWikimediaImageUrl(
            wiki?.optJSONObject("thumbnail")?.optString("source")
        )
        val wikipediaThumbnail = summaryThumbnail ?: resolvedWikipediaThumbnail(
            articleUrl,
            resolveWikipediaThumbnails(listOfNotNull(articleUrl), 700)
        )
        val image = commonsImage ?: wikipediaThumbnail

        return PersonProfile(
            wikidataId = wikidataId,
            name = name,
            description = row.value("personDescription"),
            // Prefer a canonical Commons thumbnail; fall back to the English Wikipedia
            // page thumbnail when Wikidata has no usable Commons image.
            imageUrl = image,
            fallbackImageUrl = if (commonsImage != null) wikipediaThumbnail else null,
            born = row.value("birth")?.take(10),
            died = row.value("death")?.take(10),
            imdbId = row.value("imdb")?.takeIf(IMDB_NAME_ID::matches),
            officialSite = row.value("site")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            wikipediaUrl = wiki?.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
                ?.takeIf(String::isNotBlank) ?: articleUrl,
            biography = wiki?.optString("extract")?.takeIf(String::isNotBlank),
            imageSourceUrl = if (commonsImage != null) {
                commonsFilePage(row.value("img"))
            } else if (wikipediaThumbnail != null) {
                wiki?.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
                    ?.takeIf { it.startsWith("https://en.wikipedia.org/") }
            } else null
        )
    }

    private fun fetchFilmography(wikidataId: String): List<FilmographyItem>? {
        val query = """
            SELECT DISTINCT ?work ?workLabel ?workDate ?imdb ?image ?article ?role ?contentType WHERE {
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
                EXISTS { ?work wdt:P31/wdt:P279* wd:Q11424 } ||
                EXISTS { ?work wdt:P31/wdt:P279* wd:Q18011172 }
              )
              OPTIONAL { ?work wdt:P577 ?releaseDate }
              OPTIONAL { ?work wdt:P580 ?startDate }
              OPTIONAL { ?work wdt:P571 ?inception }
              OPTIONAL { ?work wdt:P345 ?imdb }
              OPTIONAL { ?work wdt:P18 ?image }
              OPTIONAL { ?article schema:about ?work ; schema:isPartOf <https://en.wikipedia.org/> . }
              BIND(COALESCE(?releaseDate, ?startDate, ?inception) AS ?workDate)
              BIND(
                IF(
                  EXISTS { ?work wdt:P31/wdt:P279* wd:Q5398426 },
                  "series",
                  "movie"
                ) AS ?contentType
              )
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            ORDER BY DESC(?workDate)
            LIMIT 50
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        val imageUrls = resolveCommonsImages(bindings.mapNotNull { it.value("image") }, 360)
        val wikipediaImages = resolveWikipediaThumbnails(bindings.mapNotNull { it.value("article") }, 360)
        return bindings.mapNotNull { row ->
            val name = row.value("workLabel")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val workImdbId = row.value("imdb")?.takeIf(IMDB_TITLE_ID::matches)
            val id = workImdbId ?: row.value("work")?.substringAfterLast('/') ?: return@mapNotNull null
            val year = parseWikidataYear(row.value("workDate"))
            val commonsImage = resolveCommonsImage(row.value("image"), imageUrls)
            val wikipediaImage = resolvedWikipediaThumbnail(row.value("article"), wikipediaImages)
            FilmographyItem(
                id = id,
                title = name,
                year = year,
                role = row.value("role") ?: "Contributor",
                contentType = row.value("contentType") ?: "movie",
                posterUrl = commonsImage ?: wikipediaImage,
                posterFallbackUrl = wikipediaImage.takeIf { commonsImage != null && it != commonsImage },
                posterSourceUrl = if (commonsImage != null) commonsFilePage(row.value("image")) else row.value("article"),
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
            SELECT ?collaborator ?collaboratorLabel ?collaboratorDescription ?imdb ?img ?article (COUNT(DISTINCT ?work) AS ?sharedWorks) WHERE {
              $relation
              FILTER(?collaborator != wd:$wikidataId)
              OPTIONAL { ?collaborator wdt:P345 ?imdb }
              OPTIONAL { ?collaborator wdt:P18 ?img }
              OPTIONAL { ?article schema:about ?collaborator ; schema:isPartOf <https://en.wikipedia.org/> . }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?collaborator ?collaboratorLabel ?collaboratorDescription ?imdb ?img ?article
            ORDER BY DESC(?sharedWorks)
            LIMIT 12
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        val imageUrls = resolveCommonsImages(bindings.mapNotNull { it.value("img") }, 420)
        val wikipediaImages = resolveWikipediaThumbnails(bindings.mapNotNull { it.value("article") }, 420)
        return bindings.mapNotNull { row ->
            val commonsImage = resolveCommonsImage(row.value("img"), imageUrls)
            val wikipediaImage = resolvedWikipediaThumbnail(row.value("article"), wikipediaImages)
            row.toCredit(
                defaultRole = "cast",
                imageUrl = commonsImage ?: wikipediaImage,
                fallbackImageUrl = if (commonsImage != null) wikipediaImage else null
            )?.copy(sharedWorks = row.value("sharedWorks")?.toIntOrNull())
        }.distinctBy { it.wikidataId }
    }

    private fun fetchWikipediaSummary(title: String): JSONObject? {
        val encoded = encodePathSegment(title.replace(' ', '_'))
        return runCatching {
            getJson("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded?redirect=true")
        }.getOrNull()
    }

    private fun sparqlStringLiteral(value: String): String =
        "\"" + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r") + "\""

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
            url.contains("wikipedia.org", ignoreCase = true) ||
            url.contains("commons.wikimedia.org", ignoreCase = true)

        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val requestHost = request.url.host.lowercase()
        if (isWikimediaRequest) {
            val waitMillis = (hostCooldownUntilMillis[requestHost] ?: 0L) - System.currentTimeMillis()
            if (waitMillis > 0) {
                throw IllegalStateException("Metadata source $requestHost is temporarily rate-limited. Try again shortly.")
            }
        }

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (isWikimediaRequest && response.code == 429) {
                    val retryAfterSeconds = response.header("Retry-After")
                        ?.toLongOrNull()
                        ?.coerceIn(30L, 300L)
                        ?: 60L
                    hostCooldownUntilMillis[requestHost] = System.currentTimeMillis() + retryAfterSeconds * 1_000L
                }
                throw IllegalStateException("Metadata source returned ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("Metadata source returned an empty response")
            return JSONObject(body)
        }
    }

    private fun JSONObject.toCredit(
        defaultRole: String? = null,
        imageUrl: String? = null,
        fallbackImageUrl: String? = null
    ): PersonCredit? {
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
            imageUrl = imageUrl,
            fallbackImageUrl = fallbackImageUrl,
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

    /**
     * Resolve Wikidata P18 file references to direct thumbnail URLs.
     * Special:FilePath is a redirect endpoint and is not reliable for image loaders;
     * MediaWiki's imageinfo API returns the canonical upload.wikimedia.org thumb URL.
     */
    private fun resolveCommonsImages(values: List<String>, width: Int): Map<String, String> {
        val requestedFiles = values.mapNotNull { value ->
            commonsFileTitle(value)?.let { title -> normalizeCommonsFileTitle(title) to title }
        }.distinctBy { it.first }
        if (requestedFiles.isEmpty()) return emptyMap()

        val resolved = LinkedHashMap<String, String>()
        val missing = requestedFiles.filter { (key, _) ->
            val cached = commonsImageCache["${key}@$width"]
                ?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }
                ?.value
            if (cached != null) resolved[key] = cached
            cached == null
        }
        missing.chunked(50).forEach { chunk ->
            val titles = chunk.joinToString("|") { (_, title) -> "File:$title" }
            val apiUrl = HttpUrl.Builder()
                .scheme("https")
                .host("commons.wikimedia.org")
                .addPathSegment("w")
                .addPathSegment("api.php")
                .addQueryParameter("action", "query")
                .addQueryParameter("titles", titles)
                .addQueryParameter("prop", "imageinfo")
                .addQueryParameter("iiprop", "url")
                .addQueryParameter("iiurlwidth", width.toString())
                .addQueryParameter("redirects", "1")
                .addQueryParameter("format", "json")
                .build()

            val query = runCatching {
                getJson(apiUrl.toString()).optJSONObject("query")
            }.getOrNull() ?: return@forEach
            val pages = query.optJSONObject("pages") ?: return@forEach

            val pageKeys = pages.keys()
            while (pageKeys.hasNext()) {
                val page = pages.optJSONObject(pageKeys.next()) ?: continue
                val pageTitle = page.optString("title").removePrefix("File:")
                val key = normalizeCommonsFileTitle(pageTitle)
                val imageInfo = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val thumbnail = normalizeWikimediaImageUrl(imageInfo.optString("thumburl"))
                    ?: normalizeWikimediaImageUrl(imageInfo.optString("url"))
                    ?: continue
                resolved[key] = thumbnail
                commonsImageCache["${key}@$width"] = CacheEntry(thumbnail)
            }

            // The API may rename or redirect a Commons file title. Map the requested
            // title to the final page title so the corresponding card can still resolve it.
            val redirects = query.optJSONArray("redirects")
            if (redirects != null) {
                for (index in 0 until redirects.length()) {
                    val redirect = redirects.optJSONObject(index) ?: continue
                    val from = normalizeCommonsFileTitle(redirect.optString("from").removePrefix("File:"))
                    val to = normalizeCommonsFileTitle(redirect.optString("to").removePrefix("File:"))
                    val image = resolved[to] ?: continue
                    resolved[from] = image
                    commonsImageCache["${from}@$width"] = CacheEntry(image)
                }
            }
        }
        return resolved
    }

    /** Resolve English Wikipedia page thumbnails in batches for pages without a Commons P18 image. */
    private fun resolveWikipediaThumbnails(articleUrls: List<String>, width: Int): Map<String, String> {
        val requestedTitles = articleUrls.mapNotNull { url ->
            wikipediaPageTitle(url)?.let { title -> normalizeWikipediaTitle(title) to title }
        }.distinctBy { it.first }
        if (requestedTitles.isEmpty()) return emptyMap()

        val resolved = LinkedHashMap<String, String>()
        val missing = requestedTitles.filter { (key, _) ->
            val cached = wikipediaImageCache["${key}@$width"]
                ?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }
                ?.value
            if (cached != null) resolved[key] = cached
            cached == null
        }

        missing.chunked(50).forEach { chunk ->
            val titles = chunk.joinToString("|") { it.second }
            val apiUrl = HttpUrl.Builder()
                .scheme("https")
                .host("en.wikipedia.org")
                .addPathSegment("w")
                .addPathSegment("api.php")
                .addQueryParameter("action", "query")
                .addQueryParameter("titles", titles)
                .addQueryParameter("prop", "pageimages")
                .addQueryParameter("piprop", "thumbnail")
                .addQueryParameter("pithumbsize", width.toString())
                .addQueryParameter("redirects", "1")
                .addQueryParameter("format", "json")
                .build()

            val query = runCatching {
                getJson(apiUrl.toString()).optJSONObject("query")
            }.getOrNull() ?: return@forEach
            val pages = query.optJSONObject("pages") ?: return@forEach

            val pageKeys = pages.keys()
            while (pageKeys.hasNext()) {
                val page = pages.optJSONObject(pageKeys.next()) ?: continue
                val key = normalizeWikipediaTitle(page.optString("title"))
                val thumbnail = normalizeWikimediaImageUrl(
                    page.optJSONObject("thumbnail")?.optString("source")
                ) ?: continue
                resolved[key] = thumbnail
                wikipediaImageCache["${key}@$width"] = CacheEntry(thumbnail)
            }

            // Wikipedia can normalize or redirect requested page titles. Preserve the
            // original article title as an alias for the resolved canonical thumbnail.
            val redirects = query.optJSONArray("redirects")
            if (redirects != null) {
                for (index in 0 until redirects.length()) {
                    val redirect = redirects.optJSONObject(index) ?: continue
                    val from = normalizeWikipediaTitle(redirect.optString("from"))
                    val to = normalizeWikipediaTitle(redirect.optString("to"))
                    val image = resolved[to] ?: continue
                    resolved[from] = image
                    wikipediaImageCache["${from}@$width"] = CacheEntry(image)
                }
            }
        }
        return resolved
    }

    private fun resolvedWikipediaThumbnail(value: String?, images: Map<String, String>): String? {
        val title = wikipediaPageTitle(value) ?: return null
        return images[normalizeWikipediaTitle(title)]
    }

    private fun wikipediaPageTitle(value: String?): String? {
        if (value.isNullOrBlank() || !value.startsWith("https://en.wikipedia.org/wiki/")) return null
        val rawTitle = value.substringAfter("/wiki/").substringBefore('#').substringBefore('?')
            .takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            URLDecoder.decode(rawTitle.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        }.getOrDefault(rawTitle).replace('_', ' ')
    }

    private fun normalizeWikipediaTitle(value: String): String =
        value.replace('_', ' ').trim().lowercase().replace(Regex("\\s+"), " ")

    private fun resolveCommonsImage(value: String?, alreadyResolved: Map<String, String>? = null): String? {
        val title = commonsFileTitle(value) ?: return null
        val key = normalizeCommonsFileTitle(title)
        return alreadyResolved?.get(key)
            ?: commonsImageCache["${key}@480"]?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }?.value
    }

    /** Extracts a Commons file title from Special:FilePath, File: page, or File: literal. */
    private fun commonsFileTitle(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val raw = value.trim().substringBefore('#').substringBefore('?')
        val marker = when {
            raw.contains("Special:FilePath/", ignoreCase = true) -> "Special:FilePath/"
            raw.contains("/wiki/File:", ignoreCase = true) -> "/wiki/File:"
            raw.startsWith("File:", ignoreCase = true) -> "File:"
            else -> return null
        }
        val start = raw.indexOf(marker, ignoreCase = true) + marker.length
        val encodedName = raw.substring(start).substringBefore('/')
            .takeIf { it.isNotBlank() } ?: return null
        val decodedName = runCatching {
            URLDecoder.decode(encodedName.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        }.getOrDefault(encodedName)
        val clean = decodedName.removePrefix("File:").replace('_', ' ').trim()
        if (clean.isBlank() || clean.contains('|') || clean.contains('\n')) return null
        return clean
    }

    private fun normalizeCommonsFileTitle(value: String): String =
        value.removePrefix("File:").replace('_', ' ').trim().lowercase()

    private fun commonsFilePage(value: String?): String? {
        val fileName = commonsFileTitle(value) ?: return null
        return "https://commons.wikimedia.org/wiki/File:${encodePathSegment(fileName.replace(' ', '_'))}"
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
        private const val IMAGE_CACHE_TTL = 30L * 24L * 60L * 60L * 1000L
        private val WIKIDATA_ID = Regex("^Q[1-9][0-9]*$")
        private val IMDB_TITLE_ID = Regex("^tt[0-9]+$")
        private val IMDB_NAME_ID = Regex("^nm[0-9]+$")

        internal fun normalizeWikimediaImageUrl(value: String?): String? {
            if (value.isNullOrBlank()) return null
            val clean = value.trim().substringBefore('#').substringBefore('?')
            val canonical = when {
                clean.startsWith("https://upload.wikimedia.org/", ignoreCase = true) -> clean
                clean.startsWith("https://thumb.wikimedia.org/", ignoreCase = true) ->
                    "https://upload.wikimedia.org/" + clean.substring("https://thumb.wikimedia.org/".length)
                clean.startsWith("http://upload.wikimedia.org/", ignoreCase = true) ->
                    "https://upload.wikimedia.org/" + clean.substring("http://upload.wikimedia.org/".length)
                clean.startsWith("http://thumb.wikimedia.org/", ignoreCase = true) ->
                    "https://upload.wikimedia.org/" + clean.substring("http://thumb.wikimedia.org/".length)
                else -> return null
            }
            return canonical.takeIf { it.startsWith("https://upload.wikimedia.org/", ignoreCase = true) }
        }

        internal fun commonsFileTitleForTest(value: String): String? {
            val raw = value.trim().substringBefore('#').substringBefore('?')
            val marker = when {
                raw.contains("Special:FilePath/", ignoreCase = true) -> "Special:FilePath/"
                raw.contains("/wiki/File:", ignoreCase = true) -> "/wiki/File:"
                raw.startsWith("File:", ignoreCase = true) -> "File:"
                else -> return null
            }
            val start = raw.indexOf(marker, ignoreCase = true) + marker.length
            val encodedName = raw.substring(start).substringBefore('/').takeIf { it.isNotBlank() } ?: return null
            val decodedName = runCatching {
                URLDecoder.decode(encodedName.replace("+", "%2B"), StandardCharsets.UTF_8.name())
            }.getOrDefault(encodedName)
            val clean = decodedName.removePrefix("File:").replace('_', ' ').trim()
            return clean.takeIf { it.isNotBlank() && !it.contains('|') && !it.contains('\n') }
        }

        internal fun cleanCatalogueTitle(value: String): String {
            var result = value.trim()
                .replace('\u200c', ' ')
                .replace(Regex("\\s+"), " ")
            if (result.isBlank()) return value.trim()

            // Strip recognized trailing release/translation/quality labels without
            // deleting meaningful translated titles or year parentheses.
            val trailingBracket = Regex("\\s*[\\(\\[\\{（【]([^()\\[\\]{}（）【】]{1,100})[)\\]\\}）】]\\s*$")
            val releaseTerms = listOf(
                "نسخه", "پرده", "دوبله", "زیرنویس", "سانسور", "بدون سانسور", "کیفیت",
                "bluray", "blu-ray", "brrip", "webrip", "web-dl", "web dl", "hdtv",
                "hdrip", "dvdrip", "hdtc", "hdcam", "hcam", "camrip", "720p", "1080p",
                "2160p", "4k", "x264", "x265", "hevc", "aac", "proper", "extended",
                "unrated", "directors cut", "subbed", "dubbed", "hardcoded"
            )
            var bracketPasses = 0
            while (bracketPasses < 3) {
                val match = trailingBracket.find(result) ?: break
                val bracketText = match.groupValues[1].trim()
                val isReleaseLabel = releaseTerms.any { term -> bracketText.contains(term, ignoreCase = true) }
                if (!isReleaseLabel) break
                result = result.substring(0, match.range.first).trim()
                bracketPasses++
            }

            // Also support catalogue labels written without brackets, e.g.
            // "Movie Name - دوبله فارسی" or "Movie Name | 1080p WEB-DL".
            val unbracketedSuffix = Regex(
                "(?i)\\s+(?:[-|–—]\\s*)?(?:نسخه|پرده(?:\\s*ای)?|دوبله(?:\\s*فارسی)?|زیرنویس(?:\\s*چسبیده)?|سانسور(?:\\s*شده)?|720p|1080p|2160p|4k|web[- ]?dl|webrip|bluray|brrip|hdtv|x26[45]|hevc).*$"
            )
            result = result.replace(unbracketedSuffix, "").trim()
            return result.ifBlank { value.trim() }
        }

        internal fun normalizeCatalogueTitle(value: String): String = normalizeTitle(cleanCatalogueTitle(value))


        internal fun normalizeTitle(value: String): String {
            val withoutDiacritics = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
            return withoutDiacritics.lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "")
        }

        internal fun parseWikidataYear(value: String?): Int? {
            if (value.isNullOrBlank()) return null
            // WDQS serializes xsd:dateTime values with a leading plus for CE years,
            // e.g. +2026-12-04T00:00:00Z. Taking the first four characters would
            // produce "+202" and silently reject otherwise valid title matches.
            val yearToken = Regex("^[+-]?\\d{4}").find(value.trim())?.value ?: return null
            return yearToken.removePrefix("+").toIntOrNull()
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
