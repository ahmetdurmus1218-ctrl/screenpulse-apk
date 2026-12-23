package com.example.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

/**
 * Text that shrinks its font (down to [minScale] of the given size) until it fits in
 * [maxLines], then ellipsizes. For values and labels whose length depends on the language
 * ("9 godz. 40 min", "Pantalla encendida") in places with a fixed size: ring centres,
 * stat tiles, the phone's screen. Frames are not drawn until the size has settled, so
 * there is no visible flicker. With more lines, a word too long for one ("3D-telefoon")
 * shrinks too instead of breaking.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    minScale: Float = 0.6f
) {
    var scale by remember(text, fontSize, style) { mutableFloatStateOf(1f) }
    var settled by remember(text, fontSize, style) { mutableStateOf(false) }
    val base = if (fontSize != TextUnit.Unspecified) fontSize else style.fontSize
    val lineHeight = style.lineHeight
    Text(
        text = text,
        modifier = modifier.drawWithContent { if (settled) drawContent() },
        color = color,
        fontSize = base * scale,
        lineHeight = if (lineHeight != TextUnit.Unspecified && lineHeight.isSp) lineHeight * scale else lineHeight,
        fontWeight = fontWeight,
        style = style,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout ->
            // didOverflowHeight: more lines than maxLines were needed (a single word wider
            // than the space counts too, since it would have to break).
            if ((layout.hasVisualOverflow || layout.breaksAWord()) && scale > minScale) {
                scale = (scale * 0.92f).coerceAtLeast(minScale)
            } else {
                settled = true
            }
        }
    )
}

/** A line ends in the middle of a word (scripts that may break anywhere don't count). */
internal fun androidx.compose.ui.text.TextLayoutResult.breaksAWord(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && spacedLetter(text[end - 1]) && spacedLetter(text[end])
    }
}

private fun spacedLetter(c: Char): Boolean = c.isLetterOrDigit() && when (Character.UnicodeScript.of(c.code)) {
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> false
    else -> true
}
