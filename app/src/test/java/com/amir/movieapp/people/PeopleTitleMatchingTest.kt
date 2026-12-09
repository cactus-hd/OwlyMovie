package com.amir.movieapp.people

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleTitleMatchingTest {
    @Test
    fun stripsPersianTheatricalReleaseLabelBeforeMatching() {
        assertEquals(
            "Violent Night 2",
            PeopleRepository.cleanCatalogueTitle("Violent Night 2 (نسخه پرده ای)")
        )
        assertEquals(
            PeopleRepository.normalizeTitle("Violent Night 2"),
            PeopleRepository.normalizeCatalogueTitle("Violent Night 2 (نسخه پرده‌ای)")
        )
    }

    @Test
    fun stripsTheExactPersianTheatricalLabelShownInCatalogue() {
        assertEquals(
            "Violent Night 2",
            PeopleRepository.cleanCatalogueTitle("Violent Night 2 ( نسخه پرده ای )")
        )
    }

    @Test
    fun stripsUnbracketedDubAndQualityLabels() {
        assertEquals("Movie Name", PeopleRepository.cleanCatalogueTitle("Movie Name - دوبله فارسی"))
        assertEquals("Movie Name", PeopleRepository.cleanCatalogueTitle("Movie Name | 1080p WEB-DL"))
    }

    @Test
    fun preservesMeaningfulYearParentheses() {
        assertEquals("The Batman (2022)", PeopleRepository.cleanCatalogueTitle("The Batman (2022)"))
        assertEquals("Dune: Part Two (2024)", PeopleRepository.cleanCatalogueTitle("Dune: Part Two (2024)"))
    }

    @Test
    fun preservesPersianParentheticalTextThatIsNotAReleaseLabel() {
        assertEquals("A Hero (قهرمان)", PeopleRepository.cleanCatalogueTitle("A Hero (قهرمان)"))
    }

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
    fun parsesWikidataDateTimesWithLeadingPlusSign() {
        assertEquals(2026, PeopleRepository.parseWikidataYear("+2026-12-04T00:00:00Z"))
        assertEquals(2026, PeopleRepository.parseWikidataYear("2026-12-04T00:00:00Z"))
        assertEquals(-44, PeopleRepository.parseWikidataYear("-0044-03-15T00:00:00Z"))
        assertNull(PeopleRepository.parseWikidataYear("not-a-date"))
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
