package com.amir.movieapp.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.amir.movieapp.R
import com.amir.movieapp.models.Movie
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Export dimensions. PORTRAIT follows the supplied OWLYMOVIE reference card proportions. */
enum class ShareCardFormat(val width: Int, val height: Int, val label: String) {
    PORTRAIT(1080, 1395, "Portrait"),
    STORY(1080, 1920, "Story 9:16"),
    SQUARE(1080, 1080, "Square"),
    LANDSCAPE(1200, 630, "Landscape")
}

/**
 * Creates share artwork in the visual structure of the supplied reference:
 * a full-bleed, softly blurred movie cover; a centered rounded poster; title and synopsis;
 * real catalogue facts; and an OWLYMOVIE signature at the bottom.
 *
 * `Movie.cover` is always the background artwork and `Movie.image` is always the foreground
 * poster (with a safe fallback when one of the images is unavailable).
 */
object ShareCardRenderer {
    private val CARD_OUTSIDE_COLOR = 0xFFF7F7F7.toInt()
    private val FALLBACK_BACKGROUND = 0xFF555B66.toInt()
    private val WHITE = Color.WHITE
    private val MUTED_WHITE = 0xFFD9DCE2.toInt()
    private const val POSTER_ASPECT_HEIGHT_OVER_WIDTH = 1.52f

    suspend fun render(
        context: Context,
        movie: Movie,
        format: ShareCardFormat
    ): Bitmap = withContext(Dispatchers.IO) {
        val posterUrl = movie.image.ifBlank { movie.cover }
        val backdropUrl = movie.cover.ifBlank { movie.image }

        val poster = loadImage(context, posterUrl)
        val backdrop = if (backdropUrl == posterUrl) poster else loadImage(context, backdropUrl)
        val backgroundSource = backdrop ?: poster
        val blurredBackground = createBlurredBackdrop(backgroundSource)
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.owly_logo)
        val output = Bitmap.createBitmap(format.width, format.height, Bitmap.Config.ARGB_8888)

        try {
            val canvas = Canvas(output)
            canvas.drawColor(CARD_OUTSIDE_COLOR)

            val cardBounds = createCardBounds(format, output.width.toFloat(), output.height.toFloat())
            drawCardShadow(canvas, cardBounds)

            val cardPath = Path().apply {
                addRoundRect(cardBounds, cardCornerRadius(cardBounds), cardCornerRadius(cardBounds), Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(cardPath)
            drawCoverBackground(canvas, cardBounds, blurredBackground)

            when (format) {
                ShareCardFormat.PORTRAIT,
                ShareCardFormat.STORY,
                ShareCardFormat.SQUARE -> drawPortraitComposition(
                    canvas = canvas,
                    bounds = cardBounds,
                    poster = poster,
                    movie = movie,
                    logo = logo,
                    format = format,
                    typeface = loadTypeface(context)
                )

                ShareCardFormat.LANDSCAPE -> drawLandscapeComposition(
                    canvas = canvas,
                    bounds = cardBounds,
                    poster = poster,
                    movie = movie,
                    logo = logo,
                    typeface = loadTypeface(context)
                )
            }
            canvas.restore()
            output
        } catch (error: Throwable) {
            if (!output.isRecycled) output.recycle()
            throw error
        } finally {
            blurredBackground?.takeIf { !it.isRecycled }?.recycle()
            logo?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    private fun loadTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.google) ?: Typeface.create("sans-serif", Typeface.NORMAL)

    private suspend fun loadImage(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return try {
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
            context.imageLoader.execute(request).drawable?.toBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    // MARK: Reference-card frame and cover background

    private fun createCardBounds(format: ShareCardFormat, width: Float, height: Float): RectF {
        val horizontalInset = when (format) {
            ShareCardFormat.LANDSCAPE -> width * 0.032f
            else -> width * 0.05f
        }
        val verticalInset = when (format) {
            ShareCardFormat.STORY -> height * 0.014f
            ShareCardFormat.LANDSCAPE -> height * 0.035f
            else -> height * 0.019f
        }
        return RectF(
            horizontalInset,
            verticalInset,
            width - horizontalInset,
            height - verticalInset
        )
    }

    private fun cardCornerRadius(bounds: RectF): Float = min(bounds.width(), bounds.height()) * 0.044f

    private fun drawCardShadow(canvas: Canvas, bounds: RectF) {
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(min(bounds.width(), bounds.height()) * 0.018f, 0f, 7f, 0x35000000)
        }
        val radius = cardCornerRadius(bounds)
        canvas.drawRoundRect(bounds, radius, radius, shadowPaint)
    }

    private fun drawCoverBackground(canvas: Canvas, bounds: RectF, blurredCover: Bitmap?) {
        if (blurredCover != null && !blurredCover.isRecycled && blurredCover.width > 0 && blurredCover.height > 0) {
            val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 255
                isDither = true
            }
            drawBitmapCrop(canvas, blurredCover, bounds, coverPaint)
        } else {
            canvas.drawColor(FALLBACK_BACKGROUND)
        }

        // The cover remains visible through a neutral haze, just like the supplied reference.
        val softWash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x42F3F4F6.toInt() }
        canvas.drawRect(bounds, softWash)

        // A vertical tonal fade keeps the lower information area legible without replacing
        // the movie cover with an unrelated solid or sampled-colour background.
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.centerX(),
                bounds.top,
                bounds.centerX(),
                bounds.bottom,
                intArrayOf(
                    0x24F3F4F6,
                    0x558F98A6,
                    0xA64A505B.toInt(),
                    0xF20A0C11.toInt()
                ),
                floatArrayOf(0f, 0.44f, 0.73f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(bounds, fadePaint)
    }

    /**
     * Downsamples the cover and applies two lightweight box-blur passes. This avoids relying
     * on RenderEffect (API 31+) and keeps the renderer compatible with the app's min SDK.
     */
    private fun createBlurredBackdrop(source: Bitmap?): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) return null

        val longestSide = 180f
        val scale = min(1f, longestSide / max(source.width, source.height).toFloat())
        val sampleWidth = max(1, (source.width * scale).roundToInt())
        val sampleHeight = max(1, (source.height * scale).roundToInt())
        val sample = try {
            Bitmap.createScaledBitmap(source, sampleWidth, sampleHeight, true)
        } catch (_: Exception) {
            return null
        }

        return try {
            val pixels = IntArray(sampleWidth * sampleHeight)
            sample.getPixels(pixels, 0, sampleWidth, 0, 0, sampleWidth, sampleHeight)
            val horizontal = boxBlur(pixels, sampleWidth, sampleHeight, radius = 7, horizontal = true)
            val blurred = boxBlur(horizontal, sampleWidth, sampleHeight, radius = 7, horizontal = false)
            Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888).apply {
                setPixels(blurred, 0, sampleWidth, 0, 0, sampleWidth, sampleHeight)
            }
        } catch (_: Exception) {
            null
        } finally {
            if (sample !== source && !sample.isRecycled) sample.recycle()
        }
    }

    private fun boxBlur(
        source: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean
    ): IntArray {
        val result = IntArray(source.size)
        val windowSize = radius * 2 + 1

        if (horizontal) {
            for (y in 0 until height) {
                var alpha = 0
                var red = 0
                var green = 0
                var blue = 0
                for (offset in -radius..radius) {
                    val x = offset.coerceIn(0, width - 1)
                    val color = source[y * width + x]
                    alpha += Color.alpha(color)
                    red += Color.red(color)
                    green += Color.green(color)
                    blue += Color.blue(color)
                }
                for (x in 0 until width) {
                    result[y * width + x] = Color.argb(
                        alpha / windowSize,
                        red / windowSize,
                        green / windowSize,
                        blue / windowSize
                    )
                    val removeColor = source[y * width + (x - radius).coerceIn(0, width - 1)]
                    val addColor = source[y * width + (x + radius + 1).coerceIn(0, width - 1)]
                    alpha += Color.alpha(addColor) - Color.alpha(removeColor)
                    red += Color.red(addColor) - Color.red(removeColor)
                    green += Color.green(addColor) - Color.green(removeColor)
                    blue += Color.blue(addColor) - Color.blue(removeColor)
                }
            }
        } else {
            for (x in 0 until width) {
                var alpha = 0
                var red = 0
                var green = 0
                var blue = 0
                for (offset in -radius..radius) {
                    val y = offset.coerceIn(0, height - 1)
                    val color = source[y * width + x]
                    alpha += Color.alpha(color)
                    red += Color.red(color)
                    green += Color.green(color)
                    blue += Color.blue(color)
                }
                for (y in 0 until height) {
                    result[y * width + x] = Color.argb(
                        alpha / windowSize,
                        red / windowSize,
                        green / windowSize,
                        blue / windowSize
                    )
                    val removeColor = source[(y - radius).coerceIn(0, height - 1) * width + x]
                    val addColor = source[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                    alpha += Color.alpha(addColor) - Color.alpha(removeColor)
                    red += Color.red(addColor) - Color.red(removeColor)
                    green += Color.green(addColor) - Color.green(removeColor)
                    blue += Color.blue(addColor) - Color.blue(removeColor)
                }
            }
        }
        return result
    }

    // MARK: Portrait compositions (reference layout)

    private fun drawPortraitComposition(
        canvas: Canvas,
        bounds: RectF,
        poster: Bitmap?,
        movie: Movie,
        logo: Bitmap?,
        format: ShareCardFormat,
        typeface: Typeface
    ) {
        val width = bounds.width()
        val height = bounds.height()
        val centerX = bounds.centerX()

        // The footer is a dedicated, reserved lane. Content above it is laid out against
        // fixed row anchors, so a long title or synopsis can never push facts underneath it.
        val footerIconSize = min(width * 0.045f, height * 0.065f)
        val footerTop = bounds.bottom - footerIconSize - height * 0.035f

        val posterHeightFraction = when (format) {
            ShareCardFormat.SQUARE -> 0.34f
            ShareCardFormat.STORY -> 0.38f
            ShareCardFormat.PORTRAIT -> 0.45f
            ShareCardFormat.LANDSCAPE -> 0.34f
        }
        val posterWidthFraction = when (format) {
            ShareCardFormat.SQUARE -> 0.37f
            else -> 0.415f
        }
        val posterHeight = min(
            width * posterWidthFraction * POSTER_ASPECT_HEIGHT_OVER_WIDTH,
            height * posterHeightFraction
        )
        val posterWidth = posterHeight / POSTER_ASPECT_HEIGHT_OVER_WIDTH
        val posterTopFraction = when (format) {
            ShareCardFormat.SQUARE -> 0.045f
            ShareCardFormat.STORY -> 0.045f
            ShareCardFormat.PORTRAIT -> 0.052f
            ShareCardFormat.LANDSCAPE -> 0.045f
        }
        val posterTop = bounds.top + height * posterTopFraction
        val posterBounds = RectF(
            centerX - posterWidth / 2f,
            posterTop,
            centerX + posterWidth / 2f,
            posterTop + posterHeight
        )
        drawPoster(canvas, poster, posterBounds)

        val isSquare = format == ShareCardFormat.SQUARE
        val titleTop = posterBounds.bottom + height * if (isSquare) 0.035f else 0.04f
        val titleBottom = drawTitle(
            canvas = canvas,
            text = movie.title,
            centerX = centerX,
            top = titleTop,
            maxWidth = width * 0.86f,
            baseSize = width * if (isSquare) 0.050f else 0.055f,
            minSize = width * 0.037f,
            maxLines = 2,
            typeface = typeface
        )

        val synopsisTop = titleBottom + height * 0.018f
        val synopsisBottom = drawSynopsis(
            canvas = canvas,
            text = cleanSynopsis(movie.description, movie.title),
            centerX = centerX,
            top = synopsisTop,
            maxWidth = width * 0.84f,
            textSize = width * if (isSquare) 0.024f else 0.028f,
            maxLines = 2,
            typeface = typeface
        )

        // Two distinct metadata rows. The second row is anchored above the footer; the
        // first row moves only within the reserved information zone beneath the synopsis.
        val secondRowCenter = footerTop - height * 0.105f
        val preferredRowGap = height * 0.12f
        val minimumRowGap = height * 0.095f
        val firstRowAfterSynopsis = synopsisBottom + height * 0.065f
        val firstRowPreferred = max(firstRowAfterSynopsis, secondRowCenter - preferredRowGap)
        val firstRowCenter = min(firstRowPreferred, secondRowCenter - minimumRowGap)

        val factsWidth = width * 0.88f
        drawFactRow(
            canvas,
            buildPrimaryFacts(movie),
            centerX,
            firstRowCenter,
            factsWidth,
            typeface,
            maxItems = 2
        )
        drawFactRow(
            canvas,
            buildSecondaryFacts(movie),
            centerX,
            secondRowCenter,
            factsWidth,
            typeface,
            maxItems = 3
        )

        // Draw last so the brand signature stays crisp and visually independent.
        drawFooter(canvas, bounds, logo, typeface, top = footerTop)
    }

    // MARK: Landscape composition

    private fun drawLandscapeComposition(
        canvas: Canvas,
        bounds: RectF,
        poster: Bitmap?,
        movie: Movie,
        logo: Bitmap?,
        typeface: Typeface
    ) {
        val width = bounds.width()
        val height = bounds.height()
        val posterHeight = min(width * 0.255f * POSTER_ASPECT_HEIGHT_OVER_WIDTH, height * 0.69f)
        val posterWidth = posterHeight / POSTER_ASPECT_HEIGHT_OVER_WIDTH
        val posterLeft = bounds.left + width * 0.075f
        val posterTop = bounds.centerY() - posterHeight / 2f
        val posterBounds = RectF(posterLeft, posterTop, posterLeft + posterWidth, posterTop + posterHeight)
        drawPoster(canvas, poster, posterBounds)

        val textLeft = posterBounds.right + width * 0.065f
        val textWidth = bounds.right - width * 0.075f - textLeft
        val centerX = textLeft + textWidth / 2f
        val titleBottom = drawTitle(
            canvas = canvas,
            text = movie.title,
            centerX = centerX,
            top = bounds.top + height * 0.12f,
            maxWidth = textWidth,
            baseSize = width * 0.044f,
            minSize = width * 0.034f,
            maxLines = 2,
            typeface = typeface
        )
        val synopsisBottom = drawSynopsis(
            canvas = canvas,
            text = cleanSynopsis(movie.description, movie.title),
            centerX = centerX,
            top = titleBottom + height * 0.035f,
            maxWidth = textWidth,
            textSize = width * 0.019f,
            maxLines = 2,
            typeface = typeface
        )

        val footerIconSize = min(width * 0.045f, height * 0.065f)
        val footerTop = bounds.bottom - footerIconSize - height * 0.035f
        val secondFactsCenter = footerTop - height * 0.135f
        val firstFactsCenter = max(
            synopsisBottom + height * 0.055f,
            secondFactsCenter - height * 0.16f
        ).coerceAtMost(secondFactsCenter - height * 0.095f)

        drawFactRow(canvas, buildPrimaryFacts(movie), centerX, firstFactsCenter, textWidth, typeface, maxItems = 2)
        drawFactRow(canvas, buildSecondaryFacts(movie), centerX, secondFactsCenter, textWidth, typeface, maxItems = 3)
        drawFooter(canvas, bounds, logo, typeface, top = footerTop)
    }

    // MARK: Poster and type

    private fun drawPoster(canvas: Canvas, poster: Bitmap?, bounds: RectF) {
        val radius = min(bounds.width(), bounds.height()) * 0.065f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            setShadowLayer(bounds.width() * 0.075f, 0f, bounds.width() * 0.024f, 0x88000000.toInt())
        }
        canvas.drawRoundRect(bounds, radius, radius, shadow)

        val clipPath = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        if (poster != null && !poster.isRecycled && poster.width > 0 && poster.height > 0) {
            drawBitmapCrop(
                canvas,
                poster,
                bounds,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { isDither = true }
            )
        } else {
            canvas.drawRect(bounds, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4C5360.toInt() })
            val placeholder = textPaint(0xFFE7E9ED.toInt(), bounds.width() * 0.052f, Typeface.BOLD, Typeface.DEFAULT).apply {
                textAlign = Paint.Align.CENTER
            }
            val baseline = bounds.centerY() - (placeholder.fontMetrics.ascent + placeholder.fontMetrics.descent) / 2f
            canvas.drawText("POSTER UNAVAILABLE", bounds.centerX(), baseline, placeholder)
        }
        canvas.restore()
    }

    private fun drawTitle(
        canvas: Canvas,
        text: String,
        centerX: Float,
        top: Float,
        maxWidth: Float,
        baseSize: Float,
        minSize: Float,
        maxLines: Int,
        typeface: Typeface
    ): Float {
        var size = baseSize
        var paint = textPaint(WHITE, size, Typeface.BOLD, typeface).apply { textAlign = Paint.Align.CENTER }
        var lines = wrapLines(text.trim().ifBlank { "Untitled" }, paint, maxWidth)

        while (lines.size > maxLines && size > minSize) {
            size = max(minSize, size * 0.93f)
            paint = textPaint(WHITE, size, Typeface.BOLD, typeface).apply { textAlign = Paint.Align.CENTER }
            lines = wrapLines(text.trim().ifBlank { "Untitled" }, paint, maxWidth)
        }
        return drawLines(canvas, lines, centerX, top, maxWidth, paint, maxLines, 1.08f)
    }

    private fun drawSynopsis(
        canvas: Canvas,
        text: String,
        centerX: Float,
        top: Float,
        maxWidth: Float,
        textSize: Float,
        maxLines: Int,
        typeface: Typeface
    ): Float {
        if (text.isBlank()) return top
        val paint = textPaint(MUTED_WHITE, textSize, Typeface.NORMAL, typeface).apply {
            textAlign = Paint.Align.CENTER
        }
        return drawLines(canvas, wrapLines(text.trim(), paint, maxWidth), centerX, top, maxWidth, paint, maxLines, 1.22f)
    }

    private fun drawLines(
        canvas: Canvas,
        lines: List<String>,
        centerX: Float,
        top: Float,
        maxWidth: Float,
        paint: Paint,
        maxLines: Int,
        lineSpacing: Float
    ): Float {
        val visible = lines.take(maxLines).toMutableList()
        if (visible.isEmpty()) return top
        if (lines.size > maxLines) {
            visible[visible.lastIndex] = ellipsize(visible.last() + "…", paint, maxWidth)
        }

        val metrics = paint.fontMetrics
        val lineHeight = textLineHeight(paint) * lineSpacing
        var baseline = top - metrics.ascent
        visible.forEach { line ->
            canvas.drawText(ellipsize(line, paint, maxWidth), centerX, baseline, paint)
            baseline += lineHeight
        }
        return top + lineHeight * visible.size
    }

    /**
     * Some catalogue descriptions contain a scraped metadata dump rather than a synopsis
     * (for example: "Original title: ... · Rating: ... · Genre: ..."). Keep only the
     * genuine lead-in before those labels, and omit it when that lead-in is just the title.
     */
    private fun cleanSynopsis(description: String, title: String): String {
        val normalized = description.replace(Regex("\\s+"), " ").trim()
        if (normalized.isBlank()) return ""

        val metadataMarker = Regex(
            "(?:نام\\s*اصلی|نام\\s*پارسی|امتیاز\\s*فیلم|ژانر|مدت(?:‌|\\s)?زمان|کشور|سال\\s*انتشار|IMDb)\\s*[:：]",
            RegexOption.IGNORE_CASE
        )
        val markerStart = metadataMarker.find(normalized)?.range?.first
        val candidate = if (markerStart != null) normalized.substring(0, markerStart) else normalized
        val cleaned = candidate.trim().trim(':', '：', '-', '–', '|', '·', '،', '.', ' ')
        if (cleaned.isBlank() || cleaned.equals(title.trim(), ignoreCase = true)) return ""
        return cleaned
    }

    // MARK: Real movie facts

    private fun buildPrimaryFacts(movie: Movie): List<Pair<String, String>> = buildList {
        if (movie.year > 0) add("RELEASE YEAR" to movie.year.toString())
        add("CONTENT TYPE" to if (isSeries(movie)) "TV SERIES" else "FEATURE FILM")
    }

    private fun buildSecondaryFacts(movie: Movie): List<Pair<String, String>> = buildList {
        if (movie.imdb.isFinite() && movie.imdb in 0.1..10.0) {
            add("IMDb" to "${String.format(Locale.US, "%.1f", movie.imdb)} / 10")
        }
        val genres = movie.genres.asSequence()
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(2)
            .joinToString(" · ")
        if (genres.isNotBlank()) add("GENRES" to genres)
        val duration = movie.duration?.trim().orEmpty()
        if (duration.isNotBlank()) add("RUNTIME" to duration)
        if (duration.isBlank() && movie.country.isNotEmpty()) {
            val countries = movie.country.take(2).map { it.title.trim() }.filter { it.isNotEmpty() }.joinToString(" · ")
            if (countries.isNotBlank()) add("COUNTRY" to countries)
        }
    }

    private fun isSeries(movie: Movie): Boolean =
        movie.type.equals("serie", ignoreCase = true) || movie.type.equals("series", ignoreCase = true)

    private fun drawFactRow(
        canvas: Canvas,
        facts: List<Pair<String, String>>,
        centerX: Float,
        centerY: Float,
        rowWidth: Float,
        typeface: Typeface,
        maxItems: Int
    ) {
        val visibleFacts = facts.take(maxItems)
        if (visibleFacts.isEmpty()) return

        val fractions = when (visibleFacts.size) {
            1 -> listOf(0.5f)
            2 -> listOf(0.27f, 0.73f)
            else -> listOf(0.17f, 0.5f, 0.83f)
        }
        val maxTextWidth = when (visibleFacts.size) {
            1 -> rowWidth * 0.82f
            2 -> rowWidth * 0.42f
            else -> rowWidth * 0.30f
        }

        visibleFacts.forEachIndexed { index, (label, value) ->
            val x = centerX - rowWidth / 2f + rowWidth * fractions[index]
            drawFact(canvas, x, centerY, maxTextWidth, label, value, rowWidth, typeface)
        }
    }

    private fun drawFact(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        maxWidth: Float,
        label: String,
        value: String,
        rowWidth: Float,
        typeface: Typeface
    ) {
        // Fact typography scales with each cell rather than the full canvas width.
        // This keeps labels compact in Square cards and readable in Landscape cards.
        val labelSize = (maxWidth * 0.075f).coerceIn(12f, 21f)
        val valueSize = (maxWidth * 0.086f).coerceIn(14f, 23f)
        val labelPaint = textPaint(0xFFD0D3D9.toInt(), labelSize, Typeface.NORMAL, typeface).apply {
            textAlign = Paint.Align.CENTER
        }
        val valuePaint = textPaint(WHITE, valueSize, Typeface.BOLD, typeface).apply {
            textAlign = Paint.Align.CENTER
        }
        val labelBaseline = centerY - rowWidth * 0.006f
        val valueBaseline = centerY + rowWidth * 0.037f
        drawCenteredText(canvas, label, centerX, labelBaseline, maxWidth, labelPaint)
        drawCenteredText(canvas, value, centerX, valueBaseline, maxWidth, valuePaint)
    }

    private fun drawCenteredText(canvas: Canvas, text: String, centerX: Float, baseline: Float, maxWidth: Float, paint: Paint) {
        canvas.drawText(ellipsize(text, paint, maxWidth), centerX, baseline, paint)
    }

    // MARK: OWLYMOVIE footer signature

    private fun drawFooter(
        canvas: Canvas,
        bounds: RectF,
        logo: Bitmap?,
        typeface: Typeface,
        top: Float
    ) {
        val width = bounds.width()
        val height = bounds.height()
        val iconSize = min(width * 0.045f, height * 0.065f)
        val left = bounds.left + width * 0.065f
        val iconBounds = RectF(left, top, left + iconSize, top + iconSize)

        if (logo != null && !logo.isRecycled && logo.width > 0 && logo.height > 0) {
            drawBitmapFit(canvas, logo, iconBounds)
        }

        val footerTextSize = min(width * 0.026f, height * 0.055f).coerceIn(19f, 28f)
        val footerPaint = textPaint(WHITE, footerTextSize, Typeface.NORMAL, typeface)
        val baseline = iconBounds.centerY() - (footerPaint.fontMetrics.ascent + footerPaint.fontMetrics.descent) / 2f
        val footerText = "Shared via OWLYMOVIE"
        val textLeft = iconBounds.right + width * 0.018f
        val rightPadding = width * 0.065f
        val availableWidth = (bounds.right - rightPadding - textLeft).coerceAtLeast(1f)
        canvas.drawText(ellipsize(footerText, footerPaint, availableWidth), textLeft, baseline, footerPaint)
    }

    // MARK: Bitmap and text helpers

    private fun drawBitmapCrop(canvas: Canvas, bitmap: Bitmap, destination: RectF, paint: Paint) {
        if (bitmap.width <= 0 || bitmap.height <= 0 || destination.width() <= 0f || destination.height() <= 0f) return
        val targetRatio = destination.width() / destination.height()
        val sourceRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val source = if (sourceRatio > targetRatio) {
            val cropWidth = (bitmap.height * targetRatio).roundToInt().coerceIn(1, bitmap.width)
            val left = (bitmap.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, bitmap.height)
        } else {
            val cropHeight = (bitmap.width / targetRatio).roundToInt().coerceIn(1, bitmap.height)
            val top = (bitmap.height - cropHeight) / 2
            Rect(0, top, bitmap.width, top + cropHeight)
        }
        canvas.drawBitmap(bitmap, source, destination, paint)
    }

    private fun drawBitmapFit(canvas: Canvas, bitmap: Bitmap, destination: RectF) {
        if (bitmap.width <= 0 || bitmap.height <= 0 || destination.width() <= 0f || destination.height() <= 0f) return
        val scale = min(destination.width() / bitmap.width, destination.height() / bitmap.height)
        val fittedWidth = bitmap.width * scale
        val fittedHeight = bitmap.height * scale
        val fitted = RectF(
            destination.centerX() - fittedWidth / 2f,
            destination.centerY() - fittedHeight / 2f,
            destination.centerX() + fittedWidth / 2f,
            destination.centerY() + fittedHeight / 2f
        )
        canvas.drawBitmap(bitmap, null, fitted, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun wrapLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank() || maxWidth <= 0f) return emptyList()
        val result = mutableListOf<String>()
        var current = ""

        text.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) result += current
                if (paint.measureText(word) <= maxWidth) {
                    current = word
                } else {
                    val chunks = splitLongWord(word, paint, maxWidth)
                    if (chunks.size > 1) result.addAll(chunks.dropLast(1))
                    current = chunks.lastOrNull().orEmpty()
                }
            }
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun splitLongWord(word: String, paint: Paint, maxWidth: Float): List<String> {
        val chunks = mutableListOf<String>()
        var current = ""
        word.forEach { character ->
            val candidate = current + character
            if (current.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                chunks += current
                current = character.toString()
            } else {
                current = candidate
            }
        }
        if (current.isNotEmpty()) chunks += current
        return chunks.ifEmpty { listOf(ellipsize(word, paint, maxWidth)) }
    }

    private fun textPaint(color: Int, size: Float, style: Int, typeface: Typeface): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        this.typeface = Typeface.create(typeface, style)
        isSubpixelText = true
        isFilterBitmap = true
    }

    private fun textLineHeight(paint: Paint): Float = paint.fontMetrics.run { descent - ascent }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val suffix = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + suffix) > maxWidth) end--
        return if (end <= 0) suffix else text.substring(0, end).trimEnd() + suffix
    }
}
