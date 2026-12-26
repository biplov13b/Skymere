package com.biplov.skymere

import com.biplov.skymere.art.*
import com.biplov.skymere.scene.SceneLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/** The cities must be drawn like the saved pictures, cell for cell. */
class ArtParityTest {
    private fun res(n: String) = javaClass.getResourceAsStream("/art/$n")!!

    @Test fun citiesMatchSavedPictures() {
        val bad = StringBuilder(); var seen = 0
        for (line in res("index.txt").bufferedReader().readLines()) {
            val f = line.split(' '); val w = f[2].toInt(); val h = f[3].toInt(); val city = City.of(f[0].toInt()) ?: continue
            val saved = GZIPInputStream(res("${f[0]}-${f[1]}.gz")).readBytes(); val want = ArtMap(w, h)
            fun byte(i: Int) = saved[i].toInt() and 255
            for (y in 0 until h) for (x in 0 until w) { val i = (y * w + x) * 4; want.put(x, y, byte(i + 1) / 16, byte(i) / 255.0, byte(i + 2) / 127.5 - 1) }
            val got = ArtMap(w, h); val r = Rng(city.seed); val noise = Noise(r)
            drawCity(city, Brush(got, f[4].toInt(), f[5].toInt(), f[6].toDouble(), w * city.x(w, h), r, noise, f[7] == "1"))
            val diff = (0 until w * h * 4 step 4).count { i ->
                fun d(k: Int) = abs((want.rgba[i + k].toInt() and 255) - (got.rgba[i + k].toInt() and 255))
                d(1) != 0 || d(3) != 0 || d(0) > 4 && want.rgba[i + 1].toInt() != Land.BANK || d(2) > 4
            }
            seen++; if (diff > w * h * .001) bad.append("$line: $diff of ${w * h} cells differ\n")
        }
        assertEquals("", bad.toString()); assertEquals(36, seen)
    }

    @Test fun everyWindowIsFilledToTheBottom() {
        for (seed in City.entries.map { it.seed } + 11) for ((w, h) in listOf(1080 to 2400, 2400 to 1080, 1600 to 2560, 2560 to 1600, 700 to 700, 1080 to 800, 540 to 2200)) {
            val l = SceneLayout.of(w, h, 2.5f); val map = drawLand(l, seed)
            for (y in l.horizon + 2 until l.h) for (x in 0 until l.w) assertTrue("hole at $x,$y in $seed ${w}x$h", map.material(x, y) != Land.SKY)
            for (x in 0 until l.w) assertEquals("strip at $x in $seed ${w}x$h", Land.BANK, map.material(x, l.h - 1))
        }
    }
}
