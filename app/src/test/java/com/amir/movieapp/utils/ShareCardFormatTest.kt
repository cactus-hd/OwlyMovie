package com.amir.movieapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardFormatTest {
    @Test
    fun socialFormatsUseExpectedAspectRatios() {
        assertEquals(1080f / 1395f, ShareCardFormat.PORTRAIT.width.toFloat() / ShareCardFormat.PORTRAIT.height, 0.0001f)
        assertEquals(9f / 16f, ShareCardFormat.STORY.width.toFloat() / ShareCardFormat.STORY.height, 0.0001f)
        assertEquals(1f, ShareCardFormat.SQUARE.width.toFloat() / ShareCardFormat.SQUARE.height, 0.0001f)
        assertEquals(1200f / 630f, ShareCardFormat.LANDSCAPE.width.toFloat() / ShareCardFormat.LANDSCAPE.height, 0.0001f)
    }

    @Test
    fun exportedFormatsHaveSocialReadyResolution() {
        ShareCardFormat.entries.forEach { format ->
            assertTrue(format.width >= 1080)
            assertTrue(format.height >= 630)
        }
    }
}
