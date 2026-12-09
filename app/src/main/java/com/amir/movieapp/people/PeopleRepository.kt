package com.amir.movieapp.people

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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

    // Image metadata is optional enrichment. Shorter deadlines keep a slow Wikipedia
    // language host from holding the whole Cast & Crew screen behind the main metadata.
    private val imageMetadataClient = client.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private data class CacheEntry<T>(val value: T, val savedAt: Long = System.currentTimeMillis())

    private val titleIdCache = ConcurrentHashMap<String, CacheEntry<WikidataTitleCandidate>>()
    private val creditsCache = ConcurrentHashMap<String, CacheEntry<TitleCredits>>()
    private val personCache = ConcurrentHashMap<String, CacheEntry<PersonProfile>>()
    private val filmographyCache = ConcurrentHashMap<String, CacheEntry<List<FilmographyItem>>>()
    private val collaboratorCache = ConcurrentHashMap<String, CacheEntry<List<PersonCredit>>>()
    // Repository-wide limits prevent concurrent title/profile screens from multiplying
    // Wikimedia traffic beyond the intended request budget.
    private val commonsRequestSemaphore = Semaphore(3)
    private val wikipediaHostSemaphore = Semaphore(4)
    private val commonsImageCache = ConcurrentHashMap<String, CacheEntry<String>>()
    private val wikipediaImageCache = ConcurrentHashMap<String, CacheEntry<String>>()
    // Cache confirmed image misses briefly. This prevents opening a person page from
    // re-querying the same language pages over and over, while still allowing later retry.
    private val commonsImageMissCache = ConcurrentHashMap<String, CacheEntry<Boolean>>()
    private val wikipediaImageMissCache = ConcurrentHashMap<String, CacheEntry<Boolean>>()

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
                    ?.takeIf { !it.isExpired(creditsCacheTtl(it.value)) }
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

    /**
     * Resolve the fast portrait tier after the credit list is already visible. Commons P18
     * and the first preferred Wikipedia sitelink are batched and fetched concurrently.
     */
    suspend fun resolvePrimaryTitlePortraits(credits: TitleCredits): TitleCredits {
        // Resolve the cards users see first, not every credit row at once. This makes the
        // first Cast row responsive even for a large ensemble cast and many language links.
        val priorityPeople = credits.cast.take(8) + credits.crew.take(4)
        val people = resolveCreditPortraitBatch(
            people = priorityPeople,
            width = 480,
            articleStart = 0,
            articleLimit = 1,
            includeCommons = true,
            keepFallbackPending = true
        )
        val byKey = people.associateBy { "${it.wikidataId}_${it.role}" }
        val updated = credits.copy(
            cast = credits.cast.map { byKey["${it.wikidataId}_${it.role}"] ?: it },
            crew = credits.crew.map { byKey["${it.wikidataId}_${it.role}"] ?: it }
        )
        creditsCache[credits.wikidataId] = CacheEntry(updated)
        return updated
    }

    /**
     * Resolve the remaining visible and off-screen portraits after the first visible set
     * has been published. Use several language sitelinks for resilience, while keeping the
     * request fan-out bounded so a large cast cannot stall the UI or overwhelm Wikimedia.
     */
    suspend fun resolveFallbackTitlePortraits(credits: TitleCredits): TitleCredits {
        val peopleNeedingBackup = (credits.cast + credits.crew).filter { person ->
            val candidates = (listOfNotNull(person.imageUrl, person.fallbackImageUrl) + person.alternativeImageUrls)
                .filter(String::isNotBlank)
                .distinct()
            candidates.size < 2 || person.portraitResolutionPending
        }
        val people = resolveCreditPortraitBatch(
            people = peopleNeedingBackup,
            width = 480,
            // The primary pass has already queried the first preferred sitelink. Start
            // after it so this pass discovers genuinely independent language sources.
            articleStart = 1,
            articleLimit = 8,
            includeCommons = true,
            keepFallbackPending = false
        )
        val byKey = people.associateBy { "${it.wikidataId}_${it.role}" }
        val updated = credits.copy(
            cast = credits.cast.map { byKey["${it.wikidataId}_${it.role}"] ?: it },
            crew = credits.crew.map { byKey["${it.wikidataId}_${it.role}"] ?: it }
        )
        creditsCache[credits.wikidataId] = CacheEntry(updated)
        return updated
    }

    private suspend fun resolveCreditPortraitBatch(
        people: List<PersonCredit>,
        width: Int,
        articleStart: Int,
        articleLimit: Int,
        includeCommons: Boolean,
        keepFallbackPending: Boolean
    ): List<PersonCredit> = coroutineScope {
        if (people.isEmpty()) return@coroutineScope emptyList()
        val selectedArticles = people.associateWith { person ->
            person.wikipediaArticleUrls.drop(articleStart).take(articleLimit)
        }
        val allCommons = if (includeCommons) people.flatMap { it.commonsImageReferences }.distinct() else emptyList()
        val allArticles = selectedArticles.values.flatten().distinct()
        val commonsDeferred = async(Dispatchers.IO) {
            if (allCommons.isEmpty()) emptyMap()
            else try {
                resolveCommonsImages(allCommons, width)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyMap()
            }
        }
        val wikipediaDeferred = async(Dispatchers.IO) {
            if (allArticles.isEmpty()) emptyMap()
            else try {
                resolveWikipediaThumbnails(allArticles, width)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyMap()
            }
        }
        val commonsImages = commonsDeferred.await()
        val wikipediaImages = wikipediaDeferred.await()

        people.map { person ->
            val resolvedCommons = if (includeCommons) {
                person.commonsImageReferences.mapNotNull { ref -> resolveCommonsImage(ref, commonsImages, width) }
            } else emptyList()
            val resolvedWikipedia = selectedArticles[person].orEmpty().mapNotNull { article ->
                resolvedWikipediaThumbnail(article, wikipediaImages, width)
            }
            val existing = listOfNotNull(person.imageUrl, person.fallbackImageUrl) + person.alternativeImageUrls
            val candidates = (resolvedCommons + resolvedWikipedia + existing).filter(String::isNotBlank).distinct()
            val stillHasFallbackSources = keepFallbackPending && person.wikipediaArticleUrls.size > articleStart + articleLimit
            person.copy(
                imageUrl = candidates.firstOrNull(),
                fallbackImageUrl = candidates.getOrNull(1),
                alternativeImageUrls = candidates.drop(2),
                portraitResolutionPending = stillHasFallbackSources
            )
        }
    }

    private fun cachedPortraitCandidates(
        commonsReferences: List<String>,
        articleReferences: List<String>,
        width: Int
    ): List<String> = (
        commonsReferences.mapNotNull { resolveCommonsImage(it, width = width) } +
            articleReferences.mapNotNull { resolvedWikipediaThumbnail(it, emptyMap(), width) }
        ).filter(String::isNotBlank).distinct()

    suspend fun getPersonPage(wikidataId: String, role: String): PersonPageData? {
        val safeId = wikidataId.trim().uppercase()
        if (!WIKIDATA_ID.matches(safeId)) return null

        return withContext(Dispatchers.IO) {
            try {
                // Profile facts, filmography and collaborators are independent queries.
                // Fetch them concurrently instead of making each section wait for the
                // entire network latency of the preceding section.
                coroutineScope {
                    val normalizedRole = normalizeRole(role)
                    val collaboratorKey = "${safeId}_$normalizedRole"

                    val profileDeferred = async(Dispatchers.IO) {
                        try {
                            personCache[safeId]
                                ?.takeIf { !it.isExpired(personCacheTtl(it.value)) }
                                ?.value
                                ?: fetchPerson(safeId)?.also { personCache[safeId] = CacheEntry(it) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val filmographyDeferred = async(Dispatchers.IO) {
                        try {
                            filmographyCache[safeId]
                                ?.takeIf { !it.isExpired(if (it.value.any { work -> work.posterUrl.isNullOrBlank() }) IMAGE_MISS_CACHE_TTL else METADATA_CACHE_TTL) }
                                ?.value
                                ?: (fetchFilmography(safeId)?.also { filmographyCache[safeId] = CacheEntry(it) } ?: emptyList())
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    val collaboratorsDeferred = async(Dispatchers.IO) {
                        try {
                            collaboratorCache[collaboratorKey]
                                ?.takeIf { !it.isExpired(if (it.value.any { person -> person.imageUrl.isNullOrBlank() }) IMAGE_MISS_CACHE_TTL else METADATA_CACHE_TTL) }
                                ?.value
                                ?: (fetchCollaborators(safeId, normalizedRole)?.also {
                                    collaboratorCache[collaboratorKey] = CacheEntry(it)
                                } ?: emptyList())
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }

                    val profile = profileDeferred.await()
                    val filmography = filmographyDeferred.await()
                    val collaborators = collaboratorsDeferred.await()
                    profile?.let { PersonPageData(it, filmography, collaborators) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Clear potentially stale image metadata when the user explicitly retries a title. */
    fun invalidateTitleCredits(title: String, year: Int, contentType: String) {
        val cleanTitle = cleanCatalogueTitle(title)
        val key = "${normalizeContentType(contentType)}_${normalizeTitle(cleanTitle)}_$year"
        titleIdCache.remove(key)?.value?.wikidataId?.let(creditsCache::remove)
        clearImageCaches()
    }

    fun invalidatePersonPage(wikidataId: String) {
        val safeId = wikidataId.trim().uppercase()
        if (!WIKIDATA_ID.matches(safeId)) return
        personCache.remove(safeId)
        filmographyCache.remove(safeId)
        collaboratorCache.keys.removeAll { it.startsWith("${safeId}_") }
        clearImageCaches()
    }

    private fun clearImageCaches() {
        // Explicit user retry must re-resolve both confirmed misses and formerly valid
        // URLs, because a Commons file can be renamed or removed after metadata caching.
        commonsImageMissCache.clear()
        wikipediaImageMissCache.clear()
        commonsImageCache.clear()
        wikipediaImageCache.clear()
    }

    private fun creditsCacheTtl(credits: TitleCredits): Long =
        if ((credits.cast + credits.crew).any { it.imageUrl.isNullOrBlank() }) IMAGE_MISS_CACHE_TTL else METADATA_CACHE_TTL

    private fun personCacheTtl(person: PersonProfile): Long =
        if (person.imageUrl.isNullOrBlank()) IMAGE_MISS_CACHE_TTL else METADATA_CACHE_TTL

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

    private suspend fun fetchCredits(candidate: WikidataTitleCandidate): TitleCredits? {
        if (!WIKIDATA_ID.matches(candidate.wikidataId)) return null
        val query = """
            SELECT ?person ?personLabel ?personDescription (SAMPLE(?imdb) AS ?imdb) ?role
                   (GROUP_CONCAT(DISTINCT STR(?img); separator="|") AS ?images)
                   (GROUP_CONCAT(DISTINCT STR(?article); separator="|") AS ?articles) WHERE {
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
              OPTIONAL {
                ?article schema:about ?person ; schema:isPartOf ?wiki .
                VALUES ?wiki {
                  <https://en.wikipedia.org/> <https://fa.wikipedia.org/>
                  <https://es.wikipedia.org/> <https://fr.wikipedia.org/>
                  <https://de.wikipedia.org/> <https://it.wikipedia.org/>
                  <https://pt.wikipedia.org/> <https://ru.wikipedia.org/>
                  <https://ja.wikipedia.org/> <https://zh.wikipedia.org/>
                  <https://ar.wikipedia.org/> <https://nl.wikipedia.org/>
                  <https://pl.wikipedia.org/> <https://sv.wikipedia.org/> <https://tr.wikipedia.org/>
                  <https://ko.wikipedia.org/> <https://uk.wikipedia.org/> <https://he.wikipedia.org/>
                  <https://id.wikipedia.org/> <https://cs.wikipedia.org/> <https://da.wikipedia.org/>
                  <https://no.wikipedia.org/> <https://fi.wikipedia.org/> <https://hu.wikipedia.org/>
                  <https://el.wikipedia.org/> <https://th.wikipedia.org/> <https://vi.wikipedia.org/>
                }
              }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?person ?personLabel ?personDescription ?role
            ORDER BY ?role ?personLabel
            LIMIT 200
        """.trimIndent()
        val rawBindings = sparqlBindings(query) ?: return null
        // Keep only the credits the UI can actually render before resolving images.
        // This avoids dozens of wasted Wikimedia requests for rows discarded below.
        val bindings = rawBindings.filter { it.value("role") == "cast" }.take(30) +
            rawBindings.filter { it.value("role") != "cast" }.take(28)
        if (bindings.isEmpty()) return null
        // Do not hold the Cast & Crew screen behind Wikimedia image metadata. Return the
        // verified credits immediately with any already-cached portraits; the ViewModel
        // resolves the primary portraits and fallback sources in separate background phases.
        val people = bindings.mapNotNull { row ->
            val imageReferences = commonsImageReferences(row.value("images"), limit = 3)
            val articleReferences = articleUrls(row.value("articles"), limit = 20)
            val cachedCandidates = cachedPortraitCandidates(imageReferences, articleReferences.take(1), 480)
            row.toCredit(
                imageUrl = cachedCandidates.firstOrNull(),
                fallbackImageUrl = cachedCandidates.getOrNull(1),
                alternativeImageUrls = cachedCandidates.drop(2)
            )?.copy(
                commonsImageReferences = imageReferences,
                wikipediaArticleUrls = articleReferences,
                portraitResolutionPending = imageReferences.isNotEmpty() || articleReferences.isNotEmpty()
            )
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

    private suspend fun fetchPerson(wikidataId: String): PersonProfile? {
        val query = """
            SELECT (SAMPLE(?personLabel) AS ?personLabel)
                   (SAMPLE(?personDescription) AS ?personDescription)
                   (SAMPLE(?imdb) AS ?imdb)
                   (GROUP_CONCAT(DISTINCT STR(?img); separator="|") AS ?images)
                   (SAMPLE(?birth) AS ?birth)
                   (SAMPLE(?death) AS ?death)
                   (SAMPLE(?site) AS ?site)
                   (GROUP_CONCAT(DISTINCT STR(?article); separator="|") AS ?articles) WHERE {
              VALUES ?person { wd:$wikidataId }
              OPTIONAL { ?person wdt:P345 ?imdb }
              OPTIONAL { ?person wdt:P18 ?img }
              OPTIONAL { ?person wdt:P569 ?birth }
              OPTIONAL { ?person wdt:P570 ?death }
              OPTIONAL { ?person wdt:P856 ?site }
              OPTIONAL {
                ?article schema:about ?person ; schema:isPartOf ?wiki .
                VALUES ?wiki {
                  <https://en.wikipedia.org/> <https://fa.wikipedia.org/>
                  <https://es.wikipedia.org/> <https://fr.wikipedia.org/>
                  <https://de.wikipedia.org/> <https://it.wikipedia.org/>
                  <https://pt.wikipedia.org/> <https://ru.wikipedia.org/>
                  <https://ja.wikipedia.org/> <https://zh.wikipedia.org/>
                  <https://ar.wikipedia.org/> <https://nl.wikipedia.org/>
                  <https://pl.wikipedia.org/> <https://sv.wikipedia.org/> <https://tr.wikipedia.org/>
                  <https://ko.wikipedia.org/> <https://uk.wikipedia.org/> <https://he.wikipedia.org/>
                  <https://id.wikipedia.org/> <https://cs.wikipedia.org/> <https://da.wikipedia.org/>
                  <https://no.wikipedia.org/> <https://fi.wikipedia.org/> <https://hu.wikipedia.org/>
                  <https://el.wikipedia.org/> <https://th.wikipedia.org/> <https://vi.wikipedia.org/>
                }
              }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?person
            LIMIT 1
        """.trimIndent()
        val row = sparqlBindings(query)?.firstOrNull() ?: return null
        val name = row.value("personLabel")?.takeIf { it.isNotBlank() && it != wikidataId } ?: return null
        val articles = articleUrls(row.value("articles"), limit = 20)
        val imageRefs = commonsImageReferences(row.value("images"), limit = 3)
        val primaryArticles = articles.take(2)
        val (profileImageMap, primaryWikiImages) = coroutineScope {
            val commons = async(Dispatchers.IO) {
                runCatching { resolveCommonsImages(imageRefs, 700) }.getOrDefault(emptyMap())
            }
            val wikipedia = async(Dispatchers.IO) {
                runCatching { resolveWikipediaThumbnails(primaryArticles, 700) }.getOrDefault(emptyMap())
            }
            commons.await() to wikipedia.await()
        }
        val commonsCandidates = imageRefs.mapNotNull { imageRef ->
            resolveCommonsImage(imageRef, profileImageMap, width = 700)
        }.distinct()
        val primaryWikiCandidates = primaryArticles.mapNotNull { article ->
            resolvedWikipediaThumbnail(article, primaryWikiImages, width = 700)
        }.distinct()
        val firstPassCandidates = (commonsCandidates + primaryWikiCandidates).distinct()
        val secondaryArticles = if (shouldLoadSecondaryPortraitSources(firstPassCandidates.size, articles.size)) articles.drop(2).take(8) else emptyList()
        val secondaryWikiImages = if (secondaryArticles.isNotEmpty()) {
            runCatching { resolveWikipediaThumbnails(secondaryArticles, 700) }.getOrDefault(emptyMap())
        } else emptyMap()
        val secondaryWikiCandidates = secondaryArticles.mapNotNull { article ->
            resolvedWikipediaThumbnail(article, secondaryWikiImages, width = 700)
        }
        val mergedWikiImages = primaryWikiImages + secondaryWikiImages
        val selectedWikiArticle = (primaryArticles + secondaryArticles).firstOrNull { article ->
            resolvedWikipediaThumbnail(article, mergedWikiImages, width = 700) != null
        } ?: articles.firstOrNull()
        val wiki = selectedWikiArticle?.let(::wikipediaPageRef)?.let { ref ->
            withContext(Dispatchers.IO) { fetchWikipediaSummary(ref.host, ref.title) }
        }
        val summaryThumbnail = normalizeWikimediaImageUrl(
            wiki?.optJSONObject("thumbnail")?.optString("source")
        )
        val allImageCandidates = (firstPassCandidates + secondaryWikiCandidates + listOfNotNull(summaryThumbnail)).distinct()
        val selectedCommonsRef = imageRefs.firstOrNull { imageRef ->
            resolveCommonsImage(imageRef, profileImageMap, width = 700) != null
        }
        return PersonProfile(
            wikidataId = wikidataId,
            name = name,
            description = row.value("personDescription"),
            imageUrl = allImageCandidates.firstOrNull(),
            fallbackImageUrl = allImageCandidates.getOrNull(1),
            born = row.value("birth")?.take(10),
            died = row.value("death")?.take(10),
            imdbId = row.value("imdb")?.takeIf(IMDB_NAME_ID::matches),
            officialSite = row.value("site")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            wikipediaUrl = wiki?.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
                ?.takeIf(String::isNotBlank) ?: selectedWikiArticle,
            biography = wiki?.optString("extract")?.takeIf(String::isNotBlank),
            imageSourceUrl = selectedCommonsRef?.let(::commonsFilePage) ?: selectedWikiArticle,
            alternativeImageUrls = allImageCandidates.drop(2)
        )
    }

    private suspend fun fetchFilmography(wikidataId: String): List<FilmographyItem>? {
        val query = """
            SELECT ?work ?workLabel ?imdb ?role ?contentType
                   (SAMPLE(?dateValue) AS ?workDate)
                   (SAMPLE(?image) AS ?image)
                   (GROUP_CONCAT(DISTINCT STR(?article); separator="|") AS ?articles) WHERE {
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
              OPTIONAL {
                ?article schema:about ?work ; schema:isPartOf ?wiki .
                VALUES ?wiki {
                  <https://en.wikipedia.org/> <https://fa.wikipedia.org/>
                  <https://es.wikipedia.org/> <https://fr.wikipedia.org/>
                  <https://de.wikipedia.org/> <https://it.wikipedia.org/>
                  <https://pt.wikipedia.org/> <https://ru.wikipedia.org/>
                  <https://ja.wikipedia.org/> <https://zh.wikipedia.org/>
                  <https://ar.wikipedia.org/> <https://nl.wikipedia.org/>
                  <https://pl.wikipedia.org/> <https://sv.wikipedia.org/> <https://tr.wikipedia.org/>
                  <https://ko.wikipedia.org/> <https://uk.wikipedia.org/> <https://he.wikipedia.org/>
                  <https://id.wikipedia.org/> <https://cs.wikipedia.org/> <https://da.wikipedia.org/>
                  <https://no.wikipedia.org/> <https://fi.wikipedia.org/> <https://hu.wikipedia.org/>
                  <https://el.wikipedia.org/> <https://th.wikipedia.org/> <https://vi.wikipedia.org/>
                }
              }
              BIND(COALESCE(?releaseDate, ?startDate, ?inception) AS ?dateValue)
              BIND(
                IF(
                  EXISTS { ?work wdt:P31/wdt:P279* wd:Q5398426 },
                  "series",
                  "movie"
                ) AS ?contentType
              )
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?work ?workLabel ?imdb ?role ?contentType
            ORDER BY DESC(?workDate)
            LIMIT 50
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        val (imageUrls, wikipediaImages) = coroutineScope {
            val commons = async(Dispatchers.IO) {
                runCatching { resolveCommonsImages(bindings.mapNotNull { it.value("image") }, 360) }
                    .getOrDefault(emptyMap())
            }
            val wikipedia = async(Dispatchers.IO) {
                runCatching { resolveWikipediaThumbnails(bindings.flatMap { articleUrls(it.value("articles")) }, 360) }
                    .getOrDefault(emptyMap())
            }
            commons.await() to wikipedia.await()
        }
        return bindings.groupBy { it.value("work").orEmpty() }.values.mapNotNull { workRows ->
            val row = workRows.first()
            val name = workRows.firstNotNullOfOrNull { it.value("workLabel")?.takeIf(String::isNotBlank) }
                ?: return@mapNotNull null
            val workImdbId = workRows.firstNotNullOfOrNull { it.value("imdb")?.takeIf(IMDB_TITLE_ID::matches) }
            val id = workImdbId ?: row.value("work")?.substringAfterLast('/') ?: return@mapNotNull null
            val year = workRows.firstNotNullOfOrNull { parseWikidataYear(it.value("workDate")) }
            val commonsImage = workRows.asSequence()
                .mapNotNull { resolveCommonsImage(it.value("image"), imageUrls) }
                .firstOrNull()
            val wikipediaImage = articleUrls(row.value("articles"))
                .asSequence()
                .mapNotNull { resolvedWikipediaThumbnail(it, wikipediaImages, width = 360) }
                .firstOrNull()
            val commonsFile = row.value("image")
            val article = articleUrls(row.value("articles")).firstOrNull()
            FilmographyItem(
                id = id,
                title = name,
                year = year,
                role = row.value("role") ?: "Contributor",
                contentType = row.value("contentType") ?: "movie",
                posterUrl = commonsImage ?: wikipediaImage,
                posterFallbackUrl = wikipediaImage.takeIf { commonsImage != null && it != commonsImage },
                posterSourceUrl = if (commonsImage != null) commonsFilePage(commonsFile) else article,
                description = null
            )
        }.take(40)
    }

    private suspend fun fetchCollaborators(wikidataId: String, role: String): List<PersonCredit>? {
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
            SELECT ?collaborator ?collaboratorLabel ?collaboratorDescription (SAMPLE(?imdb) AS ?imdb)
                   (COUNT(DISTINCT ?work) AS ?sharedWorks)
                   (GROUP_CONCAT(DISTINCT STR(?img); separator="|") AS ?images)
                   (GROUP_CONCAT(DISTINCT STR(?article); separator="|") AS ?articles) WHERE {
              $relation
              FILTER(?collaborator != wd:$wikidataId)
              OPTIONAL { ?collaborator wdt:P345 ?imdb }
              OPTIONAL { ?collaborator wdt:P18 ?img }
              OPTIONAL {
                ?article schema:about ?collaborator ; schema:isPartOf ?wiki .
                VALUES ?wiki {
                  <https://en.wikipedia.org/> <https://fa.wikipedia.org/>
                  <https://es.wikipedia.org/> <https://fr.wikipedia.org/>
                  <https://de.wikipedia.org/> <https://it.wikipedia.org/>
                  <https://pt.wikipedia.org/> <https://ru.wikipedia.org/>
                  <https://ja.wikipedia.org/> <https://zh.wikipedia.org/>
                  <https://ar.wikipedia.org/> <https://nl.wikipedia.org/>
                  <https://pl.wikipedia.org/> <https://sv.wikipedia.org/> <https://tr.wikipedia.org/>
                  <https://ko.wikipedia.org/> <https://uk.wikipedia.org/> <https://he.wikipedia.org/>
                  <https://id.wikipedia.org/> <https://cs.wikipedia.org/> <https://da.wikipedia.org/>
                  <https://no.wikipedia.org/> <https://fi.wikipedia.org/> <https://hu.wikipedia.org/>
                  <https://el.wikipedia.org/> <https://th.wikipedia.org/> <https://vi.wikipedia.org/>
                }
              }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
            }
            GROUP BY ?collaborator ?collaboratorLabel ?collaboratorDescription
            ORDER BY DESC(?sharedWorks)
            LIMIT 12
        """.trimIndent()
        val bindings = sparqlBindings(query) ?: return null
        val articlesByCollaborator = bindings.associateWith { articleUrls(it.value("articles"), limit = 20) }
        val imageRefsByCollaborator = bindings.associateWith { commonsImageReferences(it.value("images"), limit = 3) }
        val allCommonsRefs = imageRefsByCollaborator.values.flatten().distinct()
        val primaryArticleUrls = articlesByCollaborator.values.flatMap { it.take(2) }.distinct()
        val (imageUrls, primaryWikipediaImages) = coroutineScope {
            val commons = async(Dispatchers.IO) {
                runCatching { resolveCommonsImages(allCommonsRefs, 420) }.getOrDefault(emptyMap())
            }
            val wikipedia = async(Dispatchers.IO) {
                runCatching { resolveWikipediaThumbnails(primaryArticleUrls, 420) }.getOrDefault(emptyMap())
            }
            commons.await() to wikipedia.await()
        }
        fun initialCollaboratorImages(row: JSONObject): List<String> {
            val commonsCandidates = imageRefsByCollaborator[row].orEmpty().mapNotNull { imageRef ->
                resolveCommonsImage(imageRef, imageUrls, width = 420)
            }
            val wikiCandidates = articlesByCollaborator[row].orEmpty().take(2).mapNotNull { article ->
                resolvedWikipediaThumbnail(article, primaryWikipediaImages, width = 420)
            }
            return (commonsCandidates + wikiCandidates).distinct()
        }
        val collaboratorsNeedingFallback = bindings.filter { row ->
            shouldLoadSecondaryPortraitSources(initialCollaboratorImages(row).size, articlesByCollaborator[row].orEmpty().size)
        }
        val fallbackArticleUrls = collaboratorsNeedingFallback
            .flatMap { articlesByCollaborator[it].orEmpty().drop(2).take(8) }
            .distinct()
        val fallbackWikipediaImages = if (fallbackArticleUrls.isNotEmpty()) {
            runCatching { resolveWikipediaThumbnails(fallbackArticleUrls, 420) }.getOrDefault(emptyMap())
        } else emptyMap()
        return bindings.mapNotNull { row ->
            val initial = initialCollaboratorImages(row)
            val fallback = if (initial.size < 2) {
                articlesByCollaborator[row].orEmpty().drop(2).take(8).mapNotNull { article ->
                    resolvedWikipediaThumbnail(article, fallbackWikipediaImages, width = 420)
                }
            } else emptyList()
            val imageCandidates = (initial + fallback).distinct()
            row.toCredit(
                defaultRole = "cast",
                imageUrl = imageCandidates.firstOrNull(),
                fallbackImageUrl = imageCandidates.getOrNull(1),
                alternativeImageUrls = imageCandidates.drop(2)
            )?.copy(sharedWorks = row.value("sharedWorks")?.toIntOrNull())
        }.distinctBy { it.wikidataId }
    }

    private fun fetchWikipediaSummary(host: String, title: String): JSONObject? {
        val encoded = encodePathSegment(title.replace(' ', '_'))
        return runCatching {
            getJson("https://$host/api/rest_v1/page/summary/$encoded?redirect=true")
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

    private fun getJson(
        url: String,
        accept: String = "application/json",
        requestClient: OkHttpClient = client
    ): JSONObject {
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

        requestClient.newCall(request).execute().use { response ->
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
        fallbackImageUrl: String? = null,
        alternativeImageUrls: List<String> = emptyList()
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
            description = value("personDescription") ?: value("collaboratorDescription"),
            alternativeImageUrls = alternativeImageUrls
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
    private suspend fun resolveCommonsImages(values: List<String>, width: Int): Map<String, String> = coroutineScope {
        val requestedFiles = values.mapNotNull { value ->
            commonsFileTitle(value)?.let { title -> normalizeCommonsFileTitle(title) to title }
        }.distinctBy { it.first }
        if (requestedFiles.isEmpty()) return@coroutineScope emptyMap()

        val resolved = ConcurrentHashMap<String, String>()
        val missing = requestedFiles.filter { (key, _) ->
            val cacheKey = "${key}@$width"
            val cached = commonsImageCache[cacheKey]
                ?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }
                ?.value
            if (cached != null) {
                resolved[key] = cached
                commonsImageMissCache.remove(cacheKey)
                false
            } else {
                commonsImageMissCache[cacheKey]?.takeIf { !it.isExpired(IMAGE_MISS_CACHE_TTL) } == null
            }
        }
        if (missing.isEmpty()) return@coroutineScope resolved.toMap()

        // Commons accepts at most 50 titles per request. Resolve chunks concurrently
        // with a small cap instead of waiting for 2-4 sequential network round trips.
        missing.chunked(50).map { chunk ->
            async(Dispatchers.IO) {
                commonsRequestSemaphore.withPermit {
                    resolveCommonsImageChunk(chunk, width)
                }
            }
        }.awaitAll().filterNotNull().forEach { chunkImages ->
            resolved.putAll(chunkImages)
        }
        resolved.toMap()
    }

    /** Returns null on transport/API failure so failures are never cached as missing portraits. */
    private fun resolveCommonsImageChunk(
        chunk: List<Pair<String, String>>,
        width: Int
    ): Map<String, String>? {
        if (chunk.isEmpty()) return emptyMap()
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

        val query = try {
            getJson(apiUrl.toString(), requestClient = imageMetadataClient).optJSONObject("query") ?: return null
        } catch (_: Exception) {
            return null
        }
        val pages = query.optJSONObject("pages") ?: return null
        val resolved = LinkedHashMap<String, String>()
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
            commonsImageMissCache.remove("${key}@$width")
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
                commonsImageMissCache.remove("${from}@$width")
            }
        }

        // Only cache a miss after a successful Commons response. A network error
        // must remain retryable and must not poison the cache.
        chunk.forEach { (requestedKey, _) ->
            val cacheKey = "${requestedKey}@$width"
            if (resolved[requestedKey] == null) commonsImageMissCache[cacheKey] = CacheEntry(true)
        }
        return resolved
    }

    /** Resolve Wikipedia page thumbnails in batches, accepting any language sitelink. */
    private suspend fun resolveWikipediaThumbnails(articleUrls: List<String>, width: Int): Map<String, String> = coroutineScope {
        val requestedPages = articleUrls.mapNotNull(::wikipediaPageRef)
            .distinctBy { "${it.host}|${normalizeWikipediaTitle(it.title)}" }
        if (requestedPages.isEmpty()) return@coroutineScope emptyMap()

        val resolved = ConcurrentHashMap<String, String>()
        val missing = requestedPages.filter { page ->
            val key = wikipediaCacheKey(page.host, page.title, width)
            val cached = wikipediaImageCache[key]
                ?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }
                ?.value
            if (cached != null) {
                resolved[key] = cached
                wikipediaImageMissCache.remove(key)
                false
            } else {
                wikipediaImageMissCache[key]?.takeIf { !it.isExpired(IMAGE_MISS_CACHE_TTL) } == null
            }
        }
        if (missing.isEmpty()) return@coroutineScope resolved.toMap()

        // A person may have several Wikipedia sitelinks. Resolve language hosts in
        // parallel, but cap concurrency to avoid hammering Wikimedia or triggering 429s.
        missing.groupBy { it.host }.map { (host, pagesForHost) ->
            async(Dispatchers.IO) {
                wikipediaHostSemaphore.withPermit {
                    // One language host failing must not discard images already resolved
                    // from other hosts for the same cast list.
                    val hostResults = runCatching {
                        resolveWikipediaHost(host, pagesForHost, width)
                    }.getOrDefault(emptyMap())
                    hostResults.forEach { (key, url) -> resolved[key] = url }
                }
            }
        }.awaitAll()
        resolved.toMap()
    }

    private fun resolveWikipediaHost(
        host: String,
        pagesForHost: List<WikipediaPageRef>,
        width: Int
    ): Map<String, String> {
        val resolved = LinkedHashMap<String, String>()
        // Use a real loop here: continue below must advance to the next API chunk.
        // forEach is a lambda, so Kotlin does not allow an unlabeled continue inside it.
        for (chunk in pagesForHost.chunked(40)) {
            val titles = chunk.joinToString("|") { it.title }
            val apiUrl = HttpUrl.Builder()
                .scheme("https")
                .host(host)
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

            val query = runCatching { getJson(apiUrl.toString(), requestClient = imageMetadataClient).optJSONObject("query") }.getOrNull() ?: continue
            val pages = query.optJSONObject("pages") ?: continue
            val pageKeys = pages.keys()
            while (pageKeys.hasNext()) {
                val page = pages.optJSONObject(pageKeys.next()) ?: continue
                val title = page.optString("title")
                val thumbnail = normalizeWikimediaImageUrl(page.optJSONObject("thumbnail")?.optString("source")) ?: continue
                val key = wikipediaCacheKey(host, title, width)
                resolved[key] = thumbnail
                wikipediaImageCache[key] = CacheEntry(thumbnail)
                wikipediaImageMissCache.remove(key)
            }

            val redirects = query.optJSONArray("redirects")
            if (redirects != null) {
                for (index in 0 until redirects.length()) {
                    val redirect = redirects.optJSONObject(index) ?: continue
                    val from = wikipediaCacheKey(host, redirect.optString("from"), width)
                    val to = wikipediaCacheKey(host, redirect.optString("to"), width)
                    val image = resolved[to] ?: wikipediaImageCache[to]?.value ?: continue
                    resolved[from] = image
                    wikipediaImageCache[from] = CacheEntry(image)
                    wikipediaImageMissCache.remove(from)
                }
            }
            // Record misses only when the language API answered successfully.
            chunk.forEach { page ->
                val key = wikipediaCacheKey(host, page.title, width)
                if (resolved[key] == null && wikipediaImageCache[key] == null) {
                    wikipediaImageMissCache[key] = CacheEntry(true)
                } else {
                    wikipediaImageMissCache.remove(key)
                }
            }
        }
        return resolved
    }

    private fun commonsImageReferences(value: String?, limit: Int = 3): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return value.split('|')
            .map(String::trim)
            .filter { commonsFileTitle(it) != null }
            .distinctBy { commonsFileTitle(it)?.let(::normalizeCommonsFileTitle) }
            .take(limit.coerceIn(1, 5))
    }

    private fun articleUrls(value: String?, limit: Int = 3): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        val languagePriority = mapOf(
            "en" to 0, "fa" to 1, "es" to 2, "fr" to 3, "de" to 4,
            "it" to 5, "pt" to 6, "ru" to 7, "ja" to 8, "zh" to 9,
            "ar" to 10, "nl" to 11, "pl" to 12, "sv" to 13, "tr" to 14,
            "ko" to 15, "uk" to 16, "he" to 17, "id" to 18, "cs" to 19,
            "da" to 20, "no" to 21, "fi" to 22, "hu" to 23, "el" to 24,
            "th" to 25, "vi" to 26
        )
        return value.split('|')
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .sortedBy { url ->
                val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
                val language = host.substringBefore(".wikipedia.org")
                languagePriority[language] ?: Int.MAX_VALUE
            }
            .take(limit.coerceIn(0, 20))
    }

    private data class WikipediaPageRef(val host: String, val title: String)

    private fun wikipediaCacheKey(host: String, title: String, width: Int): String =
        "${host.lowercase()}|${normalizeWikipediaTitle(title)}@$width"

    private fun resolvedWikipediaThumbnail(
        value: String?,
        images: Map<String, String>,
        width: Int = 480
    ): String? {
        val page = wikipediaPageRef(value) ?: return null
        val key = wikipediaCacheKey(page.host, page.title, width)
        return images[key] ?: wikipediaImageCache[key]?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }?.value
    }

    private fun wikipediaPageRef(value: String?): WikipediaPageRef? {
        if (value.isNullOrBlank()) return null
        val uri = runCatching { java.net.URI(value.trim()) }.getOrNull() ?: return null
        if (uri.scheme?.equals("https", true) != true) return null
        val host = uri.host?.lowercase() ?: return null
        if (!host.matches(Regex("^[a-z-]+\\.wikipedia\\.org$"))) return null
        val rawTitle = uri.rawPath?.substringAfter("/wiki/", "")?.takeIf { it.isNotBlank() } ?: return null
        val title = runCatching {
            URLDecoder.decode(rawTitle.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        }.getOrDefault(rawTitle).replace('_', ' ')
        return title.takeIf { it.isNotBlank() }?.let { WikipediaPageRef(host, it) }
    }

    private fun normalizeWikipediaTitle(value: String): String =
        value.replace('_', ' ').trim().lowercase().replace(Regex("\\s+"), " ")

    private fun resolveCommonsImage(
        value: String?,
        alreadyResolved: Map<String, String>? = null,
        width: Int = 480
    ): String? {
        val title = commonsFileTitle(value) ?: return null
        val key = normalizeCommonsFileTitle(title)
        return alreadyResolved?.get(key)
            ?: commonsImageCache["${key}@$width"]?.takeIf { !it.isExpired(IMAGE_CACHE_TTL) }?.value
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
        // Missing-image metadata is retried sooner so a temporary Wikimedia timeout or
        // rate limit cannot leave a blank portrait cached for the whole metadata period.
        private const val IMAGE_MISS_CACHE_TTL = 10L * 60L * 1000L
        private const val IMAGE_CACHE_TTL = 30L * 24L * 60L * 60L * 1000L
        private val WIKIDATA_ID = Regex("^Q[1-9][0-9]*$")
        private val IMDB_TITLE_ID = Regex("^tt[0-9]+$")
        private val IMDB_NAME_ID = Regex("^nm[0-9]+$")

        internal fun shouldLoadSecondaryPortraitSources(candidateCount: Int, articleCount: Int): Boolean =
            candidateCount.coerceAtLeast(0) < 2 && articleCount > 2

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

        internal fun commonsImageReferencesForTest(value: String, limit: Int = 3): List<String> {
            if (value.isBlank()) return emptyList()
            return value.split('|')
                .map(String::trim)
                .filter { commonsFileTitleForTest(it) != null }
                .distinctBy { commonsFileTitleForTest(it)?.lowercase() }
                .take(limit.coerceIn(1, 5))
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
