package com.amir.movieapp

import com.amir.movieapp.utils.SubtitleFileSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFileSupportTest {
    @Test
    fun recognizesSupportedSubtitleFormatsCaseInsensitively() {
        listOf("movie.srt", "captions.VTT", "show.webvtt", "track.ttml", "track.dfxp", "styled.ass", "styled.SSA")
            .forEach { fileName -> assertNotNull("Expected support for $fileName", SubtitleFileSupport.mimeTypeForFileName(fileName)) }
    }

    @Test
    fun rejectsUnknownSubtitleFormats() {
        listOf("captions.txt", "movie.mp4", "subtitle", "font.ttf", "track.xml")
            .forEach { fileName -> assertNull("Unexpected format support for $fileName", SubtitleFileSupport.mimeTypeForFileName(fileName)) }
    }

    @Test
    fun normalizesNonStandardSubRipTimestampsWithoutChangingCueText() {
        val input = """1
0:00:01.2 --> 0:00:04.25
Persian subtitle

2
00:00:05,123456 --> 00:00:08,1
Second cue

3
00:00:09 --> 00:00:10
Third cue
"""
        val output = SubtitleFileSupport.normalizeTimingLines(input, ',')
        assertTrue(output.contains("0:00:01,200 --> 0:00:04,250"))
        assertTrue(output.contains("00:00:05,123 --> 00:00:08,100"))
        assertTrue(output.contains("00:00:09,000 --> 00:00:10,000"))
        assertTrue(output.contains("Persian subtitle"))
        assertTrue(output.contains("Second cue"))
        assertTrue(output.contains("Third cue"))
    }

    @Test
    fun normalizesWebVttFractionsToThreeDigits() {
        val input = """WEBVTT

00:00.2 --> 00:02.123456 align:start
Hello
"""
        val output = SubtitleFileSupport.normalizeTimingLines(input, '.')
        assertTrue(output.contains("00:00.200 --> 00:02.123 align:start"))
        assertTrue(output.contains("WEBVTT"))
    }


    @Test
    fun addsMissingWebVttHeaderAndNormalizesTimestamps() {
        val normalized = SubtitleFileSupport.normalizeWebVtt("""
00:00.4 --> 00:02.8
سلام
""")
        assertTrue(normalized.startsWith("WEBVTT\n\n"))
        assertTrue(normalized.contains("00:00.400 --> 00:02.800"))
        assertTrue(normalized.contains("سلام"))
    }

    @Test
    fun decodesUtf16AndLegacyPersianSubtitleEncodings() {
        val persian = "سلام"
        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + persian.toByteArray(Charsets.UTF_16LE)
        val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + persian.toByteArray(Charsets.UTF_16BE)
        val legacyBuffer = java.nio.charset.Charset.forName("windows-1256").encode(persian)
        val legacyBytes = ByteArray(legacyBuffer.remaining()).also { legacyBuffer.get(it) }

        assertEquals(persian, SubtitleFileSupport.decodeSubtitleBytes(utf16Le))
        assertEquals(persian, SubtitleFileSupport.decodeSubtitleBytes(utf16Be))
        assertEquals(persian, SubtitleFileSupport.decodeSubtitleBytes(legacyBytes))
    }

    @Test
    fun normalizesTtmlEncodingDeclarationAfterUtf16Conversion() {
        val normalized = SubtitleFileSupport.normalizeTtmlEncoding("<?xml version=\"1.0\" encoding=\"UTF-16\"?><tt/>")
        assertTrue(normalized.contains("encoding=\"UTF-8\""))
    }

    @Test
    fun acceptsOnlyTrueTypeAndOpenTypeFonts() {
        assertTrue(SubtitleFileSupport.isSupportedFontFileName("Roboto.ttf"))
        assertTrue(SubtitleFileSupport.isSupportedFontFileName("PersianFont.OTF"))
        assertFalse(SubtitleFileSupport.isSupportedFontFileName("font.woff"))
        assertFalse(SubtitleFileSupport.isSupportedFontFileName("subtitle.srt"))
    }
}
