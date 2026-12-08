package com.amir.movieapp.ui.components

import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.LocalTextStyle
import com.amir.movieapp.ui.theme.EstedadMedium

/**
 * Text wrapper that preserves the app's Google Sans typography for Latin text,
 * while applying Estedad only to Arabic/Persian script spans in the same string.
 */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    val richText = remember(text) { text.withPersianFontSpans() }
    MaterialText(
        text = richText,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style
    )
}

private val persianScriptPattern = Regex(
    "[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\u200C\\u200D\\uFB50-\\uFDFF\\uFE70-\\uFEFF]+"
)

private fun String.withPersianFontSpans(): AnnotatedString = buildAnnotatedString {
    append(this@withPersianFontSpans)
    persianScriptPattern.findAll(this@withPersianFontSpans).forEach { match ->
        addStyle(
            style = SpanStyle(fontFamily = EstedadMedium),
            start = match.range.first,
            end = match.range.last + 1
        )
    }
}

/** Keeps the same cursor positions while styling Persian text typed into a text field. */
object PersianScriptVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val transformed = buildAnnotatedString {
            append(text)
            persianScriptPattern.findAll(text.text).forEach { match ->
                addStyle(
                    style = SpanStyle(fontFamily = EstedadMedium),
                    start = match.range.first,
                    end = match.range.last + 1
                )
            }
        }
        return TransformedText(transformed, OffsetMapping.Identity)
    }
}
