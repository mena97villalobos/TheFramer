package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.toArgb

/*
 * The way back from what the note beside an export says to the editor's own terms, so that a kept picture can be
 * adjusted from how it is.
 */

/** Whether the export was made from just this [original], and not from a photo that was edited since. */
internal fun ExportedPart.isOf(original: OriginalImage): Boolean =
    rawWidth == original.rawWidth && rawHeight == original.rawHeight && bytes == original.bytes

/** How many quarter turns to the right the user gave the picture, which opens as [opened]. */
internal fun ExportedPart.turnsFrom(opened: ExifOrientation): Int {
    val turned = generateSequence(opened) { it.turnedRight() }.take(FULL_TURN)
    return turned.indexOfFirst { it.code == orientation }.coerceAtLeast(0)
}

/** The margin that was chosen for the export; null for none, or for a colour this version does not have. */
internal val ExportedPart.frameMargin: FrameMargin?
    get() = margin?.let { painted ->
        val least = minOf(painted.place.left, painted.place.top)
        val width = MarginWidth.entries.lastOrNull { it.pixels <= least }
        val colour = MarginColour.entries.find { it.color.toArgb() == painted.argb }
        if (width != null && colour != null) FrameMargin(width, colour) else null
    }

/**
 * Where the crop of the export is in [geometry], which has its margin; null when it is where every picture starts.
 * Exported again without a change it is the same file: the TV would take anything else for another picture.
 */
internal fun ExportedPart.cropIn(geometry: CropGeometry): CropState? {
    if (state != null) return geometry.clamp(state).takeUnless { it == geometry.initial() }
    val rect = PixelRect(left, top, width, height)
    val crop = CropState(
        zoom = geometry.coverWidth / rect.width,
        centerX = rect.left + rect.width / 2.0,
        centerY = rect.top + rect.height / 2.0,
    )
    return geometry.clamp(crop).takeUnless { rect == geometry.cropRect(geometry.initial()) }
}
