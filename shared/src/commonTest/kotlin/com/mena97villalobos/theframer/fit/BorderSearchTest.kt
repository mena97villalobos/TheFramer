package com.mena97villalobos.theframer.fit

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDTH = 1000
private const val HEIGHT = 800
private const val WHITE = 0xFFFFFF

/** A picture whose every pixel is [colour] of its place; noise comes from a fixed seed. */
private fun picture(width: Int = WIDTH, height: Int = HEIGHT, colour: Random.(x: Int, y: Int) -> Int): PixelGrid {
    val random = Random(7)
    val pixels = IntArray(width * height) { random.colour(it % width, it / width) }
    return PixelGrid(width, height) { part ->
        IntArray(part.width * part.height) {
            pixels[(part.top + it / part.width) * width + part.left + it % part.width]
        }
    }
}

private fun grey(level: Int): Int = level.coerceIn(0, 255).let { (it shl 16) or (it shl 8) or it }

/** Museum black, not quite even. */
private fun Random.backing(): Int = grey(nextInt(0, 5))

/** Lively paint, from dark to light. */
private fun Random.paint(): Int = grey(nextInt(45, 230))

class BorderSearchTest {
    private val whole = PixelRect(0, 0, WIDTH, HEIGHT)

    @Test
    fun theBlackAroundACanvasIsLeftOut() {
        val canvas = PixelRect(30, 40, 930, 700)
        val content = contentInsideBorders(
            picture { x, y ->
                if (x in canvas.left until canvas.right && y in canvas.top until canvas.bottom) paint() else backing()
            },
        )
        // A hundredth of the picture more than the black, for the edge of the canvas.
        assertTrue(content.left in 38..42 && content.top in 46..50, "$content")
        assertTrue(content.right in 948..952 && content.bottom in 730..734, "$content")
    }

    @Test
    fun aCanvasThatHangsALittleCrookedLeavesNoBlackInTheCrop() {
        val turn = 0.006
        val inside: (Int, Int) -> Boolean = { x, y ->
            val fromMiddle = y - HEIGHT / 2
            x > 28 + fromMiddle * turn && x < 965 + fromMiddle * turn && y in 30..760
        }
        val content = contentInsideBorders(picture { x, y -> if (inside(x, y)) paint() else backing() })
        for (y in content.top until content.bottom) {
            assertTrue(inside(content.left, y) && inside(content.right - 1, y), "row $y of $content")
        }
        assertTrue(content.width > 900, "no more than needed: $content")
    }

    @Test
    fun darkPaintAlongPartOfTheEdgeDoesNotHideTheBorder() {
        val content = contentInsideBorders(
            picture { x, y ->
                when {
                    x !in 25 until 975 || y !in 25 until 775 -> backing()

                    // A dark tree at the left, over a tenth of the height.
                    y in 300..380 && x < 200 -> grey(nextInt(0, 12))

                    else -> paint()
                }
            },
        )
        assertTrue(content.left in 33..37 && content.right in 963..967, "$content")
    }

    @Test
    fun aDarkPaintingWithoutABorderStaysWhole() {
        val rembrandt = picture { x, y ->
            val light = (110 - hypot(x - 500.0, y - 350.0) / 4).roundToInt()
            grey(nextInt(0, 14) + light.coerceAtLeast(0))
        }
        assertEquals(whole, contentInsideBorders(rembrandt))
    }

    @Test
    fun aNightSkyStaysWhole() {
        val stars = picture { _, _ -> if (nextInt(400) == 0) grey(230) else grey(nextInt(0, 6)) }
        assertEquals(whole, contentInsideBorders(stars))
        // A black sky that ends in a flat horizon: straight, but a border would be on more than one side.
        val moon = picture { _, y -> if (y < 70) grey(nextInt(0, 4)) else paint() }
        assertEquals(whole, contentInsideBorders(moon))
        // One even strip of another colour, a white caption line, does not make it a border either.
        val captioned = picture { _, y ->
            when {
                y < 70 -> grey(nextInt(0, 4))
                y >= 760 -> WHITE
                else -> paint()
            }
        }
        assertEquals(whole, contentInsideBorders(captioned))
    }

    @Test
    fun aPlainBackgroundStaysWhole() {
        val studio = picture { x, y ->
            if (abs(x - 500) < 150 && y > 200) paint() else grey(238 + nextInt(-1, 2))
        }
        assertEquals(whole, contentInsideBorders(studio))
        // One perfectly even colour at the top, over a flat roof: a sky.
        val sky = picture { _, y -> if (y < 60) 0x9CC4F0 else paint() }
        assertEquals(whole, contentInsideBorders(sky))
    }

    @Test
    fun aRoundPaintingStaysWhole() {
        val tondo = picture { x, y -> if (hypot(x - 500.0, (y - 400.0) * 1.2) < 470) paint() else backing() }
        assertEquals(whole, contentInsideBorders(tondo))
    }

    @Test
    fun darknessWithASlantedOrCurvedEdgeStaysWhole() {
        val curtains = picture { x, y -> if (min(x, WIDTH - 1 - x) > 20 + y / 10) paint() else backing() }
        assertEquals(whole, contentInsideBorders(curtains))
        val porthole = picture { x, y ->
            if (min(x, WIDTH - 1 - x) > 20 + (y - 400) * (y - 400) / 2000) paint() else backing()
        }
        assertEquals(whole, contentInsideBorders(porthole))
    }

    @Test
    fun aPaperMarginStaysWhole() {
        val print = picture { x, y ->
            if (x in 60 until 940 && y in 50 until 750) paint() else grey(nextInt(224, 238))
        }
        assertEquals(whole, contentInsideBorders(print))
    }

    @Test
    fun anExactlyEvenFrameIsLeftOutWhenItIsOnBothSides() {
        val framed = picture { x, y -> if (x in 50 until 950 && y in 50 until 750) paint() else WHITE }
        val content = contentInsideBorders(framed)
        assertTrue(content.left in 58..62 && content.right in 938..942, "$content")
        val oneSide = picture { x, _ -> if (x >= 50) paint() else WHITE }
        assertEquals(whole, contentInsideBorders(oneSide))
    }

    @Test
    fun aBlackStripOnOneSideIsOnlyBelievedWhenThin() {
        assertTrue(contentInsideBorders(picture { x, _ -> if (x < 8) backing() else paint() }).left in 16..20)
        assertEquals(whole, contentInsideBorders(picture { x, _ -> if (x < 60) backing() else paint() }))
    }

    @Test
    fun aCanvasWithBlackOnTwoSidesLosesItsEdgeOnAll() {
        val content = contentInsideBorders(picture { x, y -> if (x < 25 || y < 30) backing() else paint() })
        assertTrue(content.left in 33..37 && content.top in 36..40, "$content")
        assertEquals(WIDTH - 10, content.right)
        assertEquals(HEIGHT - 8, content.bottom)
    }

    @Test
    fun darkTreesAgainstTheBlackAreNoReasonToKeepIt() {
        // Along more than a third of the left side the picture is as dark as the black around it.
        val isShore = { x: Int, y: Int -> x < 200 + y / 9 && y > 480 }
        val isPicture = { x: Int, y: Int -> x in 40 until 960 && y in 30 until 770 && !isShore(x, y) }
        val content = contentInsideBorders(picture { x, y -> if (isPicture(x, y)) paint() else backing() })
        assertTrue(content.left in 48..53, "$content")
        // Without black on the other sides, the same darkness is only a dark shore.
        val shoreAlone = picture { x, y -> if (isShore(x, y)) backing() else paint() }
        assertEquals(whole, contentInsideBorders(shoreAlone))
    }

    @Test
    fun aBorderDeeperThanTheSearchIsLeftAlone() {
        val deep = picture { x, _ -> if (x in 200 until 800) paint() else backing() }
        assertEquals(whole, contentInsideBorders(deep))
    }

    @Test
    fun theSmallestPicturesAndPanoramasDoNotBreakTheSearch() {
        assertEquals(PixelRect(0, 0, 1, 1), contentInsideBorders(picture(1, 1) { _, _ -> 0 }))
        assertEquals(PixelRect(0, 0, 20, 9), contentInsideBorders(picture(20, 9) { _, _ -> paint() }))
        // In the few rows searched here even a ragged edge stays close to a line, for the length of this one.
        val scroll = picture(3000, 200) { x, y -> if (min(y, 199 - y) > 2 + x / 7 % 16) paint() else backing() }
        assertEquals(PixelRect(0, 0, 3000, 200), contentInsideBorders(scroll))
    }
}
