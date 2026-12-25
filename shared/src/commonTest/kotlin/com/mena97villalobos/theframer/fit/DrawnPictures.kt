package com.mena97villalobos.theframer.fit

import kotlin.random.Random

internal const val WIDTH = 1000
internal const val HEIGHT = 800
internal const val WHITE = 0xFFFFFF

/** A picture whose every pixel is [colour] of its place; noise comes from a fixed seed. */
internal fun picture(width: Int = WIDTH, height: Int = HEIGHT, colour: Random.(x: Int, y: Int) -> Int): PixelGrid {
    val random = Random(7)
    val pixels = IntArray(width * height) { random.colour(it % width, it / width) }
    return PixelGrid(width, height) { part ->
        IntArray(part.width * part.height) {
            pixels[(part.top + it / part.width) * width + part.left + it % part.width]
        }
    }
}

internal fun grey(level: Int): Int = level.coerceIn(0, 255).let { (it shl 16) or (it shl 8) or it }

/** Museum black, not quite even. */
internal fun Random.backing(): Int = grey(nextInt(0, 5))

/** Lively paint, from dark to light. */
internal fun Random.paint(): Int = grey(nextInt(45, 230))

/** Smooth paper, a little darker towards the bottom, where less of the light fell. */
internal fun Random.paper(y: Int): Int = grey(238 - y / 80 + nextInt(-2, 3))
