// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.scene

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The numerals: a 5 by 10 skeleton of thick square strokes on a 32 by 62 grid, with softened outer corners. */
object Digits {
    const val W = 32
    const val H = 62
    /** Rows between two numerals on a rolling column, columns between two numerals, and the ring's size. */
    const val ROLL = 74; const val STEP = 40; const val RING = 22
    /** Rows above and below in which a rolling numeral dissolves. */
    const val FEATHER = 10
    private const val O = "#...#"

    private fun dots(from: Int, vararg rows: String) = rows.flatMapIndexed { y, r -> r.mapIndexedNotNull { x, c -> if (c == '#') x.toDouble() to (y + from).toDouble() else null } }
    private fun slant(x0: Double, y0: Int, x1: Double, y1: Int) = List(y1 - y0 + 1) { floor(lerp(x0, x1, it / (y1 - y0).toDouble()) * 100 + .5) / 100 to (y0 + it).toDouble() }

    private val glyphs = listOf(
        dots(0, ".###.", O, O, O, "#.#.#", "#.#.#", O, O, O, ".###."),
        dots(0, "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"),
        dots(0, ".###.", O, O, "....#") + slant(3.67, 4, 1.0, 8) + dots(9, "#####"),
        dots(0, ".###.", O, "....#", "....#", "..##.", "....#", "....#", "....#", O, ".###."),
        slant(2.67, 0, 1.0, 5) + listOf(.33 to 6.0, .67 to 6.0) + dots(5, "...#.", "...#.", "#####", "...#.", "...#."),
        dots(0, "#####", "#....", "#....", "#....", "####.", "....#", "....#", "....#", O, ".###."),
        dots(0, ".###.", O, "#....", "#....", "####.", O, O, O, O, ".###."),
        dots(0, "#####", O, "....#") + slant(3.67, 3, 1.67, 9),
        dots(0, ".###.", O, O, O, ".###.", O, O, O, O, ".###."),
        dots(0, ".###.", O, O, O, O, ".####", "....#", "....#", O, ".###."))

    private val cells = glyphs.map { glyph ->
        val b = BooleanArray(W * H)
        for ((mx, my) in glyph) {
            val x0 = floor(mx * 6 + .5).toInt(); val y0 = floor(my * 6 + .5).toInt()
            for (y in y0 until min(H, y0 + 8)) for (x in x0 until min(W, x0 + 8)) b[y * W + x] = true
        }
        fun on(x: Int, y: Int) = x in 0 until W && y in 0 until H && b[y * W + x]
        val cut = ArrayList<Int>()
        for (y in 0 until H) for (x in 0 until W) for (dx in intArrayOf(1, -1)) for (dy in intArrayOf(1, -1))
            if (on(x, y) && (0 until 5).all { on(x + dx * it, y) && on(x, y + dy * it) && !on(x + dx * it, y - dy) && !on(x - dx, y + dy * it) }) {
                cut += y * W + x; cut += y * W + x + dx; cut += (y + dy) * W + x
            }
        for (i in cut) b[i] = false
        b
    }
    fun on(digit: Int, x: Int, y: Int) = cells[digit][y * W + x]
    fun ring(x: Int, y: Int): Boolean { val d = hypot(x - (RING - 1) / 2.0, y - (RING - 1) / 2.0); return d < RING / 2.0 && d > RING / 2.0 - 6 }

    /** Cells from the left of the first character to the right of the degree ring. */
    fun room(value: Int): Int { val v = abs(value); return (if (v > 99) 140 else if (v > 9) 100 else 60) + if (value < 0) 30 else 0 }
    fun room(day: Day) = day.hours.maxOf { room(it.temp) }
}
