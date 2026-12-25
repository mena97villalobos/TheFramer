package com.mena97villalobos.theframer.fit

import kotlin.math.abs
import kotlin.math.max

private const val BYTE = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8

/** A picture the border search can read; [read] gives the colours (ARGB) of a part of it, row by row. */
internal class PixelGrid(val width: Int, val height: Int, val read: (PixelRect) -> IntArray) {
    val whole: PixelRect = PixelRect(0, 0, width, height)
}

/** A side of a picture. An upright one is crossed from left to right, or from right to left. */
internal enum class Side(val isUpright: Boolean) {
    Left(true),
    Top(false),
    Right(true),
    Bottom(false),
    ;

    val opposite: Side get() = entries[(ordinal + 2) % entries.size]
}

/** How far it is from [side] to the opposite one. */
internal fun PixelRect.across(side: Side): Int = if (side.isUpright) width else height

/** How long [side] is. */
internal fun PixelRect.along(side: Side): Int = if (side.isUpright) height else width

/** What is left of this area when [cut] pixels are taken from each side. */
internal fun PixelRect.without(cut: (Side) -> Int): PixelRect {
    val cuts = Side.entries.associateWith(cut)
    return PixelRect(
        left = left + cuts.getValue(Side.Left),
        top = top + cuts.getValue(Side.Top),
        width = width - cuts.getValue(Side.Left) - cuts.getValue(Side.Right),
        height = height - cuts.getValue(Side.Top) - cuts.getValue(Side.Bottom),
    )
}

/**
 * The strip along [side] of a picture that a border can be in. A line crosses it from the picture's side inwards;
 * [length] lines lie next to each other along the side, each [depth] pixels deep.
 */
internal class Strip(private val colours: IntArray, side: Side, val depth: Int, val length: Int) {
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

    /** The lines without the [share] at either end: there, a border along the next side hides where this one ends. */
    fun middleLines(share: Double): IntRange = (length * share).toInt()..(length * (1 - share)).toInt() - 1
}

/** The strip along [side] of [area] that reaches in by [share] of it. */
internal fun PixelGrid.strip(side: Side, area: PixelRect, share: Double): Strip {
    val depth = (area.across(side) * share).toInt()
    val part = when (side) {
        Side.Left -> area.copy(width = depth)
        Side.Top -> area.copy(height = depth)
        Side.Right -> area.copy(left = area.right - depth, width = depth)
        Side.Bottom -> area.copy(top = area.bottom - depth, height = depth)
    }
    return Strip(if (depth > 0) read(part) else IntArray(0), side, depth, area.along(side))
}

private fun Int.channel(shift: Int): Int = shr(shift) and BYTE

/** This colour's red, green and blue, 0 to 255. */
internal fun Int.channels(): IntArray = intArrayOf(channel(RED_SHIFT), channel(GREEN_SHIFT), channel(0))

/** How far apart two colours are in the channel they differ most in, 0 to 255. */
internal fun Int.distanceTo(other: Int): Int = max(
    abs(channel(RED_SHIFT) - other.channel(RED_SHIFT)),
    max(abs(channel(GREEN_SHIFT) - other.channel(GREEN_SHIFT)), abs(channel(0) - other.channel(0))),
)

/** The median of each channel, so that a few specks do not count. */
internal fun middleColour(colours: IntArray): Int {
    fun middle(shift: Int): Int {
        val values = IntArray(colours.size) { colours[it].channel(shift) }
        values.sort()
        return values[values.size / 2]
    }
    return (middle(RED_SHIFT) shl RED_SHIFT) or (middle(GREEN_SHIFT) shl GREEN_SHIFT) or middle(0)
}
