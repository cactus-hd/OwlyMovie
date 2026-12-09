package com.amir.movieapp.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.CachePolicy
import coil.request.SuccessResult
import com.amir.movieapp.people.FilmographyItem
import com.amir.movieapp.people.PersonCredit
import com.amir.movieapp.people.PersonPageData
import com.amir.movieapp.ui.components.AppText as Text
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.ui.theme.OwlySurfaceSoft
import com.amir.movieapp.viewModel.MovieViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared request builder for people artwork. Explicit cache keys let prefetch requests
 * populate the same disk/memory entries consumed by the visible cards.
 */
private fun buildPeopleImageRequest(
    context: android.content.Context,
    url: String
): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .setHeader("User-Agent", "OWLY-Android/1.0 (Android movie and TV metadata client)")
    .setHeader("Accept", "image/avif,image/webp,image/jpeg,image/png,image/*,*/*;q=0.8")
    // One URL must share cache entries between cast cards, profile headers and filmography.
    .memoryCacheKey("owly:people:$url")
    .diskCacheKey("owly:people:$url")
    .memoryCachePolicy(CachePolicy.ENABLED)
    .diskCachePolicy(CachePolicy.ENABLED)
    .networkCachePolicy(CachePolicy.ENABLED)
    .crossfade(140)
    .build()

@Composable
private fun rememberPeopleImageRequest(url: String?): ImageRequest? {
    val context = LocalContext.current
    return remember(context, url) {
        url?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
            ?.let { buildPeopleImageRequest(context, it) }
    }
}

@Composable
fun CastCrewSection(
    credits: com.amir.movieapp.people.TitleCredits?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onPersonClick: (PersonCredit) -> Unit
) {
    val context = LocalContext.current
    var failedPortraitIds by remember(credits?.wikidataId) { mutableStateOf(emptySet<String>()) }
    var photoRetryGeneration by remember(credits?.wikidataId) { mutableIntStateOf(0) }
    // Coil 2.4.0 has no request Priority API. Visible AsyncImage requests are started
    // immediately by the LazyRows. To avoid competing with them, prefetch only the
    // next off-screen cards, after a short delay and sequentially. The same explicit
    // cache keys are used by the visible cards and profile header.
    LaunchedEffect(credits) {
        delay(350)
        val nearFuturePeople = (
            credits?.cast.orEmpty().drop(3).take(2) +
                credits?.crew.orEmpty().drop(2).take(2)
            ).distinctBy { it.wikidataId }

        for (person in nearFuturePeople) {
            val candidates = (listOfNotNull(person.imageUrl, person.fallbackImageUrl) + person.alternativeImageUrls)
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)

            for (url in candidates) {
                val result = try {
                    context.imageLoader.execute(buildPeopleImageRequest(context, url))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (result is SuccessResult) break
            }
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        when {
            isLoading -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 54.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
            }
            credits == null -> Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(34.dp))
                Text("Cast & Crew unavailable", color = OwlyInk, style = MaterialTheme.typography.titleMedium)
                Text(
                    error ?: "Credits could not be matched for this title.",
                    color = OwlyMuted,
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    color = OwlySurfaceSoft,
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier.clickable(onClick = onRetry)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(17.dp))
                        Text("Try again", color = OwlyAccent, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            else -> {
                if (credits.cast.isNotEmpty()) {
                    PeopleHorizontalSection(
                        title = "Cast",
                        subtitle = "The people on screen",
                        people = credits.cast,
                        onPersonClick = onPersonClick,
                        retryGeneration = photoRetryGeneration,
                        onImageUnavailable = { personId -> failedPortraitIds = failedPortraitIds + personId }
                    )
                }
                val crewGroups = credits.crew.groupBy { it.role }
                crewGroups.forEach { (role, people) ->
                    PeopleHorizontalSection(
                        title = role.toDisplayRole(),
                        subtitle = "Behind the scenes",
                        people = people,
                        onPersonClick = onPersonClick,
                        retryGeneration = photoRetryGeneration,
                        onImageUnavailable = { personId -> failedPortraitIds = failedPortraitIds + personId }
                    )
                }
                if (credits.cast.isEmpty() && credits.crew.isEmpty()) {
                    Text(
                        "No cast or crew records were found for this title.",
                        color = OwlyMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 28.dp)
                    )
                }
                if (failedPortraitIds.isNotEmpty()) {
                    Surface(
                        color = OwlySurfaceSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(horizontal = 20.dp).clickable {
                            failedPortraitIds = emptySet()
                            photoRetryGeneration++
                            onRetry()
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(16.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text("Some portraits did not load", color = OwlyInk, style = MaterialTheme.typography.labelLarge)
                                Text("Retry missing photos", color = OwlyAccent, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text(
                    "Credits are sourced from Wikidata and may be incomplete for some titles.",
                    color = OwlyMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
        }
    }
}

@Composable
private fun PeopleHorizontalSection(
    title: String,
    subtitle: String,
    people: List<PersonCredit>,
    onPersonClick: (PersonCredit) -> Unit,
    retryGeneration: Int = 0,
    onImageUnavailable: (String) -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            items(people, key = { "${it.wikidataId}_${it.role}" }) { person ->
                PersonCreditCard(
                    person = person,
                    retryGeneration = retryGeneration,
                    onClick = { onPersonClick(person) },
                    onImageUnavailable = { onImageUnavailable(person.wikidataId) }
                )
            }
        }
    }
}

@Composable
private fun PersonCreditCard(
    person: PersonCredit,
    retryGeneration: Int,
    onClick: () -> Unit,
    onImageUnavailable: () -> Unit
) {
    val imageCandidates = remember(person.imageUrl, person.fallbackImageUrl, person.alternativeImageUrls) {
        (listOfNotNull(person.imageUrl, person.fallbackImageUrl) + person.alternativeImageUrls)
            .filter { it.isNotBlank() }
            .distinct()
    }
    // Keep failures by URL rather than by list index. When the repository resolves a
    // later Wikipedia thumbnail, the candidate list grows; a failed first URL must not
    // reset the card and get retried forever.
    var failedImageUrls by remember(person.wikidataId, retryGeneration) { mutableStateOf(emptySet<String>()) }
    var loadingImageUrl by remember(person.wikidataId, retryGeneration) { mutableStateOf<String?>(null) }
    val imageUrl = imageCandidates.firstOrNull { it !in failedImageUrls }
    val hasPortraitMetadata = person.commonsImageReferences.isNotEmpty() || person.wikipediaArticleUrls.isNotEmpty()
    val allCandidatesFailed = hasPortraitMetadata && imageUrl == null && !person.portraitResolutionPending
    val imageRequest = rememberPeopleImageRequest(imageUrl)
    LaunchedEffect(person.wikidataId, retryGeneration, allCandidatesFailed) {
        if (allCandidatesFailed) onImageUnavailable()
    }
    Column(
        modifier = Modifier.width(116.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(136.dp).clip(RoundedCornerShape(13.dp)).background(OwlySurfaceSoft),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageRequest ?: imageUrl,
                    contentDescription = person.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onLoading = { loadingImageUrl = imageUrl },
                    onSuccess = { if (loadingImageUrl == imageUrl) loadingImageUrl = null },
                    onError = {
                        failedImageUrls = failedImageUrls + imageUrl
                        if (loadingImageUrl == imageUrl) loadingImageUrl = null
                    }
                )
            }
            if (!imageUrl.isNullOrBlank() && loadingImageUrl == imageUrl) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(16.dp)
                )
            }
            if (imageUrl.isNullOrBlank()) {
                Surface(color = OwlyAccent.copy(alpha = 0.13f), shape = CircleShape, modifier = Modifier.size(54.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(person.name.firstOrNull()?.uppercase() ?: "?", color = OwlyAccent, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                if (person.portraitResolutionPending) {
                    CircularProgressIndicator(
                        color = OwlyAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 13.dp).size(15.dp)
                    )
                }
            }
        }
        Text(
            person.name,
            color = OwlyInk,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            person.sharedWorks?.let { "$it shared ${if (it == 1) "title" else "titles"}" }
                ?: person.role.toDisplayRole(),
            color = if (person.sharedWorks != null) OwlyAccent else OwlyMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}

@Composable
fun PersonScreen(
    navController: NavController,
    personId: String,
    role: String,
    movieViewModel: MovieViewModel
) {
    val state = movieViewModel.state
    val expectedPersonKey = "${personId.uppercase()}_${role.lowercase()}"
    val personPageBelongsToRoute = state.personPageKey == expectedPersonKey
    val personPage = state.personPage.takeIf { personPageBelongsToRoute }
    val isPersonPageLoading = personPageBelongsToRoute && state.isPersonPageLoading
    val personPageError = state.personPageError.takeIf { personPageBelongsToRoute }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var openingWorkId by rememberSaveable(personId, role) { mutableStateOf<String?>(null) }

    LaunchedEffect(personId, role) {
        movieViewModel.loadPersonPage(personId, role)
    }

    Scaffold(containerColor = OwlyBackground) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "person_hero") {
                PersonHero(
                    data = personPage,
                    role = role,
                    isLoading = isPersonPageLoading || !personPageBelongsToRoute,
                    onBack = { navController.popBackStack() },
                    onRetryPhoto = { movieViewModel.retryPersonPage(personId, role) }
                )
            }

            when {
                isPersonPageLoading || !personPageBelongsToRoute -> item(key = "person_loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
                    }
                }
                personPage == null -> item(key = "person_error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 35.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Profile unavailable", color = OwlyInk, style = MaterialTheme.typography.titleLarge)
                        Text(personPageError ?: "This person's details could not be loaded.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                        Surface(
                            color = OwlySurfaceSoft,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.clickable { movieViewModel.retryPersonPage(personId, role) }
                        ) {
                            Text("Try again", color = OwlyAccent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        }
                    }
                }
                else -> {
                    item(key = "person_overview") {
                        PersonOverview(personPage)
                    }
                    if (personPage.filmography.isNotEmpty()) {
                        item(key = "person_filmography") {
                            FilmographySection(
                                items = personPage.filmography,
                                openingWorkId = openingWorkId,
                                movieViewModel = movieViewModel,
                                onWorkClick = { work ->
                                    if (openingWorkId == null) {
                                        openingWorkId = work.id
                                        scope.launch {
                                            try {
                                                val localMatch = movieViewModel.findCatalogueMovie(
                                                    title = work.title,
                                                    year = work.year,
                                                    contentType = work.contentType
                                                )
                                                if (localMatch != null) {
                                                    openDetails(navController, localMatch.type, localMatch.id)
                                                } else {
                                                    val externalUrl = if (work.id.startsWith("tt")) {
                                                        "https://www.imdb.com/title/${work.id}/"
                                                    } else {
                                                        "https://www.wikidata.org/wiki/${work.id}"
                                                    }
                                                    runCatching { uriHandler.openUri(externalUrl) }.onFailure {
                                                        android.widget.Toast.makeText(context, "Could not open this title.", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            } finally {
                                                openingWorkId = null
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    } else {
                        item(key = "person_filmography_empty") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                                Text("Filmography", color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text("No linked film credits were found for this person yet.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (personPage.collaborators.isNotEmpty()) {
                        item(key = "person_collaborators") {
                            PeopleHorizontalSection(
                                title = "Frequent collaborators",
                                subtitle = "People connected through shared projects",
                                people = personPage.collaborators,
                                onPersonClick = { collaborator ->
                                    navController.navigate("Person screen/${collaborator.wikidataId}/${collaborator.role.replace(' ', '_')}")
                                }
                            )
                        }
                    } else {
                        item(key = "person_collaborators_empty") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                                Text("Frequent collaborators", color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text("No shared-credit data was found yet.", color = OwlyMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item(key = "person_sources") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Structured facts and credits: Wikidata (CC0). Biography: Wikipedia (CC BY-SA; see source article for its license). Coverage can vary by person.",
                                color = OwlyMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                    runCatching { uriHandler.openUri("https://www.wikidata.org/wiki/${personPage.person.wikidataId}") }
                                }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text("Wikidata item · CC0", color = OwlyAccent, style = MaterialTheme.typography.labelMedium)
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
                            }
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                    runCatching { uriHandler.openUri("https://creativecommons.org/licenses/by-sa/4.0/") }
                                }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text("About CC BY-SA license", color = OwlyAccent, style = MaterialTheme.typography.labelMedium)
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
                            }
                            personPage.person.imageSourceUrl?.let { url ->
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCatching { uriHandler.openUri(url) } }.padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                    if (url.contains("commons.wikimedia.org", ignoreCase = true)) "Photo source · Wikimedia Commons" else "Photo source · Wikipedia",
                                    color = OwlyAccent,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
                                }
                            }
                            personPage.person.wikipediaUrl?.let { url ->
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCatching { uriHandler.openUri(url) } }.padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("Read full biography", color = OwlyAccent, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonHero(
    data: PersonPageData?,
    role: String,
    isLoading: Boolean,
    onBack: () -> Unit,
    onRetryPhoto: () -> Unit
) {
    val heroImageCandidates = remember(data?.person?.imageUrl, data?.person?.fallbackImageUrl, data?.person?.alternativeImageUrls) {
        (listOfNotNull(data?.person?.imageUrl, data?.person?.fallbackImageUrl) + data?.person?.alternativeImageUrls.orEmpty())
            .filter { it.isNotBlank() }
            .distinct()
    }
    var failedHeroUrls by remember(data?.person?.wikidataId) { mutableStateOf(emptySet<String>()) }
    var loadingHeroUrl by remember(data?.person?.wikidataId) { mutableStateOf<String?>(null) }
    val heroImageUrl = heroImageCandidates.firstOrNull { it !in failedHeroUrls }
    val allHeroCandidatesFailed = heroImageCandidates.isNotEmpty() && heroImageUrl == null
    val heroImageRequest = rememberPeopleImageRequest(heroImageUrl)
    Box(
        modifier = Modifier.fillMaxWidth().height(350.dp).background(Color(0xFF11151D))
    ) {
        if (!heroImageUrl.isNullOrBlank()) {
            AsyncImage(
                model = heroImageRequest ?: heroImageUrl,
                contentDescription = data?.person?.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onLoading = { loadingHeroUrl = heroImageUrl },
                onSuccess = { if (loadingHeroUrl == heroImageUrl) loadingHeroUrl = null },
                onError = {
                    failedHeroUrls = failedHeroUrls + heroImageUrl
                    if (loadingHeroUrl == heroImageUrl) loadingHeroUrl = null
                }
            )
        }
        if (!heroImageUrl.isNullOrBlank() && loadingHeroUrl == heroImageUrl) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(28.dp)
            )
        }
        if (heroImageUrl.isNullOrBlank()) {
            Surface(
                color = OwlyAccent.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center).size(112.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        data?.person?.name?.firstOrNull()?.uppercase() ?: "?",
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (allHeroCandidatesFailed && data != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.Center).padding(top = 142.dp).clickable {
                    failedHeroUrls = emptySet()
                    onRetryPhoto()
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Retry photo", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.48f),
                    0.42f to Color.Black.copy(alpha = 0.22f),
                    1f to Color.Black.copy(alpha = 0.94f)
                )
            )
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 10.dp)
                .size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 23.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(color = OwlyAccent.copy(alpha = 0.94f), shape = RoundedCornerShape(7.dp)) {
                Text(role.toDisplayRole(), color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
            }
            Text(
                data?.person?.name ?: if (isLoading) "Loading profile…" else "Profile unavailable",
                color = Color.White,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            data?.person?.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PersonOverview(data: PersonPageData) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        val dateFacts = listOfNotNull(
            data.person.born?.takeIf { it.isNotBlank() }?.let { "Born" to it },
            data.person.died?.takeIf { it.isNotBlank() }?.let { "Died" to it }
        )
        if (dateFacts.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                dateFacts.forEach { (label, date) ->
                    Surface(color = OwlySurface, shape = RoundedCornerShape(11.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(15.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(label, color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                                Text(date, color = OwlyInk, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        val biography = data.person.biography?.takeIf { it.isNotBlank() } ?: data.person.description.orEmpty()
        if (biography.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Biography", color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    biography,
                    color = OwlyMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 23.sp,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        data.person.officialSite?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { site ->
            val uriHandler = LocalUriHandler.current
            Row(
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { runCatching { uriHandler.openUri(site) } }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("Official website", color = OwlyAccent, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
            }
        }
        data.person.imdbId?.let { imdbId ->
            val url = "https://www.imdb.com/name/$imdbId/"
            val uriHandler = LocalUriHandler.current
            Row(
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { runCatching { uriHandler.openUri(url) } }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("IMDb profile", color = OwlyAccent, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun FilmographySection(
    items: List<FilmographyItem>,
    openingWorkId: String?,
    movieViewModel: MovieViewModel,
    onWorkClick: (FilmographyItem) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Filmography", color = OwlyInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Selected works and credited roles", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            items(items, key = { it.id }) { item ->
                LaunchedEffect(item.id, item.title, item.year, item.contentType) {
                    movieViewModel.loadFilmographyPoster(item)
                }
                val cataloguePoster = movieViewModel.state.filmographyPosterUrls[item.id]
                // Prefer OWLY's real poster, then Commons, then the Wikipedia page image.
                // Every candidate gets a chance to load before the placeholder is shown.
                val posterCandidates = remember(cataloguePoster, item.posterUrl, item.posterFallbackUrl) {
                    listOfNotNull(
                        cataloguePoster?.takeIf { it.isNotBlank() },
                        item.posterUrl?.takeIf { it.isNotBlank() },
                        item.posterFallbackUrl?.takeIf { it.isNotBlank() }
                    ).distinct()
                }
                var posterCandidateIndex by remember(cataloguePoster, item.posterUrl, item.posterFallbackUrl) {
                    mutableStateOf(0)
                }
                val posterUrl = posterCandidates.getOrNull(posterCandidateIndex)
                val showingCataloguePoster = !cataloguePoster.isNullOrBlank() && posterUrl == cataloguePoster
                val posterImageRequest = rememberPeopleImageRequest(posterUrl)
                var imageFailed by remember(posterUrl) { mutableStateOf(false) }
                Column(
                    modifier = Modifier.width(132.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = openingWorkId == null, onClick = { onWorkClick(item) }),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(13.dp)).background(OwlySurfaceSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!posterUrl.isNullOrBlank() && !imageFailed) {
                            AsyncImage(
                                model = posterImageRequest ?: posterUrl,
                                contentDescription = item.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                onError = {
                                    if (posterCandidateIndex < posterCandidates.lastIndex) {
                                        posterCandidateIndex += 1
                                    } else {
                                        imageFailed = true
                                    }
                                }
                            )
                        }
                        if (posterUrl.isNullOrBlank() || imageFailed) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = OwlyMuted, modifier = Modifier.size(30.dp))
                        }
                        if (openingWorkId == item.id) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.46f)), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(25.dp))
                            }
                        }
                    }
                    Text(item.title, color = OwlyInk, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        item.year?.let { Text(it.toString(), color = OwlyMuted, style = MaterialTheme.typography.labelSmall) }
                        Text(item.role, color = OwlyAccent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    item.posterSourceUrl?.takeIf { !showingCataloguePoster }?.let { sourceUrl ->
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                                runCatching { uriHandler.openUri(sourceUrl) }
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("Image source", color = OwlyMuted, style = MaterialTheme.typography.labelSmall)
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open image source", tint = OwlyMuted, modifier = Modifier.size(11.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun String.toDisplayRole(): String = when (lowercase().replace('_', ' ')) {
    "cast" -> "Actor"
    "director" -> "Director"
    "writer" -> "Writer"
    "composer" -> "Composer"
    "producer" -> "Producer"
    "cinematographer" -> "Cinematographer"
    "editor" -> "Editor"
    "production designer" -> "Production Designer"
    "costume designer" -> "Costume Designer"
    "collaborator" -> "Collaborator"
    else -> replaceFirstChar { it.uppercase() }
}
