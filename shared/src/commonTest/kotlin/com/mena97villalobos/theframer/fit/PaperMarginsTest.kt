package com.mena97villalobos.theframer.fit

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Printed colour: lively, and always darker than the paper. */
private fun Random.ink(): Int = grey(nextInt(20, 180))

class PaperMarginsTest {
    private val whole = PixelRect(0, 0, WIDTH, HEIGHT)

    /** A print of 880 by 680 on a sheet with 60 of blank paper all around; [on] draws what else is on the sheet. */
    private fun printOnPaper(
        image: Random.(x: Int, y: Int) -> Int = { _, _ -> ink() },
        on: (x: Int, y: Int) -> Boolean = { _, _ -> false },
    ) = picture { x, y ->
        when {
            x in 60 until 940 && y in 60 until 740 -> image(x, y)
            on(x, y) -> grey(40)
            else -> paper(y)
        }
    }

    @Test
    fun thePaperAroundAPrintIsLeftOut() {
        // A hundredth of the picture goes with the paper, because the edge of a print is never quite straight.
        val content = contentInsideBorders(printOnPaper())
        assertTrue(content.left in 69..72 && content.right in 928..931, "$content")
        assertTrue(content.top in 67..70 && content.bottom in 730..733, "$content")
    }

    @Test
    fun aPaleSkyInsideThePrintStillShowsWhereItEnds() {
        // Only 16 of 255 darker than the paper, over the upper half of both sides.
        val print = printOnPaper(image = { _, y -> if (y < 400) grey(218 + nextInt(-2, 3)) else ink() })
        val content = contentInsideBorders(print)
        assertTrue(content.left in 68..76 && content.right in 924..932, "$content")
    }

    @Test
    fun aTitleUnderThePictureStays() {
        val titled = printOnPaper(on = { x, y -> y in 765..775 && x in 250..750 && x % 5 < 3 })
        val content = contentInsideBorders(titled)
        assertTrue(content.left in 68..76 && content.right in 924..932 && content.top in 66..74, "$content")
        assertEquals(HEIGHT, content.bottom)
    }

    @Test
    fun aMarginWithAStampAtTheSideKeepsThePictureWhole() {
        // Cutting it would take the stamp, and cutting only the other side would leave one strip.
        val stamped = printOnPaper(on = { x, y -> x in 15..35 && y in 300..420 })
        assertEquals(whole, contentInsideBorders(stamped))
    }

    @Test
    fun aSideHalfHiddenByAPaleSkyGoesWithTheOtherThree() {
        // A cloud at the right is as pale as the paper, along more than a third of that side.
        val faded = printOnPaper(image = { x, y -> if (x > 700 && y in 100 until 330) paper(y) else ink() })
        val content = contentInsideBorders(faded)
        assertTrue(content.left in 68..76 && content.right in 924..932, "$content")
    }

    @Test
    fun sandAroundAPoolIsNotPaper() {
        // Pale and even from afar, with straight banks, but many grains are lighter or darker than the rest.
        val sand = picture { x, y ->
            val grain = when (nextInt(10)) {
                in 0..1 -> -21
                in 2..3 -> 21
                else -> 0
            }
            if (x in 60 until 940 && y in 60 until 740) ink() else grey(210 + grain)
        }
        assertEquals(whole, contentInsideBorders(sand))
    }

    @Test
    fun aViewBetweenTwoPaleWallsStaysWhole() {
        val doorway = picture { x, _ -> if (x in 60 until 940) ink() else grey(235 + nextInt(-4, 5)) }
        assertEquals(whole, contentInsideBorders(doorway))
    }

    @Test
    fun aSheetOnAnotherSheetIsFoundInside() {
        val onTable = picture { x, y ->
            when {
                x in 120 until 880 && y in 110 until 690 -> ink()
                x in 40 until 960 && y in 40 until 760 -> grey(200 + nextInt(-2, 3))
                else -> grey(245)
            }
        }
        val content = contentInsideBorders(onTable)
        assertTrue(content.left in 126..146 && content.right in 854..874, "$content")
    }

    @Test
    fun aStripOnOneVisibleSideIsNotCutAlone() {
        // The right side is torn: cutting the left one alone would leave a single strip on the TV.
        val torn = picture { x, y ->
            if (x >= 60 && x < 900 + y * 37 % 90 && y in 60 until 740) ink() else paper(y)
        }
        assertEquals(whole, contentInsideBorders(torn))
    }

    @Test
    fun aPlantOnItsPageStaysWhole() {
        // The page is the picture: nothing on it runs along a side.
        val plate = picture { x, y ->
            val isLeaf = hypot(x - 500.0, (y - 420) / 1.4) < 260 && (x + y) % 9 < 6
            val isStem = abs(x - 500) < 5 && y > 300
            if (isLeaf || isStem) grey(90) else paper(y)
        }
        assertEquals(whole, contentInsideBorders(plate))
    }

    @Test
    fun snowUnderAPaleSkyStaysWhole() {
        val snow = picture { x, y ->
            val hills = 300 + abs(x - 480) / 4
            if (y in hills..hills + 120) ink() else paper(y)
        }
        assertEquals(whole, contentInsideBorders(snow))
    }

    @Test
    fun wallsOfDifferentTonesAreNotOneSheet() {
        // A picture hung in a bright corner: pale on every side, but not with the same paper.
        val room = picture { x, y ->
            when {
                x in 60 until 940 && y in 60 until 740 -> ink()
                x < 60 -> grey(150 + nextInt(-4, 5))
                x >= 940 -> grey(240 + nextInt(-4, 5))
                else -> grey(200 + nextInt(-4, 5))
            }
        }
        assertEquals(whole, contentInsideBorders(room))
    }

    @Test
    fun thePaperOfAPanoramaIsFoundAboveAndBelow() {
        val scroll = picture(3000, 500) { x, y -> if (x in 90 until 2910 && y in 30 until 470) ink() else paper(y) }
        val content = contentInsideBorders(scroll)
        assertTrue(content.top in 33..42 && content.bottom in 458..467, "$content")
    }
}
