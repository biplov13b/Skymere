package com.biplov.skymere.scene

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class Insets(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/**
 * Where everything sits, in pixel cells, for any window: phone, tablet or split screen.
 * A cell is a whole number of screen pixels, so the art is never blurred.
 */
data class SceneLayout(
    val cell: Int, val w: Int, val h: Int, val wide: Boolean, val unit: Double,
    /** Waterline and top of the near bank. */
    val horizon: Int, val bank: Int,
    /** First and last bar centres, and the row the bars stand on. */
    val barStart: Int, val barEnd: Int, val barBase: Int,
    /** Top-left of the place name; right edge and top of the temperature. */
    val nameX: Int, val nameY: Int, val digitsRight: Int, val digitsY: Int, val digitScale: Double,
    /** Longest place name that fits beside the temperature, in cells. */
    val nameRoom: Int,
    /** Left edge of the widest temperature of the day. */
    val digitsLeft: Int,
    /** Stars and rain keep out of the corner left of [quietX] and above [quietY], which holds the place name. */
    val quietX: Int, val quietY: Int, // [quietX] is NO_WORDS where there is no name, and then the light of the sun may spread there too
    /** The small widget: no bars, and everything drawn smaller. */
    val card: Boolean = false,
    /** With the week open the picture has moved up [lift] rows, and only its first [strip] rows on the screen are left uncovered. */
    val lift: Int = 0, val strip: Int = 0,
) {
    /** Row where the picture ends and the plain strip under the bars begins. */
    val floor get() = min(bank + 6, h)
    /** Column where the lake scene, 276 cells wide when whole, begins. In landscape the cottage stands right of the middle. */
    val originX get() = if (wide) floor(w * .66 + .5).toInt() - 198 else (w - 276).floorDiv(2)
    /** The mountains and clouds grow with a tall sky. */
    val landScale get() = if (card) horizon / 142.0 else (horizon / 214.0).coerceIn(.9, 1.5).let { if (horizon == 142) 1.0 else it }
    /** How much taller the sky is than in the original square picture. */
    val skyScale get() = horizon / 142.0
    val digitsBottom get() = digitsY + (Digits.H * digitScale).toInt()
    /** How far the picture spreads, in cells, at its softest under an open menu. */
    val blur get() = min(w, h) / 78f

    /** Not limited to the day, so a drag can pull past its ends. */
    fun hourAt(xPx: Float): Double = (xPx / cell - barStart) / (barEnd - barStart) * 24.0
    fun barX(hour: Double): Double = barStart + (barEnd - barStart) * hour / 24

    /** The same picture for a small copy of the screen. */
    fun shrunk(width: Int, height: Int): SceneLayout = wallpaper(width, height, 1f, Insets()).let { it.copy(bank = floor(it.h * bank / h.toDouble() + .5).toInt()) }

    companion object {
        const val NO_WORDS = -1000
        /** The small widget, with the shore and a little water. When it is [low] its button stands beside the temperature instead of under it. */
        fun small(width: Int, height: Int, density: Float, nameWidth: Int = 0, tempRoom: Int = 100): SceneLayout {
            val cell = max(1, floor(height / 84.0 + .5).toInt()); fun cells(px: Double) = ceil(px / cell).toInt()
            val w = max(1, cells(width.toDouble())); val h = max(1, cells(height.toDouble())); val low = low(height, density)
            val left = cells(15.0 * density); val right = w - left - if (low) cells(30.0 * density) else 0
            val scale = h * (if (low) .5 else .42) / Digits.H; val digits = right - (tempRoom * scale).toInt(); val top = cells((if (low) 5.0 else 11.0) * density)
            return SceneLayout(cell, w, h, false, .41 * h / 76, floor(h * .68 + .5).toInt(), h + 4, 0, w, h, left, top, right, if (low) (h - (Digits.H * scale).toInt()) / 2 else top + 1, scale, max(20, digits - left - 8), digits,
                left + cells(max(nameWidth.toFloat(), 84 * density).toDouble()), top + cells(40.0 * density), card = true)
        }
        fun low(height: Int, density: Float) = height < 72 * density
        /** A wide and low widget has its buttons beside the bars instead of under them. */
        fun beside(width: Int, height: Int, density: Float) = height < 250 * density && width >= 330 * density

        /** For a wallpaper: the scene exactly where the app shows it, waterline and shore alike, but without words and bars. The sun keeps clear of a clock at the top. */
        fun wallpaper(width: Int, height: Int, density: Float, insets: Insets): SceneLayout = of(width, height, density, insets).let { l ->
            l.copy(nameX = 0, nameY = 0, digitsLeft = 0, digitsRight = l.w, digitsY = 0, digitScale = 0.0, quietX = NO_WORDS, quietY = floor(l.h * .117 + .5).toInt(), lift = 0, strip = 0)
        }

        /**
         * [nameWidth] is the full width of the place name in screen pixels, [tempRoom] the widest temperature of the day, from [Digits.room].
         * Digits shrink when the two would meet, and when they would cover the landmark of a low picture. A [widget] keeps room for its buttons under the bars.
         */
        fun of(width: Int, height: Int, density: Float, insets: Insets = Insets(), nameWidth: Int = 0, tempRoom: Int = 100, widget: Boolean = false): SceneLayout {
            val cell = max(1, floor(min(width, height) / 272.0 + .5).toInt())
            fun cells(px: Double) = ceil(px / cell).toInt()
            val w = max(1, cells(width.toDouble())); val h = max(1, cells(height.toDouble()))
            val wide = w > h
            val beside = widget && beside(width, height, density); val margin = cells(15.0 * density)
            val pad = if (widget) margin else if (wide) 26 else 19
            val left = max(pad, if (widget) 0 else cells(insets.left.toDouble()) + 6)
            val right = w - max(pad, if (widget) 0 else cells(insets.right.toDouble()) + 6)
            val top = if (widget) margin else max(if (wide) 11 else 21, cells(insets.top.toDouble()) + 5)
            // Under the bars: their labels, then the arrow to the week. Over them: the marker and its hour, clear of the shore.
            val below = if (widget) cells((if (beside) 26.0 else 74.0) * density) else max(if (wide) 19 else 32, cells(insets.bottom + (if (wide) 46.0 else 57.0) * density))
            val over = if (beside) 46.0 * density / cell else if (widget) 50.0 else if (wide) 46.0 else 75.0; val water = max(20.0, h * .12)
            val horizon = floor(h * (if (wide) .475 else .535) + .5).toInt().let { if (widget) min(it, (h - below - over - water).toInt()).coerceAtLeast(24) else it }
            val panel = min(max(if (wide) min(72.0, h * .4) else min(118.0, h * .24), below + over), h - horizon - water)
            val bank = floor(h - panel + .5).toInt()
            val name = cells(nameWidth.toDouble())
            fun digitsLeft(scale: Double) = right - (tempRoom * scale).toInt()
            val high = widget && top + 1 + Digits.H > horizon - 78 * (horizon / 214.0).coerceIn(.9, 1.5)
            val scale = if (wide || high || left + name + 10 > digitsLeft(1.0)) .68 else 1.0
            val quietY = top + cells((if (widget) 44.0 else 56.0) * density); val digitsBottom = top + 1 + (Digits.H * scale).toInt()
            // Far enough up that the clouds stop just short of the words, and a strip that ends at the shore.
            val clear = max(0.0, horizon - quietY - 92 * (horizon / 214.0).coerceIn(.9, 1.5)).toInt()
            val strip = min(horizon - clear - 10, floor(h * if (wide) .38 else .5).toInt()).coerceAtLeast(max(quietY, digitsBottom) + 8)
            return SceneLayout(
                cell, w, h, wide, if (wide) .74 else 1.0, horizon, bank,
                barStart = left + 3, barEnd = if (beside) w / 2 - 6 else right - 4,
                barBase = h - below,
                nameX = left, nameY = top, digitsRight = right, digitsY = top + 1, digitScale = scale, nameRoom = max(20, digitsLeft(scale) - left - 8), digitsLeft = digitsLeft(scale),
                quietX = left + max(if (wide) 70 else 86, name), quietY = quietY,
                lift = max(clear, horizon - 10 - strip), strip = strip,
            )
        }
    }
}
