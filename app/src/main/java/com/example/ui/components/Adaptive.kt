package com.example.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Page layout for every screen size. Phones (and anything narrower than [TWO_COLUMNS]) keep
 * the single column with 16dp sides; tablets, foldables and landscape get two columns and
 * a capped content width, centred, so cards don't stretch across a wide screen.
 *
 * The decisions use the width the page actually has (BoxWithConstraints), not the device:
 * split screen and pop-up windows on a tablet get the phone layout when they're narrow.
 */
object Adaptive {
    /** From this page width the content is laid out in two columns. */
    val TWO_COLUMNS = 700.dp
    /** From this page width the home screen puts the 3D phone next to the stats. */
    val SIDE_BY_SIDE = 1000.dp
    /** Widest a two-column page gets; wider screens get margins. */
    val MAX_WIDE = 1200.dp
    /** Widest a single-column page (lists, settings) gets. */
    val MAX_SINGLE = 720.dp
    /** Gap between two columns. */
    val GAP = 14.dp

    fun twoColumns(width: Dp) = width >= TWO_COLUMNS
    fun sideBySide(width: Dp) = width >= SIDE_BY_SIDE

    /**
     * Side margin that centres content of at most [max] in [width] (never under 16dp).
     * Used as the list's content padding so the margins still scroll the page.
     */
    fun side(width: Dp, max: Dp): Dp = maxOf(16.dp, (width - max) / 2)

    /**
     * A list's sides at [width]: (padding around the list, content padding inside it).
     * Narrow: 16dp around the list, as phones always had it. Wide: the margin goes inside
     * the list instead, so a swipe on the empty sides still scrolls it.
     */
    fun listSides(width: Dp, max: Dp): Pair<Dp, Dp> {
        val s = side(width, max)
        return if (s <= 16.dp) 16.dp to 0.dp else 0.dp to s
    }

    fun contentPadding(width: Dp, max: Dp, top: Dp, bottom: Dp): PaddingValues {
        val s = listSides(width, max).second
        return PaddingValues(start = s, end = s, top = top, bottom = bottom)
    }
}
