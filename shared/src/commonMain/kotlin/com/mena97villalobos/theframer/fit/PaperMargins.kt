package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.max
import kotlin.math.min

/** How far in from a side a margin may reach, as a share of the picture. */
private const val SEARCH_DEPTH = 0.14

/** The ends of a side that are left out, as a share of it. */
private const val ENDS = 0.12

/** Enough lines to know an edge by; a larger picture is looked at every few lines. */
private const val MAX_LINES = 800
private const val MIN_LINES = 20
private const val MIN_DEPTH = 4

/** Paper is this bright (of 255) at least, this far from grey at most, and this even along a side at most. */
private const val LIGHT = 125
private const val COLOURFUL = 110
private const val UNEVEN = 40

/** How far from its tone this share of its pixels is at most: rougher than that it is paint, sand or leaves. */
private const val ROUGH = 18
private const val SMOOTH_SHARE = 0.75

/** How far a pixel may be from the paper's tone: a clear edge stands out from all of [COARSE], a pale one from less. */
private const val COARSE = 26
private const val FINE = 12

/** The paper's own tone is read from this share of the picture at its very edge, and smoothed over these lines. */
private const val OUTER = 0.004
private const val SMOOTHING = 0.02

/** What the paper itself varies by, and what this makes a different tone. */
private const val USUAL_NOISE = 0.90
private const val NOISE_FACTOR = 1.5
private const val ABOVE_NOISE = 8

/** So many different pixels in a row are the picture; fewer are a speck. */
private const val NOT_A_SPECK = 3

/** Of the lines that cross an edge, sorted by where they do: from the first of these to the last must be straight. */
private const val FIRST_CROSSING = 0.04
private const val LAST_CROSSING = 0.92

/** The same for the fourth side of a sheet, where a pale part of the picture may hide more of the edge. */
private const val LAST_CLEAR_CROSSING = 0.60

/** How far an edge may lean or waver, as a share of its length and of how deep the search goes. */
private const val LEAN = 0.018
private const val LEAN_IN_DEPTH = 0.30
private const val JITTER = 3

/** Sides of one sheet are this alike at least. */
private const val SAME_SHEET = 36
private const val SIDES_OF_A_SHEET = 3

/** What is cut past the paper, as a share of the picture: the edge of a print is never quite straight. */
private const val REBATE = 0.01
private const val MIN_REBATE = 2

private const val SPREAD_FROM = 0.05
private const val SPREAD_TO = 0.95

/**
 * The part of [area] inside the blank paper around it. Prints, drawings, maps and old photographs are often shown with
 * their margins or on their mount, which would light up as strips at the sides of the TV.
 *
 * Only blank paper goes: one light, even tone along at least three sides that ends in a straight line on each. A field
 * of snow, a pale sky or a plant drawn on its page has no such lines. The two sides that show on the TV go together or
 * not at all, because one strip looks like a mistake where two look like a mount.
 */
internal fun PixelGrid.insidePaper(area: PixelRect): PixelRect {
    val margins = sheetMargins(area)
    return area.without { side ->
        margins[side]?.let { it.depth + max(MIN_REBATE, (area.across(side) * REBATE).toInt()) } ?: 0
    }
}

/** Blank paper of [tone] along one side, [depth] pixels deep. */
private class Margin(val depth: Int, val tone: Int)

/** The margins of the sheet that [area] lies on; none when it is not certain that it lies on one. */
private fun PixelGrid.sheetMargins(area: PixelRect): Map<Side, Margin> {
    val clear = marginsOf { margin(it, area, LAST_CROSSING) }
    if (clear.size < SIDES_OF_A_SHEET) return emptyMap()
    val margins = marginsOf { clear[it] ?: margin(it, area, LAST_CLEAR_CROSSING) }
    val tones = margins.values.map { it.tone }
    val isOneSheet = tones.all { tone -> tones.all { it.distanceTo(tone) <= SAME_SHEET } }
    val isWide = area.width * FramePanel.HEIGHT > area.height * FramePanel.WIDTH
    val shown = if (isWide) listOf(Side.Top, Side.Bottom) else listOf(Side.Left, Side.Right)
    return if (isOneSheet && margins.keys.containsAll(shown)) margins else emptyMap()
}

private fun marginsOf(find: (Side) -> Margin?): Map<Side, Margin> =
    Side.entries.mapNotNull { side -> find(side)?.let { side to it } }.toMap()

/** The blank paper along [side] of [area], when it ends in a straight line for the lines up to [lastCrossing]. */
private fun PixelGrid.margin(side: Side, area: PixelRect, lastCrossing: Double): Margin? {
    val strip = strip(side, area, SEARCH_DEPTH)
    val middle = strip.middleLines(ENDS)
    val lines = middle.step(max(1, middle.count() / MAX_LINES)).toList()
    if (strip.depth < MIN_DEPTH || lines.size < MIN_LINES) return null
    val paper = Paper(strip, lines, outer = max(2, (area.across(side) * OUTER).toInt()))
    val depth = if (paper.isPaper) {
        paper.depth(COARSE, lastCrossing) ?: paper.depth(paper.fineTolerance, lastCrossing)
    } else {
        null
    }
    return depth?.let { Margin(it, paper.tone) }
}

/** What lies along one side of a picture, taken for paper: its tone at each of [lines], read from [outer] pixels. */
private class Paper(private val strip: Strip, private val lines: List<Int>, private val outer: Int) {
    /** The light changes a little along a side, so each line has a tone of its own. */
    private val tones: IntArray = run {
        // The very first pixel can be the scan's own edge.
        val read = IntArray(lines.size) { i -> middleColour(IntArray(outer) { strip.colour(lines[i], it + 1) }) }
        val reach = max(2, (lines.size * SMOOTHING).toInt())
        IntArray(read.size) { middleColour(read.copyOfRange(max(0, it - reach), min(read.size, it + reach + 1))) }
    }

    /** The tone of the whole side. */
    val tone: Int = middleColour(tones)

    /** How far each line's outermost pixel is from its tone, sorted. The next ones can be the picture's already. */
    private val noise: List<Int> = tones.indices.map { strip.colour(lines[it], 1).distanceTo(tones[it]) }.sorted()

    /** What stands out from this paper: smooth paper shows a paler edge than rough paper does. */
    val fineTolerance: Int = (noise.at(USUAL_NOISE) * NOISE_FACTOR + ABOVE_NOISE).toInt().coerceIn(FINE, COARSE)

    val isPaper: Boolean = run {
        val channels = tone.channels()
        val spread = channels.indices.maxOf { channel ->
            val along = tones.map { it.channels()[channel] }.sorted()
            along.at(SPREAD_TO) - along.at(SPREAD_FROM)
        }
        val isPale = channels.min() >= LIGHT && channels.max() - channels.min() <= COLOURFUL
        isPale && spread <= UNEVEN && noise.at(SMOOTH_SHARE) <= ROUGH
    }

    /**
     * How deep the paper goes, when it ends in a straight line. What is further from its tone than [tolerance] is not
     * paper.
     */
    fun depth(tolerance: Int, lastCrossing: Double): Int? {
        val crossings = tones.indices.map { crossing(it, tolerance) }.sorted()
        val first = crossings.at(FIRST_CROSSING)
        val last = crossings.at(lastCrossing)
        val lean = max(JITTER, min(strip.length * LEAN, strip.depth * LEAN_IN_DEPTH).toInt())
        val isStraight = first >= 2 && last < strip.depth && last - first <= lean
        return if (isStraight) crossings.last { it <= first + lean } else null
    }

    private fun crossing(index: Int, tolerance: Int): Int {
        var row = 0
        for (deep in 0 until strip.depth) {
            row = if (strip.colour(lines[index], deep).distanceTo(tones[index]) > tolerance) row + 1 else 0
            if (row == NOT_A_SPECK) return deep + 1 - NOT_A_SPECK
        }
        return strip.depth
    }
}

/** Of this sorted list, the value that [share] of it lie below. */
private fun List<Int>.at(share: Double): Int = this[(size * share).toInt()]
