package com.mena97villalobos.theframer.fit

import kotlin.math.abs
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
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8

/** A picture the border search can read; [read] gives the colours (ARGB) of a part of it, row by row. */
internal class PixelGrid(val width: Int, val height: Int, val read: (PixelRect) -> IntArray)

/**
 * The part of [picture] inside the border it was photographed with. Museums often photograph a canvas on black, and
 * the black would show as strips at the sides of the TV. The canvas's edge goes with it, as it does under a frame.
 *
 * A side is cut only where a strip of one colour runs along all of it and ends in a straight line. A dark painting, a
 * night sky or a plain background has no such line and is left whole, as is everything the search is not sure of.
 */
internal fun contentInsideBorders(picture: PixelGrid): PixelRect {
    val found = Side.entries.mapNotNull { side ->
        (picture.border(side, Backing.Black) ?: picture.border(side, Backing.Exact))?.let { side to it }
    }.toMap()
    val certain = found.filter { (side, border) ->
        when (border.backing) {
            Backing.Exact -> found[side.opposite]?.backing == Backing.Exact
            else -> found.size > 1 || border.depth <= picture.across(side) * THIN
        }
    }
    // Black on several sides makes this a photograph of something on black. The other sides are easier to believe then,
    // and its edge shows on all of them.
    val isOnBlack = certain.values.count { it.backing == Backing.Black } > 1
    fun cut(side: Side): Int {
        val rebate = max(JITTER, (picture.across(side) * REBATE).toInt())
        val border = certain[side] ?: if (isOnBlack) picture.border(side, Backing.Dim) else null
        return when {
            border != null -> border.depth + rebate
            isOnBlack -> rebate
            else -> 0
        }
    }
    val left = cut(Side.Left)
    val top = cut(Side.Top)
    return PixelRect(
        left = left,
        top = top,
        width = picture.width - left - cut(Side.Right),
        height = picture.height - top - cut(Side.Bottom),
    )
}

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

/** A strip of [backing] along one side, [depth] pixels deep. */
private class Border(val depth: Int, val backing: Backing)

private enum class Side(val isUpright: Boolean) {
    Left(true),
    Top(false),
    Right(true),
    Bottom(false),
    ;

    val opposite: Side get() = entries[(ordinal + 2) % entries.size]
}

/** How far it is from [side] to the opposite one. */
private fun PixelGrid.across(side: Side): Int = if (side.isUpright) width else height

/**
 * The strip along [side] that a border can be in. A line crosses it from the picture's side inwards; [length] lines
 * lie next to each other along the side, each [depth] pixels deep.
 */
private class Strip(private val colours: IntArray, side: Side, val depth: Int, val length: Int) {
    private val row = if (side.isUpright) depth else length
    private val start = when (side) {
        Side.Left, Side.Top -> 0
        Side.Right -> depth - 1
        Side.Bottom -> (depth - 1) * row
    }
    private val inwards = when (side) {
        Side.Left -> 1
        Side.Top -> row
        Side.Right -> -1
        Side.Bottom -> -row
    }
    private val along = if (side.isUpright) row else 1

    fun colour(line: Int, deep: Int): Int = colours[start + line * along + deep * inwards]

    /** How deep [line] goes before it leaves [colour]; [depth] when it never does. */
    fun crossing(line: Int, colour: Int, tolerance: Int): Int =
        (0 until depth).firstOrNull { colour(line, it).distanceTo(colour) > tolerance } ?: depth
}

private fun PixelGrid.strip(side: Side): Strip {
    val depth = (across(side) * SEARCH_DEPTH).toInt()
    val area = when (side) {
        Side.Left -> PixelRect(0, 0, depth, height)
        Side.Top -> PixelRect(0, 0, width, depth)
        Side.Right -> PixelRect(width - depth, 0, depth, height)
        Side.Bottom -> PixelRect(0, height - depth, width, depth)
    }
    return Strip(if (depth > 0) read(area) else IntArray(0), side, depth, if (side.isUpright) height else width)
}

/** The strip of [backing] along [side], when there is one. */
private fun PixelGrid.border(side: Side, backing: Backing): Border? {
    val strip = strip(side)
    // The ends of the side are left out: there, a border along the neighbouring side hides where this one ends.
    val lines = (strip.length * SEARCH_DEPTH).toInt()..(strip.length * (1 - SEARCH_DEPTH)).toInt() - 1
    if (strip.depth == 0 || lines.isEmpty()) return null
    val colour = lines.map { strip.colour(it, 0) }.middleColour()
    val crossings = lines.map { strip.crossing(it, colour, backing.tolerance) }.sorted()
    val first = crossings[(crossings.size * backing.firstLine).toInt()]
    val last = crossings[(crossings.size * backing.lastLine).toInt()]
    val lean = max(JITTER, min(strip.length * LEAN, strip.depth * LEAN_IN_DEPTH).toInt())
    val isStraight = first > 0 && last < strip.depth && last - first <= lean
    // Past the innermost line that still belongs to the edge, and past where the edge leans to at the ends left out.
    val deepest = crossings.last { it <= first + lean }
    val beyond = ceil((deepest - first) * SEARCH_DEPTH / (1 - 2 * SEARCH_DEPTH)).toInt()
    return if (isStraight && colour.brightest() <= backing.brightest) Border(deepest + beyond, backing) else null
}

private fun Int.channel(shift: Int): Int = shr(shift) and BYTE

private fun Int.brightest(): Int = max(channel(RED_SHIFT), max(channel(GREEN_SHIFT), channel(0)))

private fun Int.distanceTo(other: Int): Int = max(
    abs(channel(RED_SHIFT) - other.channel(RED_SHIFT)),
    max(abs(channel(GREEN_SHIFT) - other.channel(GREEN_SHIFT)), abs(channel(0) - other.channel(0))),
)

/** The median of each channel, so that a few specks do not count. */
private fun List<Int>.middleColour(): Int {
    fun middle(shift: Int): Int = map { it.channel(shift) }.sorted()[size / 2]
    return (middle(RED_SHIFT) shl RED_SHIFT) or (middle(GREEN_SHIFT) shl GREEN_SHIFT) or middle(0)
}
