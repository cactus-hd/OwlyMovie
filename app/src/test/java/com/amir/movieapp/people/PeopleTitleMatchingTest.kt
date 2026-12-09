package com.amir.movieapp.people

import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleTitleMatchingTest {
    @Test
    fun normalizesPunctuationAndWhitespace() {
        assertEquals(
            PeopleRepository.normalizeTitle("The Lord of the Rings: The Return of the King"),
            PeopleRepository.normalizeTitle("The Lord of the Rings — The Return of the King!")
        )
    }

    @Test
    fun normalizesAccentedLatinCharacters() {
        assertEquals(
            PeopleRepository.normalizeTitle("Amélie"),
            PeopleRepository.normalizeTitle("Amelie")
        )
    }

    @Test
    fun keepsDifferentTitlesDistinct() {
        val first = PeopleRepository.normalizeTitle("Dune")
        val second = PeopleRepository.normalizeTitle("Dune: Part Two")
        assertEquals(false, first == second)
    }

    @Test
    fun rejectsUnknownCatalogueYearWhenAReleaseYearIsRequired() {
        assertEquals(false, PeopleRepository.isYearCompatible(2023, 0))
    }

    @Test
    fun acceptsAdjacentReleaseYearForDifferentReleaseConventions() {
        assertEquals(true, PeopleRepository.isYearCompatible(2023, 2024))
        assertEquals(false, PeopleRepository.isYearCompatible(2023, 2025))
    }

    @Test
    fun allowsAnyYearOnlyWhenTheSourceHasNoYearRequirement() {
        assertEquals(true, PeopleRepository.isYearCompatible(null, 0))
        assertEquals(true, PeopleRepository.isYearCompatible(0, 1999))
    }

    @Test
    fun rejectsAmbiguousSameTitleWhenCatalogueHasNoYear() {
        assertEquals(true, PeopleRepository.hasAmbiguousTitleMatch(0, listOf(1984, 2024)))
        assertEquals(false, PeopleRepository.hasAmbiguousTitleMatch(0, listOf(2024)))
    }

    @Test
    fun rejectsEquallyCloseRemakes() {
        assertEquals(true, PeopleRepository.hasAmbiguousTitleMatch(2000, listOf(1999, 2001)))
        assertEquals(false, PeopleRepository.hasAmbiguousTitleMatch(2000, listOf(2000, 2001)))
    }
}
