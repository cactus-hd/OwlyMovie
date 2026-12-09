package com.amir.movieapp.people

data class PersonCredit(
    val wikidataId: String,
    val imdbId: String?,
    val name: String,
    val role: String,
    val imageUrl: String? = null,
    val fallbackImageUrl: String? = null,
    val description: String? = null,
    val sharedWorks: Int? = null,
    val alternativeImageUrls: List<String> = emptyList(),
    /** Raw, verified Wikidata P18 file references kept for asynchronous portrait resolution. */
    val commonsImageReferences: List<String> = emptyList(),
    /** Wikipedia sitelinks for this exact Wikidata person, ordered by preferred language. */
    val wikipediaArticleUrls: List<String> = emptyList(),
    /** True while primary/fallback image metadata is still being resolved in the background. */
    val portraitResolutionPending: Boolean = false
)

data class TitleCredits(
    val wikidataId: String,
    val imdbId: String?,
    val cast: List<PersonCredit>,
    val crew: List<PersonCredit>
)

data class PersonProfile(
    val wikidataId: String,
    val name: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val fallbackImageUrl: String? = null,
    val imageSourceUrl: String? = null,
    val born: String? = null,
    val died: String? = null,
    val imdbId: String? = null,
    val officialSite: String? = null,
    val wikipediaUrl: String? = null,
    val biography: String? = null,
    val alternativeImageUrls: List<String> = emptyList()
)

data class FilmographyItem(
    val id: String,
    val title: String,
    val year: Int? = null,
    val role: String,
    val contentType: String = "movie",
    val posterUrl: String? = null,
    val posterFallbackUrl: String? = null,
    val posterSourceUrl: String? = null,
    val description: String? = null
)

data class PersonPageData(
    val person: PersonProfile,
    val filmography: List<FilmographyItem>,
    val collaborators: List<PersonCredit>
)
