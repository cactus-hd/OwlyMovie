package com.amir.movieapp.viewModel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.movieapp.models.ContentType
import com.amir.movieapp.models.FilterType
import com.amir.movieapp.models.Genre
import com.amir.movieapp.models.Movie
import com.amir.movieapp.models.Poster
import com.amir.movieapp.models.Season
import com.amir.movieapp.models.Series
import com.amir.movieapp.people.TitleCredits
import com.amir.movieapp.people.PersonPageData
import com.amir.movieapp.people.FilmographyItem
import com.amir.movieapp.models.isAllowedCatalogueItem
import com.amir.movieapp.people.PeopleRepository
import com.amir.movieapp.repository.GenreRepository
import com.amir.movieapp.repository.MovieRepository
import com.amir.movieapp.repository.SearchRepository
import com.amir.movieapp.repository.SeasonsRepository
import com.amir.movieapp.repository.SeriesRepository
import com.amir.movieapp.utils.WatchlistManager
import com.amir.movieapp.utils.LastWatchedManager
import com.amir.movieapp.utils.EpisodeProgress
import com.amir.movieapp.utils.EpisodeTrackingLaunch
import com.amir.movieapp.utils.EpisodeTrackerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MovieViewModel : ViewModel() {

    private val movieRepository = MovieRepository()
    private val seriesRepository = SeriesRepository()
    private val genreRepository = GenreRepository()
    private val searchRepository = SearchRepository()
    private val seasonsRepository = SeasonsRepository()
    private val peopleRepository = PeopleRepository()

    var state by mutableStateOf(ScreenState())
        private set

    private var searchJob: Job? = null
    private var contentJob: Job? = null
    private var detailsJob: Job? = null
    private var recommendationPoolJob: Job? = null
    private var peopleCreditsJob: Job? = null
    private var personPageJob: Job? = null
    private var peopleCreditsRequestKey: String? = null
    private var personPageRequestKey: String? = null
    private val filmographyPosterJobs = mutableMapOf<String, Job>()
    private val attemptedFilmographyPosterLookups = mutableSetOf<String>()
    private val episodeProgressRefreshVersions = mutableMapOf<Int, Long>()
    // Serialize manual watched toggles and refresh reads so an older preference snapshot
    // cannot overtake a user action while running on different IO workers.
    private val episodeProgressMutationMutex = Mutex()
    private var recommendationPoolLoaded = false
    private var contentRequestVersion = 0
    private var consecutiveFilteredPages = 0
    private val maxConsecutiveFilteredPages = 8

    init {
        loadGenres()
        loadNextItems()
    }

    private fun loadGenres() {
        viewModelScope.launch {
            val genresList = genreRepository.getGenres()
            state = state.copy(genres = genresList)
        }
    }

    fun onContentTypeChanged(type: ContentType) {
        if (state.contentType == type) return
        resetCatalog { it.copy(contentType = type) }
    }

    fun onGenreSelected(genreId: Int) {
        if (state.selectedGenreId == genreId) return
        resetCatalog { it.copy(selectedGenreId = genreId) }
    }

    fun onFilterTypeSelected(filterType: FilterType) {
        if (state.filterType == filterType) return
        resetCatalog { it.copy(filterType = filterType) }
    }

    fun onCatalogFiltersChanged(filterType: FilterType, genreId: Int) {
        if (state.filterType == filterType && state.selectedGenreId == genreId) return
        resetCatalog {
            it.copy(filterType = filterType, selectedGenreId = genreId)
        }
    }

    private fun resetCatalog(transform: (ScreenState) -> ScreenState) {
        contentRequestVersion++
        consecutiveFilteredPages = 0
        contentJob?.cancel()
        state = transform(state).copy(
            movies = emptyList(),
            page = 0,
            isEndReached = false,
            isLoading = false,
            error = null
        )
        loadNextItems()
    }

    fun retryCatalog() {
        if (state.isLoading) return
        if (state.isEndReached) {
            contentRequestVersion++
            consecutiveFilteredPages = 0
            state = state.copy(page = 0, isEndReached = false, error = null)
        }
        loadNextItems()
    }

    fun loadNextItems() {
        if (state.isLoading || state.isEndReached) return

        val requestVersion = contentRequestVersion
        val requestedPage = state.page
        val requestedType = state.contentType
        val requestedGenre = state.selectedGenreId
        val requestedFilter = state.filterType

        contentJob = viewModelScope.launch {
            state = state.copy(isLoading = true, error = null)
            try {
                val newItems: List<Movie> = if (requestedType == ContentType.MOVIES) {
                    movieRepository.getMovies(
                        page = requestedPage,
                        genreId = requestedGenre,
                        filterType = requestedFilter
                    )
                } else {
                    seriesRepository.getSeries(
                        page = requestedPage,
                        genreId = requestedGenre,
                        filterType = requestedFilter
                    ).map { it.toMovie() }
                }

                if (requestVersion != contentRequestVersion) return@launch

                val safeItems = newItems.filter { it.isAllowedCatalogueItem() }
                val knownKeys = state.movies.mapTo(mutableSetOf()) { "${it.type}_${it.id}" }
                val uniqueItems = safeItems.filter { "${it.type}_${it.id}" !in knownKeys }

                if (uniqueItems.isEmpty() && newItems.isNotEmpty() && consecutiveFilteredPages < maxConsecutiveFilteredPages) {
                    consecutiveFilteredPages++
                    state = state.copy(page = requestedPage + 1, isLoading = false, error = null)
                    loadNextItems()
                    return@launch
                }

                if (uniqueItems.isEmpty()) {
                    state = state.copy(isEndReached = true, isLoading = false)
                } else {
                    consecutiveFilteredPages = 0
                    state = state.copy(
                        movies = state.movies + uniqueItems,
                        page = requestedPage + 1,
                        isLoading = false,
                        isEndReached = false
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestVersion == contentRequestVersion) {
                    state = state.copy(
                        error = error.message ?: "Failed to fetch content",
                        isLoading = false
                    )
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchJob?.cancel()
        if (query.trim().isEmpty()) {
            state = state.copy(
                searchQuery = query,
                searchResults = emptyList(),
                isSearchLoading = false,
                searchError = null
            )
            return
        }

        state = state.copy(
            searchQuery = query,
            searchResults = emptyList(),
            isSearchLoading = true,
            searchError = null
        )
        searchJob = viewModelScope.launch {
            delay(350)
            try {
                val result = searchRepository.search(query.trim())
                state = state.copy(
                    searchResults = result.posters.filter { it.isAllowedCatalogueItem() },
                    isSearchLoading = false
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state = state.copy(
                    searchError = error.message ?: "Search failed",
                    isSearchLoading = false
                )
            }
        }
    }

    fun loadMovieDetails(id: Int, isSeries: Boolean) {
        detailsJob?.cancel()
        if (!isSeries) {
            state = state.copy(isDetailsLoading = false, detailsError = null, seasons = emptyList())
            return
        }

        detailsJob = viewModelScope.launch {
            state = state.copy(
                isDetailsLoading = true,
                detailsError = null,
                selectedMovie = null,
                selectedSeries = null,
                seasons = emptyList()
            )
            try {
                val seasonsList = seasonsRepository.getSeasons(id)
                state = state.copy(seasons = seasonsList, isDetailsLoading = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state = state.copy(
                    detailsError = error.message ?: "Error loading details",
                    isDetailsLoading = false
                )
            }
        }
    }

    fun loadTitleCredits(movie: Movie) {
        if (movie.id <= 0 || movie.title.isBlank() || movie.title == "Title unavailable") return
        val requestKey = "${movie.type}_${movie.id}_${PeopleRepository.normalizeCatalogueTitle(movie.title)}_${movie.year}"
        if (peopleCreditsRequestKey == requestKey &&
            (state.isPeopleCreditsLoading || state.peopleCredits != null || state.peopleCreditsError != null)
        ) return

        peopleCreditsJob?.cancel()
        peopleCreditsRequestKey = requestKey
        state = state.copy(
            peopleCreditsKey = requestKey,
            peopleCredits = null,
            isPeopleCreditsLoading = true,
            peopleCreditsError = null
        )
        peopleCreditsJob = viewModelScope.launch {
            try {
                // Publish verified names/roles as soon as the title credits arrive. Portrait
                // metadata is deliberately resolved in later tiers so slow image hosts never
                // block the Cast & Crew content itself.
                val result = peopleRepository.getTitleCredits(movie.title, movie.year, movie.type)
                if (peopleCreditsRequestKey != requestKey) return@launch

                state = state.copy(
                    peopleCredits = result,
                    isPeopleCreditsLoading = false,
                    peopleCreditsError = if (result == null) {
                        "Cast and crew information could not be matched for this title."
                    } else null
                )

                if (result != null) {
                    val primary = try {
                        peopleRepository.resolvePrimaryTitlePortraits(result)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        result
                    }
                    if (peopleCreditsRequestKey != requestKey) return@launch
                    state = state.copy(peopleCredits = primary)

                    // The second tier is independent of the first. A broken Commons/P18 or
                    // first-language thumbnail must not prevent other sitelinks from being
                    // offered to Coil as alternatives.
                    val fallback = try {
                        peopleRepository.resolveFallbackTitlePortraits(primary)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        primary.copy(
                            cast = primary.cast.map { it.copy(portraitResolutionPending = false) },
                            crew = primary.crew.map { it.copy(portraitResolutionPending = false) }
                        )
                    }
                    if (peopleCreditsRequestKey == requestKey) {
                        state = state.copy(peopleCredits = fallback)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (peopleCreditsRequestKey == requestKey) {
                    state = state.copy(
                        isPeopleCreditsLoading = false,
                        peopleCreditsError = error.message ?: "Could not load cast and crew."
                    )
                }
            }
        }
    }

    fun retryTitleCredits(movie: Movie) {
        peopleCreditsRequestKey = null
        peopleRepository.invalidateTitleCredits(movie.title, movie.year, movie.type)
        loadTitleCredits(movie)
    }

    fun loadPersonPage(wikidataId: String, role: String) {
        val requestKey = "${wikidataId.uppercase()}_${role.lowercase()}"
        if (personPageRequestKey == requestKey &&
            (state.isPersonPageLoading || state.personPage != null || state.personPageError != null)
        ) return

        personPageJob?.cancel()
        personPageRequestKey = requestKey
        state = state.copy(
            personPageKey = requestKey,
            personPage = null,
            isPersonPageLoading = true,
            personPageError = null
        )
        personPageJob = viewModelScope.launch {
            try {
                val result = peopleRepository.getPersonPage(wikidataId, role)
                if (personPageRequestKey == requestKey) {
                    state = state.copy(
                        personPage = result,
                        isPersonPageLoading = false,
                        personPageError = if (result == null) "Person information is not available right now." else null
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (personPageRequestKey == requestKey) {
                    state = state.copy(
                        isPersonPageLoading = false,
                        personPageError = error.message ?: "Could not load this profile."
                    )
                }
            }
        }
    }

    fun retryPersonPage(wikidataId: String, role: String) {
        personPageRequestKey = null
        peopleRepository.invalidatePersonPage(wikidataId)
        loadPersonPage(wikidataId, role)
    }

    suspend fun findCatalogueMovie(title: String, year: Int?, contentType: String): Movie? {
        // A missing year is acceptable only when an exact title + type resolves to one
        // unique catalogue item. Multiple remakes remain ambiguous and are never guessed.
        val normalizedType = if (contentType.equals("series", true) || contentType.equals("serie", true)) "serie" else "movie"
        val normalizedTitle = PeopleRepository.normalizeCatalogueTitle(title)
        val searchTitle = PeopleRepository.cleanCatalogueTitle(title)
        val localItems = (state.movies + state.resolvedMovies + state.watchlistMovies + state.recommendationPool + state.searchResults.map { it.toMovie() })
            .distinctBy { "${it.type}_${it.id}" }
        val localMatches = localItems.filter { item ->
            val itemType = if (item.type.equals("serie", true) || item.type.equals("series", true)) "serie" else "movie"
            itemType == normalizedType &&
                PeopleRepository.normalizeCatalogueTitle(item.title) == normalizedTitle &&
                PeopleRepository.isYearCompatible(year, item.year)
        }
        // If more than one catalogue item matches, do not guess which remake/version was meant.
        localMatches.singleOrNull()?.let { return it }

        return try {
            val matches = searchRepository.search(searchTitle).posters
            val posterMatches = matches.filter { poster ->
                val posterType = if (poster.type.equals("serie", true) || poster.type.equals("series", true)) "serie" else "movie"
                posterType == normalizedType &&
                    PeopleRepository.normalizeCatalogueTitle(poster.title) == normalizedTitle &&
                    PeopleRepository.isYearCompatible(year, poster.year)
            }
            posterMatches.singleOrNull()?.toMovie()?.also { resolved ->
                state = state.copy(
                    resolvedMovies = (state.resolvedMovies.filterNot { it.id == resolved.id && it.type == resolved.type } + resolved)
                        .takeLast(20)
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolve a filmography card to OWLY's own catalogue poster on demand.
     * The LazyRow calls this only for cards close to the viewport, avoiding dozens
     * of search requests when a long filmography is opened.
     */
    fun loadFilmographyPoster(item: FilmographyItem) {
        val key = item.id
        if (key.isBlank() || key in attemptedFilmographyPosterLookups || filmographyPosterJobs[key]?.isActive == true) return

        val normalizedType = if (
            item.contentType.equals("serie", true) || item.contentType.equals("series", true) || item.contentType.equals("tv", true)
        ) "serie" else "movie"
        val normalizedTitle = PeopleRepository.normalizeCatalogueTitle(item.title)
        val searchTitle = PeopleRepository.cleanCatalogueTitle(item.title)

        val localMatches = (
            state.movies + state.resolvedMovies + state.watchlistMovies + state.recommendationPool +
                state.searchResults.map { it.toMovie() }
            ).distinctBy { "${it.type}_${it.id}" }.filter { movie ->
                val movieType = if (movie.type.equals("serie", true) || movie.type.equals("series", true)) "serie" else "movie"
                movieType == normalizedType &&
                    PeopleRepository.normalizeCatalogueTitle(movie.title) == normalizedTitle &&
                    PeopleRepository.isYearCompatible(item.year, movie.year)
            }

        val localPoster = localMatches.singleOrNull()?.let { movie ->
            movie.image.takeIf { it.isNotBlank() } ?: movie.cover.takeIf { it.isNotBlank() }
        }
        if (!localPoster.isNullOrBlank()) {
            attemptedFilmographyPosterLookups += key
            state = state.copy(filmographyPosterUrls = state.filmographyPosterUrls + (key to localPoster))
            return
        }

        attemptedFilmographyPosterLookups += key
        filmographyPosterJobs[key] = viewModelScope.launch {
            try {
                val matches = searchRepository.search(searchTitle).posters.filter { poster ->
                    val posterType = if (
                        poster.type.equals("serie", true) || poster.type.equals("series", true) || poster.type.equals("tv", true)
                    ) "serie" else "movie"
                    posterType == normalizedType &&
                        PeopleRepository.normalizeCatalogueTitle(poster.title) == normalizedTitle &&
                        PeopleRepository.isYearCompatible(item.year, poster.year)
                }
                val poster = matches.singleOrNull()
                val catalogueMovie = poster?.toMovie()
                val posterUrl = catalogueMovie?.image?.takeIf { it.isNotBlank() }
                    ?: catalogueMovie?.cover?.takeIf { it.isNotBlank() }
                    ?: ""
                state = state.copy(
                    resolvedMovies = if (catalogueMovie != null) {
                        (state.resolvedMovies.filterNot { it.id == catalogueMovie.id && it.type == catalogueMovie.type } + catalogueMovie).takeLast(20)
                    } else state.resolvedMovies,
                    filmographyPosterUrls = state.filmographyPosterUrls + (key to posterUrl)
                )
            } catch (cancelled: CancellationException) {
                attemptedFilmographyPosterLookups.remove(key)
                throw cancelled
            } catch (_: Exception) {
                // Keep the external fallback poster visible and allow a later profile
                // visit to retry after a temporary catalogue/network failure.
                attemptedFilmographyPosterLookups.remove(key)
                state = state.copy(filmographyPosterUrls = state.filmographyPosterUrls + (key to ""))
            } finally {
                filmographyPosterJobs.remove(key)
            }
        }
    }

    fun setDetailsMovie(movie: Movie) {
        state = state.copy(selectedMovie = movie)
    }

    fun setDetailsSeries(series: Series) {
        state = state.copy(selectedSeries = series)
    }

    fun loadWatchlist(context: Context) {
        state = state.copy(watchlistMovies = WatchlistManager.getWatchlist(context))
    }

    fun loadLastWatched(context: Context) {
        val lastWatched = LastWatchedManager.load(context)
        state = state.copy(lastWatchedMovie = lastWatched)
        if (lastWatched != null) loadRecommendationPool()
    }

    /** Called only when a valid stream is selected and playback is about to start. */
    fun recordLastWatched(context: Context, movie: Movie) {
        if (LastWatchedManager.save(context, movie)) {
            state = state.copy(lastWatchedMovie = movie)
            loadRecommendationPool()
        }
    }

    private fun loadRecommendationPool() {
        if (recommendationPoolLoaded || recommendationPoolJob?.isActive == true) return

        recommendationPoolJob = viewModelScope.launch {
            state = state.copy(isRecommendationLoading = true)
            try {
                val movieRequest = async {
                    try {
                        movieRepository.getMovies(page = 0, genreId = 0, filterType = FilterType.DEFAULT) to true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList<Movie>() to false
                    }
                }
                val seriesRequest = async {
                    try {
                        seriesRepository.getSeries(page = 0, genreId = 0, filterType = FilterType.DEFAULT)
                            .map { it.toMovie() } to true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList<Movie>() to false
                    }
                }

                val (movieItems, movieRequestSucceeded) = movieRequest.await()
                val (seriesItems, seriesRequestSucceeded) = seriesRequest.await()
                val fetched = (movieItems + seriesItems)
                    .filter { it.isAllowedCatalogueItem() && it.id > 0 && it.title.isNotBlank() }
                    .distinctBy { "${it.type}_${it.id}" }

                if (movieRequestSucceeded || seriesRequestSucceeded) {
                    recommendationPoolLoaded = true
                }
                state = state.copy(
                    recommendationPool = fetched,
                    isRecommendationLoading = false
                )
            } catch (cancelled: CancellationException) {
                state = state.copy(isRecommendationLoading = false)
                throw cancelled
            } catch (_: Exception) {
                state = state.copy(isRecommendationLoading = false)
            }
        }
    }


    fun refreshEpisodeProgress(context: Context, seriesId: Int) {
        if (seriesId <= 0) return
        val requestVersion = (episodeProgressRefreshVersions[seriesId] ?: 0L) + 1L
        episodeProgressRefreshVersions[seriesId] = requestVersion
        viewModelScope.launch {
            val progress = episodeProgressMutationMutex.withLock {
                withContext(Dispatchers.IO) {
                    EpisodeTrackerManager.getSeriesProgress(context.applicationContext, seriesId)
                }
            }
            if (episodeProgressRefreshVersions[seriesId] == requestVersion) {
                // Keep cached progress for other series in the ViewModel. A late player
                // callback must not wipe the currently opened series' progress map.
                val retained = state.episodeProgress.filterValues { it.seriesId != seriesId }
                state = state.copy(episodeProgress = retained + progress)
            }
        }
    }

    fun setEpisodeWatched(context: Context, tracking: EpisodeTrackingLaunch, watched: Boolean) {
        if (tracking.seriesId <= 0 || tracking.progressKey.isBlank()) return
        // Invalidate any refresh already reading the old preference snapshot. Otherwise
        // that older callback could replace the state just after this user's tap.
        val requestVersion = (episodeProgressRefreshVersions[tracking.seriesId] ?: 0L) + 1L
        episodeProgressRefreshVersions[tracking.seriesId] = requestVersion
        viewModelScope.launch {
            val progress = episodeProgressMutationMutex.withLock {
                withContext(Dispatchers.IO) {
                    EpisodeTrackerManager.setWatched(context.applicationContext, tracking, watched)
                    EpisodeTrackerManager.getSeriesProgress(context.applicationContext, tracking.seriesId)
                }
            }
            if (episodeProgressRefreshVersions[tracking.seriesId] == requestVersion) {
                val retained = state.episodeProgress.filterValues { it.seriesId != tracking.seriesId }
                state = state.copy(episodeProgress = retained + progress)
            }
        }
    }

    fun toggleWatchlist(context: Context, movie: Movie) {
        WatchlistManager.toggleWatchlist(context, movie)
        loadWatchlist(context)
    }

    fun isInWatchlist(movieId: Int, type: String? = null): Boolean = state.watchlistMovies.any { saved ->
        saved.id == movieId && (type == null || saved.type == type)
    }
}

data class ScreenState(
    val contentType: ContentType = ContentType.MOVIES,
    val selectedGenreId: Int = 0,
    val genres: List<Genre> = emptyList(),
    val filterType: FilterType = FilterType.DEFAULT,
    val movies: List<Movie> = emptyList(),
    val resolvedMovies: List<Movie> = emptyList(),
    val watchlistMovies: List<Movie> = emptyList(),
    val lastWatchedMovie: Movie? = null,
    val recommendationPool: List<Movie> = emptyList(),
    val isRecommendationLoading: Boolean = false,
    val page: Int = 0,
    val isEndReached: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val searchResults: List<Poster> = emptyList(),
    val isSearchLoading: Boolean = false,
    val searchError: String? = null,
    val selectedMovie: Movie? = null,
    val selectedSeries: Series? = null,
    val seasons: List<Season> = emptyList(),
    val isDetailsLoading: Boolean = false,
    val detailsError: String? = null,
    val episodeProgress: Map<String, EpisodeProgress> = emptyMap(),
    val peopleCreditsKey: String? = null,
    val peopleCredits: TitleCredits? = null,
    val isPeopleCreditsLoading: Boolean = false,
    val peopleCreditsError: String? = null,
    val personPageKey: String? = null,
    val personPage: PersonPageData? = null,
    val isPersonPageLoading: Boolean = false,
    val personPageError: String? = null,
    val filmographyPosterUrls: Map<String, String> = emptyMap()
)
