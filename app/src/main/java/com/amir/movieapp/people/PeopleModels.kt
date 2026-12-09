package com.amir.movieapp.people

data class PersonCredit(
    val wikidataId: String,
    val imdbId: String?,
    val name: String,
    val role: String,
    val imageUrl: String? = null,
    val fallbackImageUrl: String? = null,
    val description: String? = null,
    val sharedWorks: Int? = null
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
