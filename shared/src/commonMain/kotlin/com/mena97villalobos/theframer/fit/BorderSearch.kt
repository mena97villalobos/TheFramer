package com.mena97villalobos.theframer.fit

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** How far in from a side a border may reach, as a share of the picture. */
private const val SEARCH_DEPTH = 0.12

/** How far a straight edge may lean over its whole length, for a canvas that was not quite level: 0.7 degrees. */
private const val LEAN = 0.012

/** The same, as a share of how deep the search goes: in the shallow strip of a panorama any line looks straight. */
private const val LEAN_IN_DEPTH = 0.25

/** An edge moves by this many pixels through sampling alone. */
private const val JITTER = 3

/** What is cut past a border, as a share of the picture: the bare, frayed edge of the canvas, which a frame covers. */
private const val REBATE = 0.01

/** A border on one side only is believed up to this share of the picture: a wider one may be a black sky. */
private const val THIN = 0.015

private const val BYTE = 0xFF

/**
 * The part of [picture] inside what it was photographed with: the black around a canvas, then the paper around a print,
 * which can lie on another sheet. Both would show as strips at the sides of the TV.
 *
 * Everything here cuts only strips of one tone that end in a straight line. A dark painting, a night sky, snow or a
 * plain background has no such line and is left whole, as is everything the search is not sure of.
 */
internal fun contentInsideBorders(picture: PixelGrid): PixelRect {
    val canvas = picture.insideBlack()
    val sheet = picture.insidePaper(canvas)
    return when {
        sheet != canvas -> picture.insidePaper(sheet)
        canvas != picture.whole -> canvas
        else -> picture.insideEvenBars()
    }
}

/**
 * The part inside the black a museum photographed a canvas on. The canvas's edge goes with it, as it does under a
 * frame.
 */
private fun PixelGrid.insideBlack(): PixelRect {
    val found = Side.entries.mapNotNull { side -> border(side, Backing.Black)?.let { side to it } }.toMap()
    // Black on several sides makes this a photograph of something on black. The other sides are easier to believe then,
    // and its edge shows on all of them.
    val isOnBlack = found.size > 1
    return whole.without { side ->
        val border = if (isOnBlack) {
            found[side] ?: border(side, Backing.Dim)
        } else {
            found[side]?.takeIf { it.depth <= whole.across(side) * THIN }
        }
        if (border != null || isOnBlack) (border?.depth ?: 0) + rebate(side) else 0
    }
}

/** The part between two bars of the same exact colour, whatever it is. */
private fun PixelGrid.insideEvenBars(): PixelRect {
    val bars = Side.entries.associateWith { border(it, Backing.Exact) }
    return whole.without { side ->
        val bar = bars[side]
        val other = bars[side.opposite]
        val isPair = bar != null && other != null && bar.colour.distanceTo(other.colour) <= Backing.Exact.tolerance
        if (isPair) bar.depth + rebate(side) else 0
    }
}

private fun PixelGrid.rebate(side: Side): Int = max(JITTER, (whole.across(side) * REBATE).toInt())

/**
 * What a strip of one colour looks like: how bright (of 255) its brightest channel may be, how far a pixel's channels
 * may be from its colour, and, of the lines that cross its edge sorted by where they do, which part of them must lie on
 * one straight line.
 */
private enum class Backing(val brightest: Int, val tolerance: Int, val firstLine: Double, val lastLine: Double) {
    /** Black cloth or paper: a little uneven, with dust on it, and dark paint hides some of the canvas's edge. */
    Black(brightest = 40, tolerance = 20, firstLine = 0.10, lastLine = 0.85),

    /** The same on a picture that has black on other sides for certain: greyer, or half hidden by dark trees. */
    Dim(brightest = 60, tolerance = 20, firstLine = 0.10, lastLine = 0.50),

    /** Any other colour has to be exact and complete, which paper, walls and skies never are. */
    Exact(brightest = BYTE, tolerance = 2, firstLine = 0.02, lastLine = 0.95),
}

/** A strip of [colour] along one side, [depth] pixels deep. */
private class Border(val depth: Int, val colour: Int)

/** The strip of [backing] along [side], when there is one. */
private fun PixelGrid.border(side: Side, backing: Backing): Border? {
    val strip = strip(side, whole, SEARCH_DEPTH)
    val lines = strip.middleLines(SEARCH_DEPTH)
    if (strip.depth == 0 || lines.isEmpty()) return null
    val colour = middleColour(IntArray(lines.count()) { strip.colour(lines.first + it, 0) })
    val crossings = lines.map { strip.crossing(it, colour, backing.tolerance) }.sorted()
    val first = crossings[(crossings.size * backing.firstLine).toInt()]
    val last = crossings[(crossings.size * backing.lastLine).toInt()]
    val lean = max(JITTER, min(strip.length * LEAN, strip.depth * LEAN_IN_DEPTH).toInt())
    val isStraight = first > 0 && last < strip.depth && last - first <= lean
    // Past the innermost line that still belongs to the edge, and past where the edge leans to at the ends left out.
    val deepest = crossings.last { it <= first + lean }
    val beyond = ceil((deepest - first) * SEARCH_DEPTH / (1 - 2 * SEARCH_DEPTH)).toInt()
    return if (isStraight && colour.channels().max() <= backing.brightest) Border(deepest + beyond, colour) else null
}

/** How deep [line] goes before it leaves [colour]; [Strip.depth] when it never does. */
private fun Strip.crossing(line: Int, colour: Int, tolerance: Int): Int =
    (0 until depth).firstOrNull { colour(line, it).distanceTo(colour) > tolerance } ?: depth
