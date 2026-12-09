package com.amir.movieapp.utils

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MimeTypes
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.UUID

/** File import helpers for user supplied subtitle and font files. */
object SubtitleFileSupport {
    const val MAX_SUBTITLE_BYTES = 20L * 1024L * 1024L
    const val MAX_FONT_BYTES = 25L * 1024L * 1024L

    data class ImportedSubtitle(
        val file: File,
        val displayName: String,
        val mimeType: String
    )

    data class ImportedFont(
        val file: File,
        val displayName: String
    )

    /** Returns a Media3 MIME type for supported side-loaded subtitle formats. */
    fun mimeTypeForFileName(fileName: String): String? {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "vtt", "webvtt" -> MimeTypes.TEXT_VTT
            "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            else -> null
        }
    }

    fun isSupportedFontFileName(fileName: String): Boolean {
        return fileName.substringAfterLast('.', "").lowercase() in setOf("ttf", "otf")
    }

    @Throws(IOException::class)
    fun importSubtitle(context: Context, sourceUri: Uri): ImportedSubtitle {
        val displayName = queryDisplayName(context, sourceUri)
        val mimeType = mimeTypeForFileName(displayName)
            ?: throw IOException("Unsupported subtitle format. Choose SRT, VTT, TTML, ASS or SSA.")
        val extension = displayName.substringAfterLast('.', "srt").lowercase()
        val directory = File(context.filesDir, SUBTITLE_DIRECTORY)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the subtitle storage directory.")
        }

        // Keep each imported subtitle immutable while ExoPlayer may still be reading it.
        val target = File(directory, "subtitle_${UUID.randomUUID()}.$extension")
        val temp = File(directory, "${target.name}.tmp")
        try {
            copyBounded(context, sourceUri, temp, MAX_SUBTITLE_BYTES)
            normalizeTextFile(temp, extension)
            if (target.exists() && !target.delete()) {
                throw IOException("Could not replace the previous subtitle file.")
            }
            if (!temp.renameTo(target)) {
                throw IOException("Could not save the selected subtitle file.")
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        }
        return ImportedSubtitle(target, displayName, mimeType)
    }

    @Throws(IOException::class)
    fun importFont(context: Context, sourceUri: Uri): ImportedFont {
        val displayName = queryDisplayName(context, sourceUri)
        if (!isSupportedFontFileName(displayName)) {
            throw IOException("Unsupported font format. Choose a .ttf or .otf file.")
        }

        val directory = File(context.filesDir, FONT_DIRECTORY)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the font storage directory.")
        }

        val extension = displayName.substringAfterLast('.', "ttf").lowercase()
        val target = File(directory, "custom_subtitle_font.$extension")
        val temp = File(directory, "custom_subtitle_font.$extension.tmp")
        try {
            copyBounded(context, sourceUri, temp, MAX_FONT_BYTES)
            // Validate before replacing a previously working font.
            android.graphics.Typeface.createFromFile(temp)
            directory.listFiles()?.filter {
                it.name.startsWith("custom_subtitle_font.") && it != temp && it != target
            }?.forEach { it.delete() }
            if (target.exists() && !target.delete()) {
                throw IOException("Could not replace the previous font file.")
            }
            if (!temp.renameTo(target)) {
                throw IOException("Could not save the selected font file.")
            }
        } catch (error: Exception) {
            temp.delete()
            throw if (error is IOException) error else IOException("The selected file is not a valid TrueType/OpenType font.", error)
        }
        return ImportedFont(target, displayName)
    }

    /** Remove old side-loaded files only after the player has been released. */
    fun cleanupStoredSubtitles(context: Context) {
        File(context.filesDir, SUBTITLE_DIRECTORY).listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    fun findStoredFont(context: Context): File? {
        val directory = File(context.filesDir, FONT_DIRECTORY)
        return directory.listFiles()?.firstOrNull {
            it.name.startsWith("custom_subtitle_font.") &&
                (it.name.endsWith(".ttf") || it.name.endsWith(".otf")) && it.isFile && it.length() > 0L
        }
    }

    fun removeStoredFont(context: Context) {
        File(context.filesDir, FONT_DIRECTORY).listFiles()?.forEach { it.delete() }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name: String? = null
        val cursor: Cursor? = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        }.getOrNull()
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = it.getString(index)
            }
        }
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "selected_file"
    }

    @Throws(IOException::class)
    private fun copyBounded(context: Context, uri: Uri, target: File, maxBytes: Long) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("The selected file could not be opened.")
        input.use { source ->
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("The selected file is too large (maximum ${maxBytes / (1024L * 1024L)} MB).")
                    }
                    output.write(buffer, 0, read)
                }
                if (total == 0L) throw IOException("The selected file is empty.")
            }
        }
    }

    /**
     * Media3 text decoders expect UTF-8. Normalize common UTF-16 and legacy Persian/Arabic
     * subtitle encodings to UTF-8 to avoid garbled non-Latin captions.
     */
    @Throws(IOException::class)
    private fun normalizeTextFile(file: File, extension: String) {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) throw IOException("The subtitle file is empty.")

        val decoded = decodeSubtitleBytes(bytes)

        val normalized = when (extension) {
            "ttml", "dfxp" -> normalizeTtmlEncoding(decoded)
            "srt" -> normalizeTimingLines(decoded, ',')
            "vtt", "webvtt" -> normalizeWebVtt(decoded)
            else -> decoded
        }
        file.writeText(normalized, StandardCharsets.UTF_8)
    }

    /**
     * Media3's SubRip/WebVTT parsers expect millisecond precision. Normalize common real-world
     * variants (dot/comma separator and 1/2/4+ fractional digits) to three digits while keeping
     * the whole/seconds portion intact. Non-timing lines are never modified.
     */
    internal fun normalizeWebVtt(text: String): String {
        val normalized = normalizeTimingLines(text, '.')
        val trimmed = normalized.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val firstLine = trimmed.lineSequence().firstOrNull().orEmpty()
        val hasSignature = firstLine.equals("WEBVTT", ignoreCase = true) ||
            firstLine.startsWith("WEBVTT ", ignoreCase = true) ||
            firstLine.startsWith("WEBVTT\t", ignoreCase = true)
        // The WebVTT parser requires the WEBVTT signature. Some subtitle providers omit it.
        return if (hasSignature) {
            trimmed.replaceFirst(Regex("(?i)^WEBVTT"), "WEBVTT")
        } else {
            "WEBVTT\n\n$trimmed"
        }
    }

    internal fun normalizeTtmlEncoding(text: String): String =
        Regex("""(?i)(encoding\s*=\s*[\"'])[^\"']+([\"'])""")
            .replace(text, "\$1UTF-8\$2")

    internal fun normalizeTimingLines(text: String, separator: Char): String {
        val timingLine = Regex(
            """^(\s*)(\d+:)?(\d{1,2}):(\d{1,2})(?:[.,](\d+))?(\s*-->\s*)(\d+:)?(\d{1,2}):(\d{1,2})(?:[.,](\d+))?(.*)$"""
        )
        fun timestamp(hours: String, minutes: String, seconds: String, fraction: String): String {
            return buildString {
                append(hours)
                append(minutes)
                append(':')
                append(seconds)
                append(separator)
                append((fraction.ifEmpty { "000" }).padEnd(3, '0').take(3))
            }
        }
        return text.lineSequence().joinToString("\n") { line ->
            val match = timingLine.matchEntire(line) ?: return@joinToString line
            val groups = match.groupValues
            val leftHours = groups[2]
            val rightHours = groups[7]
            groups[1] +
                timestamp(leftHours, groups[3], groups[4], groups[5]) +
                groups[6] +
                timestamp(rightHours, groups[8], groups[9], groups[10]) +
                groups[11]
        }
    }

    /** Decode common subtitle encodings before handing the text to Media3's UTF-8 parsers. */
    internal fun decodeSubtitleBytes(bytes: ByteArray): String {
        return try {
            when {
                bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                    String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                    String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                    String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
                else -> decodeUtf8Strict(bytes)
            }
        } catch (_: CharacterCodingException) {
            // Windows-1256 is a common source encoding for Persian and Arabic subtitle files.
            String(bytes, CharsetWindows1256)
        }
    }

    @Throws(CharacterCodingException::class)
    private fun decodeUtf8Strict(bytes: ByteArray): String {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return decoder.decode(ByteBuffer.wrap(bytes)).toString()
    }

    private val CharsetWindows1256 = java.nio.charset.Charset.forName("windows-1256")

    private const val SUBTITLE_DIRECTORY = "player_subtitles"
    private const val FONT_DIRECTORY = "player_fonts"
}
