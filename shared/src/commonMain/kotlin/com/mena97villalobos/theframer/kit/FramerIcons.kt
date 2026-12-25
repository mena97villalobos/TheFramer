package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mena97villalobos.designsystem.icons.rememberDesignIcon
import com.mena97villalobos.designsystem.icons.withStrokeWidth
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignIconStroke

private const val PREFIX = "FramerIcons."
private const val GRID = 24
private val GridSize = GRID.dp

/**
 * The glyphs the design system does not draw, in its style: a 24-unit grid, open strokes with round caps. Draw them
 * with [Glyph], which gives both sets the theme's stroke.
 */
internal object FramerIcons {
    /** A screen on a stand: the TV. */
    val Tv: ImageVector by lazy { stroked("Tv", "M3 5 H21 V17 H3 Z", "M8 21 H16") }

    /** Three joined dots: hand the picture to another app. */
    val Share: ImageVector by lazy {
        stroked(
            "Share",
            "M15 5 A3 3 0 1 0 21 5 A3 3 0 1 0 15 5",
            "M3 12 A3 3 0 1 0 9 12 A3 3 0 1 0 3 12",
            "M15 19 A3 3 0 1 0 21 19 A3 3 0 1 0 15 19",
            "M8.6 10.5 L15.4 6.5",
            "M8.6 13.5 L15.4 17.5",
        )
    }

    /** Three dots: more to do. The design system's are single points of its line, which are hard to see. */
    val More: ImageVector by lazy {
        val top = "M10.75 5 A1.25 1.25 0 1 0 13.25 5 A1.25 1.25 0 1 0 10.75 5 Z"
        val middle = "M10.75 12 A1.25 1.25 0 1 0 13.25 12 A1.25 1.25 0 1 0 10.75 12 Z"
        val bottom = "M10.75 19 A1.25 1.25 0 1 0 13.25 19 A1.25 1.25 0 1 0 10.75 19 Z"
        vector("More", listOf(top, middle, bottom), filled = true)
    }

    /** Crossing arrows: another one, at random. */
    val Shuffle: ImageVector by lazy {
        stroked(
            "Shuffle",
            "M3 7 H6 L16 17 H21",
            "M3 17 H6 L9 14",
            "M13 10 L16 7 H21",
            "M18 4 L21 7 L18 10",
            "M18 14 L21 17 L18 20",
        )
    }

    /** An arrow going round to the right: turn a quarter. */
    val Rotate: ImageVector by lazy { stroked("Rotate", "M21 4 V9 H16", "M19.5 14.5 A8 8 0 1 1 17.7 6.2 L21 9") }

    /** An arrow leaving a box: opens in the browser. */
    val OpenOutside: ImageVector by lazy {
        stroked("OpenOutside", "M14 4 H20 V10", "M20 4 L11 13", "M18 14 V20 H4 V6 H10")
    }

    /** An arrow into a tray: save a copy on the phone. */
    val Save: ImageVector by lazy { stroked("Save", "M12 4 V15", "M7 10 L12 15 L17 10", "M4 20 H20") }

    /** A filled star: saved. The outlined one is the design system's. */
    val StarFilled: ImageVector by lazy {
        val star = "M12 3 L14.8 8.7 L21 9.6 L16.5 14 L17.6 20.2 L12 17.3 L6.4 20.2 L7.5 14 L3 9.6 L9.2 8.7 Z"
        vector("StarFilled", listOf(star), filled = true)
    }

    /** A filled heart: a favourite of the TV's own list, which is another one than what is saved in the app. */
    val Heart: ImageVector by lazy {
        val heart = "M12 20 L4.6 12.6 A4.7 4.7 0 0 1 12 6.8 A4.7 4.7 0 0 1 19.4 12.6 Z"
        vector("Heart", listOf(heart), filled = true)
    }

    private fun stroked(name: String, vararg paths: String): ImageVector = vector(name, paths.toList(), filled = false)

    private fun vector(name: String, paths: List<String>, filled: Boolean): ImageVector = ImageVector.Builder(
        name = PREFIX + name,
        defaultWidth = GridSize,
        defaultHeight = GridSize,
        viewportWidth = GRID.toFloat(),
        viewportHeight = GRID.toFloat(),
    ).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = DesignIconStroke.REGULAR,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

/** [icon], one of ours or the design system's, at the theme's stroke width. */
@Composable
internal fun rememberGlyph(icon: ImageVector): ImageVector {
    val stroke = LocalDesignMetrics.current.iconStroke
    return if (icon.name.startsWith(PREFIX)) {
        remember(icon, stroke) { icon.withStrokeWidth(stroke) }
    } else {
        rememberDesignIcon(icon)
    }
}

/** Draws [icon] in [tint]. */
@Composable
internal fun Glyph(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = DesignIconSize.bar,
    tint: Color = LocalDesignColors.current.Ink,
) {
    Image(
        imageVector = rememberGlyph(icon),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}
