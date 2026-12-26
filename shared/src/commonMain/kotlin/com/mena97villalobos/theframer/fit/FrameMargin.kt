package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mena97villalobos.theframer.core.FramePanel
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** How wide the cut edge of a margin is, in pixels of the panel: 3 millimetres on a 65 inch Frame. */
private const val CUT_EDGE = 8

/** How far the cut edge is from the margin's own colour, on the way to black or to white. */
private const val EDGE_SHADE = 0.15

private const val BYTE = 0xFF
private const val MID_GREY = 127

/** The Frame's whole panel, in its pixels. */
internal val WholePanel = PixelRect(0, 0, FramePanel.WIDTH, FramePanel.HEIGHT)

/**
 * A margin around the picture: at least [width] on every side, in [colour]. It is painted into the picture, so that the
 * TV shows what the editor does. [argb] is what the colour looks like exactly: TVs differ in it a little, and a picture
 * keeps the one it was made with.
 */
@Immutable
@Serializable
internal data class FrameMargin(val width: MarginWidth, val colour: MarginColour, val argb: Int = colour.argb)

/**
 * How wide a margin is at least, in [pixels] of the panel: as wide as Samsung's own thin, normal and wide mats, which
 * is about 7, 12 and 17 centimetres on a 65 inch Frame.
 */
internal enum class MarginWidth(val label: String, val pixels: Int) {
    Thin("Thin", pixels = 192),
    Medium("Medium", pixels = 320),
    Wide("Wide", pixels = 448),
}

/**
 * The colours a margin can have, from light to dark and then around the colour wheel. All but two are those of the TV's
 * own mats, which it calls [tvName], by the values a 2022 Frame gave for them; [MarginPalette] has those of the TV that
 * is connected. [White] and [Black] are added: the TV's lightest is a light grey, and what it calls black is the dark
 * grey of [Charcoal].
 */
internal enum class MarginColour(val label: String, val color: Color, val tvName: String? = null) {
    White("White", Color(red = 255, green = 255, blue = 255)),
    Polar("Polar white", Color(red = 232, green = 230, blue = 231), "polar"),
    Warm("Warm white", Color(red = 231, green = 231, blue = 223), "warm"),
    Antique("Antique white", Color(red = 224, green = 219, blue = 210), "antique"),
    Sand("Sand", Color(red = 164, green = 145, blue = 113), "sand"),
    Grey("Grey", Color(red = 137, green = 136, blue = 134), "neutral"),
    Charcoal("Charcoal", Color(red = 34, green = 34, blue = 33), "black"),
    Black("Black", Color(red = 0, green = 0, blue = 0)),
    Navy("Navy", Color(red = 39, green = 53, blue = 74), "navy"),
    SkyBlue("Sky blue", Color(red = 105, green = 192, blue = 211), "skyblue"),
    Turquoise("Turquoise", Color(red = 46, green = 150, blue = 141), "turquoise"),
    Seafoam("Seafoam", Color(red = 90, green = 104, blue = 101), "seafoam"),
    Sage("Sage", Color(red = 170, green = 176, blue = 141), "sage"),
    Apricot("Apricot", Color(red = 239, green = 188, blue = 96), "apricot"),
    RedOrange("Red orange", Color(red = 219, green = 103, blue = 66), "redorange"),
    Burgundy("Burgundy", Color(red = 98, green = 39, blue = 46), "burgandy"),
    Lavender("Lavender", Color(red = 182, green = 171, blue = 177), "lavender"),
    Byzantine("Byzantine", Color(red = 136, green = 86, blue = 137), "byzantine"),
    ;

    /** [color] as one number. */
    val argb: Int get() = color.toArgb()

    internal companion object {
        /** The one that looks most like [argb]. */
        fun closestTo(argb: Int): MarginColour = entries.minBy { colour ->
            colour.argb.channels().zip(argb.channels()) { one, other -> (one - other) * (one - other) }.sum()
        }
    }
}

/** The margin of one export: the picture goes to [place] on the panel, and all around it is [argb], which is opaque. */
@Serializable
internal data class PaintedMargin(val place: PixelRect, val argb: Int) {
    /**
     * What lies under the picture, to paint in this order: the margin, and in it the cut edge around the picture. The
     * TV's own mats have one too. It keeps a pale picture from running into a pale margin.
     */
    val layers: List<PanelLayer>
        get() = listOf(PanelLayer(WholePanel, argb), PanelLayer(place.grownBy(CUT_EDGE), cutEdge(argb)))
}

/** One colour, [argb], over one [part] of the panel. */
internal data class PanelLayer(val part: PixelRect, val argb: Int)

private fun PixelRect.grownBy(pixels: Int) =
    PixelRect(left - pixels, top - pixels, width + 2 * pixels, height + 2 * pixels)

/** The cut edge of a margin in the colour [argb]: a little darker, or a little lighter where the margin is dark. */
internal fun cutEdge(argb: Int): Int {
    val channels = argb.channels()
    val end = if (channels.average() > MID_GREY) 0 else BYTE
    val (red, green, blue) = channels.map { it + ((end - it) * EDGE_SHADE).roundToInt() }
    return Color(red, green, blue).toArgb()
}

/** A margin in the colour [argb] as it is painted with the crop at [state]. */
internal fun CropGeometry.painted(state: CropState, argb: Int): PaintedMargin = PaintedMargin(place(state), argb)
