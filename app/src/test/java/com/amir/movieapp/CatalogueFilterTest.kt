package com.amir.movieapp

import com.amir.movieapp.models.isAllowedImdbScore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueFilterTest {
    @Test
    fun hidesPerfectTenPromotionalEntries() {
        assertFalse(isAllowedImdbScore(10.0))
        assertFalse(isAllowedImdbScore(10.1))
    }

    @Test
    fun keepsNormalRatingsAndUnknownScores() {
        assertTrue(isAllowedImdbScore(9.9))
        assertTrue(isAllowedImdbScore(7.4))
        assertTrue(isAllowedImdbScore(0.0))
    }

    @Test
    fun rejectsInvalidNumericScores() {
        assertFalse(isAllowedImdbScore(Double.NaN))
        assertFalse(isAllowedImdbScore(Double.POSITIVE_INFINITY))
        assertFalse(isAllowedImdbScore(Double.NEGATIVE_INFINITY))
    }
}
