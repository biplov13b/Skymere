package com.biplov.skymere.art

import com.biplov.skymere.art.Accent.GOLD
import com.biplov.skymere.art.Accent.GREEN
import com.biplov.skymere.art.Accent.PINK
import com.biplov.skymere.art.Accent.RED
import com.biplov.skymere.art.Mat.BUILDING
import com.biplov.skymere.art.Mat.FAR_HILL
import com.biplov.skymere.art.Mat.LANDMARK
import com.biplov.skymere.art.Mat.MOUNTAIN
import com.biplov.skymere.art.Mat.ROOF
import com.biplov.skymere.art.Mat.SHORE
import com.biplov.skymere.art.Mat.TREE
import com.biplov.skymere.art.Mat.WINDOW
import com.biplov.skymere.art.Mat.WIRE
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Houses in the manner of a country outside India: they line the shore more closely. */
private val Look.abroad get() = homes >= Homes.PORCH

/** Composes an ordinary place from ready-made pieces: land, trees, houses, up to two larger things, and a foreground. */
internal fun drawRegion(k: Look, b: Brush) = b.region(k)

private fun Brush.region(k: Look) {
    val leaf = if (k.sand) SAND else if (k.green) LEAF else 0
    val far = r.next() * 900; val hilly = k.ground == Ground.HIGH_HILLS || k.ground == Ground.SNOW_PEAKS
    /** Tall skies carry taller land. */
    val s = if (roomy) .72 else if (small) .6 else 1.0
    // The land moves up to make room for what lies before it, or under the landmark, as far as the sky above is free.
    val spare = min(92 * (hy / 214.0).coerceIn(.9, 1.5), hy * .65) / u - (k.main?.tall ?: 0.0)
    val before = if (k.field.room == 0.0) 0.0 else min(k.field.room * s, spare).coerceAtLeast(6 * s); val lift = if (k.raised && spare >= 8) min(20 * s, spare) else 0.0
    val shore = hy; hy -= rnd(before * u); map.tint = leaf
    when (k.ground) {
        Ground.SNOW_PEAKS -> { map.tint = 0; peaks(128 * s, 5, .62); map.tint = leaf; hills(22 * s, 46 * s, .02, far, FAR_HILL, .25) }
        Ground.HIGH_HILLS -> { val e = s * (.78 + k.steep * .22); ridges(66 * e, 58 * e, .011, far, MOUNTAIN, .2); ridges(40 * e, 48 * e, .016, far + 40, FAR_HILL, .55); hills(16 * s, 44 * s, .02, far + 90, FAR_HILL, .2) }
        Ground.LOW_HILLS -> { hills(20 * s, 34 * s, .011, far, MOUNTAIN, .15); hills(8 * s, 26 * s, .018, far + 40, FAR_HILL, .3) }
        Ground.FLAT -> hills(6.0, 9.0, .03, far, FAR_HILL, .25)
        Ground.DUNES -> dunes(s)
        Ground.MESAS -> { mesas(74 * s, .0105, far, .3); mesas(44 * s, .017, far + 60, .05); dunes(s * .5) }
    }

    if (k.field == Field.TERRACES) { map.tint = LEAF; riceTerraces(74 * s, far + 300); map.tint = leaf }

    if (k.homes == Homes.CUBES && !hilly) { // a white village on the slope above the water
        val high = 30 * s; for (i in 0 until w) { val x = (i - cx) / u; val top = high * (.55 + .6 * noise.n1(x * .022 + 60)) + noise.n1(x * .3) * 2; for (j in 0 until rnd(top * u)) map.put(i, hy - 1 - j, FAR_HILL, .16 + noise.n2(x * .3, j / u * .2) * .24, (noise.n2(x * .12, j / u * .3) - .5) * 1.1) }
        for (row in 2 downTo 0) { val n = ((right - left) / 17).toInt(); repeat(n) { val x = left + (right - left) * (it + r.next() * .3 + row * .45) / n; val top = high * (.55 + .6 * noise.n1(x * .022 + 60)); if (r.next() < .82) house(k, x, top * row * .33, 13 + r.next() * 4) } }
    }

    // The larger things first, so houses and trees gather at their feet.
    val reach = (if (roomy) 112 else 82) * (.86 + r.next() * .3); val way = if (cx / w > .5) -1 else 1
    val mx = 0.0; val sx = way * reach
    if (k.size >= 2) {
        val hi = if (k.size == 3) 92.0 else if (k.abroad) 44.0 else 58.0
        fun clear(x: Double) = k.main != null && abs(x - mx) < 24
        skyline(left, right, 12.0, hi * s, if (k.abroad && k.size == 2) .16 else if (k.flatRoofs) .5 else .3, ::clear)
        if (k.size == 3) skyline(left, right, 10.0, hi * .55, .46, ::clear)
    }
    k.second?.let { piece(it, sx, s) }
    if (hilly && k.size >= 1) hillTown(k, s)
    else if (k.abroad && k.size >= 2) for (row in (if (k.homes == Homes.CANAL) 0 else 1) downTo 0) { val n = ((right - left) / (if (k.homes == Homes.CANAL) 21 else 16)).toInt(); repeat(n) { val x = left + (right - left) * (it + r.next() * .7 + row * .4) / n; house(k, x, (6.0 + row * 8) * s, 12 + r.next() * 5); if (r.next() < .3) tree(x + 8, (5.0 + row * 8) * s, 6 + r.next() * 4) } }
    if (k.trees == Trees.JUNGLE || k.trees == Trees.PINE && hilly) canopy(k.trees, if (hilly) 13.0 else 5.0)
    if (k.tea && k.field != Field.TERRACES) { map.tint = LEAF; terraces(44 * s, far + 200) }
    if (lift > 0) rise(mx, lift + 1, 32.0); hy -= rnd(lift * u); k.main?.let { piece(it, mx, s) }; hy += rnd(lift * u)

    if (k.size <= 1 || !hilly) {
        val houses = if (k.size == 0) 4 else if (k.abroad) ((right - left) / (if (k.size == 1) 25 else 19)).toInt() else if (k.size == 1) 11 else if (k.homes != Homes.PLAIN) 10 else 7; val free = if (k.main != null && k.main >= Piece.CAPITOL) 38 else 27
        repeat(houses) { i -> val x = left + (right - left) * (i + .2 + r.next() * .6) / houses; if ((k.main == null || lift > 0 || abs(x - mx) > free) && abs(x - sx) > 9) house(k, x, 0.0, 13 + r.next() * 8) }
    }
    grove(k, mx, sx)
    hy = shore; map.tint = leaf
    when (k.field) { Field.STEPS -> riverSteps(before); Field.BLOSSOM -> blossom(before); Field.SALT -> saltFlat(before); else -> Unit }
    map.tint = leaf
    if (k.field == Field.STEPS) Unit
    else if (k.coast) { map.tint = SAND; for (x in 0 until w) for (y in 0 until max(2, rnd((2.2 + noise.n1(x * .05 + 3) * 2) * u))) map.put(x, hy - 1 - y, SHORE, .95 - r.next() * .2) }
    else if (k.size >= 2) { map.tint = 0; quay(2.6) }
    else for (x in 0 until w) for (y in 0 until max(2, rnd((1.4 + noise.n1(x * .09 + 3) * 3) * u))) map.put(x, hy - 1 - y, SHORE, .15 + r.next() * .35)
    map.tint = 0
    for (y in hy until h) for (x in 0 until w) map.put(x, y, Mat.WATER)
    if (!small && k.field == Field.MANGROVES) mangroves(); if (!small && k.spit != 0) spit(k, k.spit)
    if (!small && (k.coast || k.trees == Trees.PALM || k.front == Front.JETTY)) boat(if (r.next() < .5) .3 else .7, .22)
    nearBank(Near.valueOf(k.front.name))
}

/** Like hills, but with sharp crests and folds down the slopes. */
private fun Brush.ridges(base: Double, amp: Double, freq: Double, off: Double, m: Int, t: Double) {
    for (i in 0 until w) {
        val x = i / u; val v = noise.f1(x * freq + off); val crest = 1 - abs(v * 2 - 1).pow(.8)
        val top = (base + amp * (crest - .5) + noise.n1(x * .3 + off) * 3.5 + noise.n1(x * .11 + off) * 5) * u
        val slope = noise.f1((x + 2) * freq + off) - noise.f1((x - 2) * freq + off)
        for (y in rnd(hy - top) until hy) {
            val fold = noise.n2(x * .09 + (hy - y) / u * .05, y / u * .03) - .5
            map.put(i, y, m, min(.4, t + fold * .5), (-slope * 9 + fold * 1.3).coerceIn(-.9, .9))
        }
    }
}

/** Rocky summits with snow above [cap] of their height. */
private fun Brush.peaks(high: Double, count: Int, cap: Double) {
    val n = if (wide) count * 2 else count; val span = (right - left) / n
    val at = List(n) { Triple(left + span * (it + .2 + r.next() * .6), high * (.55 + .45 * r.next()), .72 + r.next() * .5) }
    for (i in 0 until w) {
        val x = (i - cx) / u; var best = 0.0; var p = at[0]
        for (q in at) { val y = q.second - abs(x - q.first) * q.third; if (y > best) { best = y; p = q } }
        best = max(best, high * .22) + (noise.n1(x * .5 + 7) - .5) * 5 + (noise.n1(x * .16 + 40) - .5) * 9
        var j = 0
        while (j < best * u) {
            val y = j / u; val zig = (noise.n2(y * .16 + p.first, x * .07) - .5) * 15; val side = ((x - p.first + zig) / 3).coerceIn(-1.0, 1.0)
            val snow = y > high * cap * .8 + (noise.n1(x * .33 + 90) - .5) * 24 - side * 3
            map.put(i, hy - 1 - j, MOUNTAIN, if (snow) .9 else .12 + (noise.n2(x * .3, y * .12) - .5) * .4, side * .7 + (noise.n2(x * .5 + y * .2, y * .2) - .5) * .5); j++
        }
    }
}

private fun Brush.dunes(s: Double) {
    val o = r.next() * 500
    for ((q, layer) in listOf(Triple(30.0, .013, .62), Triple(19.0, .019, .45), Triple(10.0, .027, .8)).withIndex()) {
        val (high, freq, tone) = layer
        fun top(x: Double): Double { val v = (x * freq + o + q * 9.7); val e = v - floor(v); return high * s * (.35 + .65 * (if (e < .72) (e / .72).pow(1.5) else ((1 - e) / .28).pow(.8)) * (.55 + .45 * noise.n1(floor(v) * 3.1 + q))) }
        for (i in 0 until w) {
            val x = i / u; val v = x * freq + o + q * 9.7; val lee = v - floor(v) > .72; val high1 = top(x) + noise.n1(x * .05 + q * 20) * 5
            for (y in rnd(hy - high1 * u) until hy) { val ripple = if ((y + rnd(noise.n1(x * .06) * 8)) % 5 == 0) -.12 else 0.0; map.put(i, y, SHORE, (if (lee) tone * .5 else tone) + ripple + (r.next() - .5) * .08) }
        }
    }
}

/** Flat-topped rock with darker bands and a skirt of rubble. */
private fun Brush.mesas(high: Double, freq: Double, off: Double, t: Double) {
    for (i in 0 until w) {
        val x = i / u; val v = noise.n1(x * freq + off) * .75 + noise.n1(x * freq * 2.7 + off) * .25
        val q = ((v - .42) / .12).coerceIn(0.0, 1.0); val top = high * (.22 + .5 * q + .28 * ((v - .62) / .05).coerceIn(0.0, 1.0)) + noise.n1(x * .4) * 2
        for (j in 0 until rnd(top * u)) {
            val y = j / u; val band = if (y > high * .24 && floor(y / 5 + noise.n1(x * .05) * 1.4).toInt() % 2 == 0) .16 else 0.0
            map.put(i, hy - 1 - j, MOUNTAIN, (t - band + (noise.n1(x * .7 + 20) - .5) * .25).coerceIn(0.0, .4), (noise.n1(x * .13 + off) - .5) * 1.2)
        }
    }
}

/** Tea gardens: a rounded hill with rows following its curve. */
private fun Brush.terraces(high: Double, off: Double) {
    val c = if (cx / w > .5) left * .62 else right * .62; val half = if (roomy) 96.0 else 62.0
    for (i in 0 until w) {
        val x = (i - cx) / u; val q = 1 - ((x - c) / half).pow(2); if (q <= 0) continue
        val top = high * q.pow(.8) + noise.n1(x * .1 + off) * 3
        for (j in 0 until rnd(top * u)) {
            val y = j / u; val row = (y - top * .55 + sin(x * .06 + off) * 3) / 4.2; val e = row - floor(row)
            map.put(i, hy - 1 - j, FAR_HILL, if (e < .3) .0 else if (e < .6) .7 else 1.0, (c - x) / half * .5)
        }
    }
}

private fun Brush.pine(x: Double, y: Double, s: Double) {
    line(x, y, x, y + s * .3, SHORE, 0.0)
    val rows = rnd(s * u)
    for (j in 0 until rows) {
        val q = j / rows.toDouble(); val tier = (q * 4.6) % 1; val reach = (1 - q) * s * .26 * (.62 + .5 * (1 - tier))
        var i = -reach; while (i <= reach) { at(x + i, y + s * .12 + j / u, TREE, max(0.0, .12 + (if (tier < .25) .0 else .3) + (r.next() - .5) * .35 - i / s), (i / max(.5, reach)).coerceIn(-1.0, 1.0)); i += 1 / u }
    }
}

private fun Brush.acacia(x: Double, y: Double, s: Double) {
    line(x, y, x + s * .05, y + s * .55, SHORE, 0.0); line(x + s * .03, y + s * .3, x - s * .28, y + s * .62, SHORE, 0.0); line(x + s * .03, y + s * .34, x + s * .32, y + s * .64, SHORE, 0.0)
    for ((a, c, q) in listOf(Triple(-.24, .66, .34), Triple(.26, .69, .32), Triple(.02, .78, .4))) disc(x + a * s, y + c * s, q * s, s * .09, TREE) { i, j -> max(0.0, .35 - i * .2 + j * .4 + (r.next() - .5) * .3) }
}

private fun Brush.cypress(x: Double, y: Double, s: Double) = disc(x, y + s * .5, s * .11, s * .5, TREE) { i, _ -> max(0.0, .3 - i * .3 + (r.next() - .5) * .3) }

private fun Brush.canopy(t: Trees, high: Double) {
    val n = ((right - left) / 5.5).toInt()
    for (row in 1 downTo 0) repeat(n) { val x = left + (right - left) * (it + r.next()) / n; val y = high * .5 * row + noise.n1(x * .03 + 400) * high
        if (t == Trees.PINE) pine(x, y * .8, 13 + r.next() * 9) else tree(x, y, 10 + r.next() * 8, hi = if (row == 1) .85 else .6) }
    if (t == Trees.JUNGLE) repeat(if (wide) 8 else 5) { palm(left + (right - left) * (it + r.next()) / (if (wide) 8 else 5), 4.0, 26 + r.next() * 14, TREE, r.next() * .3 - .15) }
}

/** Trees along the shore, leaving the larger things in view. */
private fun Brush.grove(k: Look, mx: Double, sx: Double) {
    val n = when (k.trees) { Trees.NONE -> 0; Trees.ACACIA -> 6; Trees.PALM -> if (k.sand) 6 else 11; Trees.CYPRESS -> if (k.abroad) 9 else 15; else -> if (k.abroad && k.size >= 1) 8 else 15 } * if (wide) 2 else 1
    repeat(n) {
        val x = left + (right - left) * (it + r.next()) / n
        if (abs(x - mx) < 23 && k.main != null || abs(x - sx) < 11) return@repeat
        when (k.trees) {
            Trees.PALM -> palm(x, 1.0, 24 + r.next() * 20, TREE, r.next() * .34 - .17)
            Trees.PINE -> pine(x, 0.0, 13 + r.next() * 12)
            Trees.ACACIA -> acacia(x, 0.0, 20 + r.next() * 12)
            Trees.CYPRESS -> if (r.next() < .55) cypress(x, 0.0, 20 + r.next() * 14) else tree(x, 0.0, 10 + r.next() * 5)
            Trees.JUNGLE -> tree(x, 0.0, 9 + r.next() * 7)
            else -> tree(x, 0.0, 11 + r.next() * 9)
        }
    }
    if (!k.sand && k.trees != Trees.NONE) { var x = left; while (x < right) { if (abs(x - mx) > 20 || k.main == null) disc(x, 0.5, 2.5 + r.next() * 2, 2 + r.next() * 1.6, TREE) { _, j -> .2 + j * .3 + r.next() * .2 }; x += 5 + r.next() * 9 } }
}

internal fun Brush.house(k: Look, x: Double, y: Double, wide: Double) {
    if (k.homes != Homes.PLAIN && (k.abroad || r.next() < .8)) return when (k.homes) { Homes.TILED -> tiledHouse(x, y, wide); Homes.BALCONIES -> balconyHouse(x, y, wide); Homes.STILTS -> stiltHouse(x, y, wide); Homes.PORCH -> porchHouse(x, y, wide); Homes.EAVES -> eavesHouse(x, y, wide)
        Homes.CANAL -> canalHouse(x, y, wide * 1.2); Homes.TIMBERED -> timberedHouse(x, y, wide); Homes.SHUTTERS -> shutterHouse(x, y, wide); Homes.CUBES -> cubeHouse(x, y, wide); Homes.PAINTED -> paintedHouse(x, y, wide); Homes.MUD -> mudHouse(x, y, wide, k.coast)
        Homes.BOARDS -> boardHouse(x, y, wide); Homes.BRICK -> brickHouse(x, y, wide); Homes.PLAIN -> Unit }
    val h = wide * (.42 + r.next() * .16) + if (k.size >= 1 && r.next() < .4) 6.0 else 0.0; val wall = .74 + r.next() * .24
    box(x - wide / 2, y, wide, h, LANDMARK, if (k.sand) GOLD else 0.0) { a, _ -> if (a > x + wide * .24) wall * .6 else wall }
    var j = 2.4; while (j < h - 2) { var i = x - wide / 2 + 1.8; while (i < x + wide / 2 - 2) { box(i, y + j, 1.7, 2.4, if (r.next() < .72) WINDOW else ROOF, .2); i += 4.2 }; j += 5.6 }
    if (k.flatRoofs) { box(x - wide / 2 - .6, y + h, wide + 1.2, 1.4, LANDMARK, 1.0, GOLD); if (r.next() < .4) box(x - wide * .2, y + h, wide * .34, 3.6, LANDMARK, .7, GOLD); return }
    val v = r.next(); val hue = if (k.tinRoofs) (if (v < .36) RED else if (v < .66) GREEN else if (v < .78) GOLD else 0.0) else if (k.trees == Trees.CYPRESS || v < .4) RED else 0.0
    val up = wide * (if (k.trees == Trees.PINE || k.trees == Trees.NONE) .5 else .3)
    poly(x - wide / 2 - 1.3 at y + h - .4, x + wide / 2 + 1.3 at y + h - .4, x + wide * .3 at y + h + up, x - wide * .3 at y + h + up, m = if (hue == 0.0) ROOF else LANDMARK, n = hue) { a, c -> (if ((c * u).toInt() % 3 == 0) .42 else .68) - if (a > x + wide * .2) .2 else 0.0 }
}

/** Houses climbing the slope behind the shore. */
private fun Brush.hillTown(k: Look, s: Double) {
    val n = (if (k.size == 1) 12 else 22) * (if (wide) 2 else 1); val high = (if (k.size == 1) 24 else 40) * s
    for (row in 3 downTo 0) repeat(n / 3) { val x = left + (right - left) * (it + r.next()) / (n / 3); val y = high * row / 3.0 * (.7 + .5 * noise.n1(x * .025 + 60)) + 3
        house(k, x, y, 10 + r.next() * 6); if (r.next() < .7) tree(x + 8 + r.next() * 5, y - 2, 7 + r.next() * 5) }
}

/** How high a landmark reaches, in landmark units. */
private val Piece.tall get() = when (this) { Piece.PRAYER_HALL -> 47.0; Piece.STEP_POOL -> 61.0; Piece.FORT -> 62.0; Piece.TIMBER_TOWER, Piece.STUPA -> 64.0; Piece.ONION_DOMES -> 67.0; Piece.CHURCH -> 83.0
    Piece.BARN -> 45.0; Piece.WINDPUMP -> 70.0; Piece.TORII -> 47.0; Piece.KEEP, Piece.CASTLE, Piece.TILED_PORTAL -> 62.0; Piece.GATE_TOWER, Piece.GOLDEN_ROOFS, Piece.SPLIT_GATE -> 59.0; Piece.CAPITOL, Piece.STAVE_CHURCH -> 65.0
    Piece.BLUE_DOMES -> 42.0; Piece.TWIN_TOWERS, Piece.MUD_MOSQUE -> 56.0; Piece.STEP_PYRAMID -> 51.0; Piece.BAOBABS -> 48.0; else -> 77.0 }

private fun Brush.piece(p: Piece, x: Double, s: Double) = when (p) {
    Piece.TEMPLE_TOWER -> templeTower(x); Piece.TEMPLE -> temple(x); Piece.MOSQUE -> mosque(x); Piece.CHURCH -> church(x); Piece.ONION_DOMES -> onions(x); Piece.STUPA -> stupa(x)
    Piece.PAGODA -> pagoda(x); Piece.FORT -> fort(x); Piece.WINDMILL -> windmill(x); Piece.LIGHTHOUSE -> lighthouse(x); Piece.WATCHTOWER -> watchtower(x); Piece.PYLONS -> pylons(x, s)
    Piece.TURBINES -> turbines(x, s); Piece.WATER_TOWER -> waterTower(x); Piece.CRANES -> cranes(x); Piece.CABLE_CAR -> cableCar(s); Piece.BRIDGE -> bridge(x, s)
    Piece.GURDWARA -> gurdwara(x); Piece.BENT_ROOFS -> bentRoofs(x); Piece.RIBBED_TOWER -> ribbedTower(x); Piece.PRAYER_HALL -> prayerHall(x); Piece.STEP_POOL -> stepPool(x); Piece.TIMBER_TOWER -> timberTower(x)
    Piece.CAPITOL -> capitol(x); Piece.BARN -> barn(x); Piece.WINDPUMP -> windpump(x); Piece.TORII -> torii(x); Piece.KEEP -> keep(x); Piece.GATE_TOWER -> gateTower(x); Piece.CAMPANILE -> campanile(x); Piece.CASTLE -> castle(x)
    Piece.BLUE_DOMES -> blueDomes(x); Piece.TWIN_TOWERS -> twinTowers(x); Piece.STEP_PYRAMID -> stepPyramid(x); Piece.SQUARE_MINARET -> squareMinaret(x); Piece.TILED_PORTAL -> tiledPortal(x); Piece.STAVE_CHURCH -> staveChurch(x)
    Piece.GOLDEN_ROOFS -> goldenRoofs(x); Piece.SPLIT_GATE -> splitGate(x); Piece.MUD_MOSQUE -> mudMosque(x); Piece.CLOCK_TOWER -> clockTower(x); Piece.BAOBABS -> baobabs(x)
}

/** South Indian gateway: stepped tiers crowded with painted figures. */
private fun Brush.templeTower(x: Double) {
    val hues = doubleArrayOf(PINK, GOLD, GREEN, GOLD, RED, GOLD, GREEN)
    box(x - 34, 0, 68, 9, LANDMARK, .86, GOLD); for (i in -32 until 33 step 6) box(x + i, 0, 1.6, 9, ROOF, .1)
    box(x - 19.0, 0.0, 38.0, 15.0, LANDMARK, GOLD) { a, _ -> if (a > x + 12) .55 else .9 }; box(x - 4, 0, 8, 12, ROOF, 0.0)
    for (i in 0 until 7) {
        val y = 15 + i * 7.4; val half = 17.5 - i * 1.75; val hue = hues[i]
        poly(x - half at y, x + half at y, x + half - 1.4 at y + 7.4, x - half + 1.4 at y + 7.4, m = LANDMARK, n = hue) { a, c -> (if (floor((a - x + 60) / 2.6).toInt() % 2 == 0) .92 else .5) - (if (c > y + 6) -.1 else 0.0) - if (a > x + half * .55) .25 else 0.0 }
        box(x - half - .8, y + 6.6, half * 2 + 1.6, 1, LANDMARK, 1.0, GOLD); if (i < 6) box(x - 1.3, y + 1.4, 2.6, 4, WINDOW, 1.0)
    }
    disc(x, 67.0, 6.4, 6.6, LANDMARK, GOLD, true) { a, _ -> .95 - max(0.0, a) * .5 }
    for (i in -2..2) line(x + i * 2.4, 72, x + i * 2.4, 76, LANDMARK, 1.0, GOLD)
}

/** North Indian temple: a curved spire over a pillared hall. */
private fun Brush.temple(x: Double) {
    box(x - 27, 0, 46, 4, LANDMARK, .6); box(x - 24.0, 4.0, 24.0, 12.0, LANDMARK) { a, _ -> if (stripe(a + 90, .28)) .95 else .45 }
    box(x - 26, 16, 28, 2.4, LANDMARK, 1.0); disc(x - 12, 18, 10.0, 8.0, LANDMARK, .84, 0.0, true); line(x - 12, 26, x - 12, 29, LANDMARK, 1.0, GOLD)
    box(x - 3.0, 4.0, 21.0, 14.0, LANDMARK) { a, _ -> if (a > x + 12) .58 else .95 }; box(x + 4, 4, 6, 9, ROOF, 0.0)
    val c = x + 7.5
    for (j in 0 until rnd(38 * u)) { val q = j / u / 38; val half = 10.2 * (1 - q.pow(2.3)) + 1.6; var a = -half
        while (a <= half) { at(c + a, 18 + j / u, LANDMARK, (if (abs(a) % 4.2 < 1) .55 else .95) - (if (a > half * .4) .28 else 0.0) - if ((j / u) % 5 < .9) .22 else 0.0); a += 1 / u } }
    disc(c, 57, 3.6, 1.8, LANDMARK, 1.0, GOLD); line(c, 58, c, 72, LANDMARK, .9, GOLD); poly(c at 71, c at 65, c + 9 at 67, m = LANDMARK, t = .8, n = RED)
}

private fun Brush.mosque(x: Double) {
    box(x - 24.0, 0.0, 48.0, 15.0, LANDMARK) { a, _ -> if (a > x + 15) .62 else .94 }
    for (i in -20..20 step 8) { box(x + i - 1.8, 0, 3.6, 7, WINDOW, 1.0); disc(x + i, 7, 1.8, 2.4, WINDOW, 1.0, 0.0, true) }
    box(x - 25, 14, 50, 1.8, LANDMARK, 1.0); box(x - 13, 16, 26, 5, LANDMARK, .8)
    disc(x, 21.0, 13.0, 14.5, LANDMARK, GREEN, true) { a, b -> .95 - max(0.0, a + .1) * .55 - if (abs(b) < .08) .3 else 0.0 }
    line(x, 35, x, 42, LANDMARK, 1.0, GOLD); for (q in SIDES) disc(x + q * 18, 16.0, 4.6, 5.4, LANDMARK, GREEN, true) { a, _ -> .85 - max(0.0, a) * .4 }
    for (q in SIDES) { val m = x + q * 29
        box(m - 2.2, 0.0, 4.4, 58.0, LANDMARK) { a, _ -> if (a > m + .8) .6 else .98 }
        for (y in intArrayOf(28, 46)) box(m - 3.6, y, 7.2, 1.8, LANDMARK, .5); poly(m - 2.8 at 58, m + 2.8 at 58, m + .3 at 68, m - .3 at 68, m = LANDMARK, t = .7, n = GREEN); line(m, 67, m, 71, LANDMARK, 1.0, GOLD) }
}

private fun Brush.church(x: Double) {
    val roof = doubleArrayOf(RED, RED, GREEN, 0.0)[(r.next() * 4).toInt()]; val high = 34.0 + r.next() * 12; val tip = high + 12 + r.next() * 18; val wall = if (r.next() < .35) GOLD else 0.0; val lift = high - 40
    box(x - 6.0, 0.0, 34.0, 16.0, LANDMARK, wall) { a, _ -> if (a > x + 20) .66 else .88 }
    poly(x - 7 at 15.5, x + 29 at 15.5, x + 26 at 28, x - 4 at 28, m = LANDMARK, n = roof) { _, c -> if ((c * u).toInt() % 3 == 0) .4 else .62 }
    for (i in 10..24 step 5) { box(x + i, 4, 2, 6, WINDOW, 1.0); disc(x + i + .8, 10, 1.1, 1.6, WINDOW, 1.0, 0.0, true) }
    box(x - 10.0, 0.0, 15.0, high, LANDMARK, wall) { a, _ -> if (a > x + 1) .62 else .98 }; box(x - 5, 0, 5, 8, ROOF, .1); disc(x - 2.6, 8, 2.5, 3.0, ROOF, .1, 0.0, true)
    disc(x - 2.5, 20, 2.8, 2.8, WINDOW, 1.0); box(x - 6, 29 + lift, 2.4, 6, ROOF, 0.0); box(x - 1, 29 + lift, 2.4, 6, ROOF, 0.0); box(x - 11, high - 1, 17, 1.6, LANDMARK, 1.0)
    poly(x - 10.5 at high, x + 5.5 at high, x - 2.2 at tip, x - 2.8 at tip, m = LANDMARK, n = roof) { a, _ -> if (a > x - 1) .4 else .66 }
    line(x - 2.5, tip, x - 2.5, tip + 7, LANDMARK, 1.0, GOLD); line(x - 4.5, tip + 4.5, x - .5, tip + 4.5, LANDMARK, 1.0, GOLD)
}

private fun Brush.onions(x: Double) {
    box(x - 21.0, 0.0, 42.0, 24.0, LANDMARK) { a, _ -> if (a > x + 13) .62 else .96 }
    for (i in -17..15 step 8) { box(x + i, 5, 2.4, 10, WINDOW, 1.0); disc(x + i + 1, 15, 1.4, 2.0, WINDOW, 1.0, 0.0, true) }
    box(x - 22, 23, 44, 1.8, LANDMARK, .5)
    fun dome(c: Double, y: Double, q: Double, high: Double, hue: Double) {
        box(c - q * .62, y, q * 1.24, high, LANDMARK) { a, _ -> if (a > c + q * .2) .6 else .95 }; box(c - .8, y + high * .3, 1.6, high * .45, WINDOW, 1.0)
        val b = y + high + q * .72; disc(c, b, q, q * .92, LANDMARK, hue) { a, d -> .92 - max(0.0, a + .1) * .55 - if (stripe(a * 6 + d * 3 + 20, .5)) .16 else 0.0 }
        poly(c - q * .55 at b + q * .6, c + q * .55 at b + q * .6, c + .2 at b + q * 1.75, c - .2 at b + q * 1.75, m = LANDMARK, t = .8, n = hue); line(c, b + q * 1.7, c, b + q * 1.7 + 6, LANDMARK, 1.0, GOLD); line(c - 1.6, b + q * 1.7 + 4, c + 1.6, b + q * 1.7 + 4, LANDMARK, 1.0, GOLD)
    }
    for (q in SIDES) dome(x + q * 14, 24.0, 5.2, 7.0, GREEN); dome(x, 24.0, 8.4, 15.0, GOLD)
}

/** White dome, gilded spire and strings of prayer flags. */
private fun Brush.stupa(x: Double) {
    for (i in 0..2) box(x - 25.0 + i * 3, i * 4.0, 50.0 - i * 6, 4.2, LANDMARK) { a, _ -> (if (a > x + 13) .6 else .95) - i * .03 }
    for (i in 0..2) box(x - 25 + i * 3, i * 4 + 3.4, 50 - i * 6, .9, LANDMARK, .45)
    disc(x, 12.0, 17.0, 17.0, LANDMARK, half = true) { a, b -> .99 - max(0.0, a + .05) * .55 - if (b in 0.16..0.24) .3 else 0.0 }
    box(x - 5.0, 28.0, 10.0, 7.0, LANDMARK, GOLD) { a, _ -> if (a > x + 2) .6 else .95 }; for (q in SIDES) box(x + q * 2.2 - .7, 31, 1.6, 1.4, ROOF, 0.0)
    for (i in 0 until 9) box(x - 4.4 + i * .45, 35 + i * 2.3, 8.8 - i * .9, 1.6, LANDMARK, if (i % 2 == 0) 1.0 else .7, GOLD); box(x - 3, 56, 6, 1.4, LANDMARK, 1.0, GOLD); line(x, 57, x, 64, LANDMARK, 1.0, GOLD)
    val hue = doubleArrayOf(GREEN, 0.0, RED, GOLD, PINK)
    for (q in SIDES) for (i in 0..44) { val e = i / 44.0; val a = x + q * e * 46; val y = 60 - 56 * e - sin(e * 3.14) * 9; at(a, y, WIRE, .5); if (i % 3 != 0) for (j in 1..3) at(a, y - j, LANDMARK, .9, hue[i / 3 % 5]) }
}

private fun Brush.pagoda(x: Double) {
    box(x - 17, 0, 34, 4, LANDMARK, .6)
    for (i in 0 until 5) {
        val y = 4 + i * 11.4; val q = 14.5 - i * 1.7
        box(x - q * .62, y, q * 1.24, 8.0, LANDMARK, RED) { a, _ -> if (a > x + 2) .5 else .8 }
        var a = -q * .5; while (a < q * .5) { box(x + a, y + 2, 1.4, 3.6, WINDOW, 1.0); a += 3.6 }
        poly(x - q - 4.5 at y + 8.6, x - q - 2 at y + 7, x + q + 2 at y + 7, x + q + 4.5 at y + 8.6, x + q * .56 at y + 11.6, x - q * .56 at y + 11.6, m = ROOF) { _, c -> if (c > y + 10.4) .92 else .12 }
    }
    line(x, 60, x, 74, LANDMARK, 1.0, GOLD); for (y in 63..70 step 2) box(x - 1.6, y, 3.4, .9, LANDMARK, .9, GOLD)
}

/** A desert fort: round bastions and battlements on a rock. */
private fun Brush.fort(x: Double) {
    for (i in -58..58) { val e = 17 * (1 - (i / 58.0).pow(4)) + noise.n1(i * .3 + 9) * 3; var j = 0; while (j < e * u) { var z = 0; while (z < max(1.0, u)) { at(x + i + z, j / u, MOUNTAIN, (.12 + noise.n1(i * .25 + j * .05) * .28), if (i > 20) .5 else -.3); z++ }; j++ } }
    fun bastion(c: Double, y: Double, q: Double, high: Double) {
        poly(c - q * 1.16 at y, c + q * 1.16 at y, c + q at y + high, c - q at y + high, m = LANDMARK, n = GOLD) { a, b -> (if (a > c + q * .35) .48 else if (a < c - q * .6) .74 else .92) - if ((b * u).toInt() % 7 == 0) .12 else 0.0 }
        var a = c - q - .6; while (a < c + q) { box(a, y + high, 1.6, 2.4, LANDMARK, .9, GOLD); a += 3.0 }
    }
    box(x - 46.0, 14.0, 92.0, 17.0, LANDMARK, GOLD) { a, b -> (if (a > x + 24) .58 else .84) - if ((b * u).toInt() % 6 == 0) .12 else 0.0 }
    var a = x - 46; while (a < x + 46) { box(a, 31, 1.7, 2.2, LANDMARK, .88, GOLD); a += 3.4 }
    for (c in doubleArrayOf(-44.0, -22.0, 22.0, 44.0)) bastion(x + c, 13.0, 6.4, 22.0)
    box(x - 13.0, 31.0, 28.0, 15.0, LANDMARK, GOLD) { q, _ -> if (q > x + 7) .56 else .95 }; for (i in -10..10 step 5) box(x + i, 35, 2, 5, WINDOW, 1.0)
    for (c in doubleArrayOf(-11.0, 13.0)) { box(x + c - 3, 46, 6, 4, LANDMARK, .7, GOLD); disc(x + c, 50, 4.0, 4.4, LANDMARK, .95, GOLD, true) }; line(x + 1, 46, x + 1, 62, WIRE, .6); poly(x + 1 at 62, x + 1 at 56, x + 10 at 58, m = LANDMARK, t = .8, n = RED)
}

private fun Brush.windmill(x: Double) {
    box(x - 13, 0, 26, 7, LANDMARK, .5, RED); poly(x - 11 at 6, x + 11 at 6, x + 6 at 40, x - 6 at 40, m = LANDMARK, n = GOLD) { a, c -> (if (a > x + 3) .42 else .72) - if ((c * u).toInt() % 4 == 0) .14 else 0.0 }
    box(x - 13, 15, 26, 1.8, LANDMARK, 1.0); for (y in intArrayOf(9, 21, 30)) box(x - 1.4, y, 2.8, 3.6, WINDOW, 1.0); disc(x, 40, 6.6, 6.0, ROOF, .3, 0.0, true)
    for (i in 0 until 4) { val a = .5 + i * 1.5708; val dx = cos(a); val dy = sin(a); line(x, 43, x + dx * 31, 43 + dy * 31, LANDMARK, .3)
        var q = 7.0; while (q < 31) { for (e in 0..5) if (e == 5 || q.toInt() % 4 == 0 || e == 0) at(x + dx * q - dy * e, 43 + dy * q + dx * e, LANDMARK, .98); q += .7 / u } }
    disc(x, 43, 1.6, 1.6, LANDMARK, .9, RED)
}

private fun Brush.lighthouse(x: Double) {
    for (i in -22..22) { val e = 9 * (1 - (i / 22.0).pow(2)) + noise.n1(i * .4) * 3; var j = 0; while (j < e * u) { var z = 0; while (z < max(1.0, u)) { at(x + i + z, j / u, SHORE, .1 + noise.n1(i * .5 + j * .3) * .5); z++ }; j++ } }
    for (i in 0 until 5) { val y = 8 + i * 10.0; val q = 6.6 - i * .62; poly(x - q at y, x + q at y, x + q - .62 at y + 10, x - q + .62 at y + 10, m = LANDMARK, n = if (i % 2 == 0) 0.0 else RED) { a, _ -> (if (a > x + 1.6) .56 else .95) - if (i % 2 == 1) .15 else 0.0 } }
    box(x - 5.6, 57, 11.2, 1.8, LANDMARK, .4); box(x - 3, 58.6, 6, 6, WINDOW, 1.0); line(x, 58.6, x, 64, ROOF, 0.0); poly(x - 4.2 at 64.4, x + 4.2 at 64.4, x + .4 at 70, x - .4 at 70, m = LANDMARK, t = .7, n = RED); line(x, 69, x, 73, LANDMARK, .9)
    box(x + 8, 6, 14, 7, LANDMARK, .92); poly(x + 7 at 13, x + 23 at 13, x + 20 at 18, x + 10 at 18, m = LANDMARK, t = .62, n = RED); box(x + 12, 7.6, 2.4, 3, WINDOW, 1.0)
}

/** A wooden lookout on legs. */
private fun Brush.watchtower(x: Double) {
    val y = 12.0; for (q in SIDES) { line(x + q * 11, y - 8, x + q * 6, y + 44, LANDMARK, if (q < 0) .75 else .4, GOLD, 2) }
    for (i in 0 until 4) { val a = 10.4 - i * 1.15; val b = a - 1.15; val c = y + i * 11; line(x - a, c, x + b, c + 11, LANDMARK, .5, GOLD); line(x + a, c, x - b, c + 11, LANDMARK, .5, GOLD); line(x - b, c + 11, x + b, c + 11, LANDMARK, .85, GOLD) }
    box(x - 10, y + 43, 20, 2, LANDMARK, .95, GOLD); for (i in -9..9 step 3) line(x + i, y + 45, x + i, y + 49, LANDMARK, .6, GOLD); line(x - 10, y + 49, x + 10, y + 49, LANDMARK, .95, GOLD)
    box(x - 7.0, y + 45, 14.0, 12.0, LANDMARK, GOLD) { a, _ -> if (a > x + 3) .4 else .68 }; box(x - 5, y + 49, 4, 5, WINDOW, 1.0); box(x + 1, y + 49, 4, 5, WINDOW, 1.0)
    poly(x - 12 at y + 56, x + 12 at y + 56, x + 1.5 at y + 65, x - 1.5 at y + 65, m = LANDMARK, n = RED) { a, _ -> if (a > x + 1) .35 else .6 }
}

/** Power lines marching away into the distance. */
private fun Brush.pylons(x: Double, s: Double) {
    val way = if (x > 0) -1 else 1; var last: Triple<Double, Double, Double>? = null
    for (i in 0 until 4) {
        val q = .72.pow(i); val c = x + way * (1 - q) * 210; val high = 86 * s * q; val foot = 7.0 + i * 5; val t = .12 + i * .09
        for (e in SIDES) { line(c + e * 8 * q, foot, c + e * 2.4 * q, foot + high * .62, BUILDING, t); line(c + e * 2.4 * q, foot + high * .62, c, foot + high, BUILDING, t) }
        var j = 0.0; while (j < .6) { val a = 8 - j * 9.2; val b = a - 1.1; line(c - a * q, foot + high * j, c + b * q, foot + high * (j + .12), BUILDING, t); line(c + a * q, foot + high * j, c - b * q, foot + high * (j + .12), BUILDING, t); j += .12 }
        for ((y, half) in listOf(.66 to 13.0, .8 to 10.0)) { line(c - half * q, foot + high * y, c + half * q, foot + high * y, BUILDING, t); line(c - half * q, foot + high * y, c, foot + high * (y + .07), BUILDING, t); line(c + half * q, foot + high * y, c, foot + high * (y + .07), BUILDING, t) }
        at(c, foot + high + 1, LANDMARK, .9, RED)
        last?.let { (px, pf, pq) -> val ph = 86 * s * pq; for ((y, half) in listOf(.65 to 13.0, .65 to -13.0, .79 to 10.0, .79 to -10.0)) for (n in 0..90) { val e = n / 90.0; at(px + half * pq + (c + half * q - px - half * pq) * e, pf + ph * y + (foot + high * y - pf - ph * y) * e - sin(e * 3.1416) * 7 * q, BUILDING, .2) } }
        last = Triple(c, foot, q)
    }
}

private fun Brush.turbines(x: Double, s: Double) {
    for ((i, d) in listOf(0.0, 34.0, -30.0).withIndex()) {
        val q = (if (i == 0) 1.0 else if (i == 1) .72 else .58) * s; val c = x + d; val y = 12.0; val high = 62 * q; val turn = r.next() * 2
        poly(c - 1.5 * q at y, c + 1.5 * q at y, c + .7 at y + high, c - .7 at y + high, m = LANDMARK, t = .9)
        for (b in 0 until 3) { val a = turn + b * 2.0944; line(c, y + high, c + cos(a) * 29 * q, y + high + sin(a) * 29 * q, LANDMARK, 1.0); line(c - sin(a), y + high + cos(a), c + cos(a) * 17 * q, y + high + sin(a) * 17 * q, LANDMARK, .8) }
        disc(c, y + high, 1.8 * q, 1.8 * q, LANDMARK, .6)
    }
}

private fun Brush.waterTower(x: Double) {
    for (a in doubleArrayOf(-9.0, -3.0, 3.0, 9.0)) line(x + a, 2, x + a * .8, 40, LANDMARK, if (a < 0) .75 else .45); for (y in intArrayOf(14, 27)) line(x - 8.6, y, x + 8.6, y, LANDMARK, .6)
    line(x - 8.5, 14, x + 8, 27, LANDMARK, .5); line(x + 8.5, 14, x - 8, 27, LANDMARK, .5); box(x - 1, 2, 2, 38, LANDMARK, .6)
    box(x - 11.0, 40.0, 22.0, 15.0, LANDMARK, RED) { a, _ -> (if (a > x + 4) .45 else .8) - if (stripe(a + 60, .33)) .1 else 0.0 }; box(x - 12.4, 40, 24.8, 1.6, LANDMARK, .95)
    poly(x - 12.4 at 55, x + 12.4 at 55, x + .8 at 65, x - .8 at 65, m = LANDMARK, n = RED) { a, _ -> if (a > x + 1) .4 else .66 }
}

/** Harbour cranes with a few stacked containers. */
private fun Brush.cranes(x: Double) {
    for ((i, d) in listOf(0.0, 32.0).withIndex()) {
        val c = x + d - 10; val q = if (i == 0) 1.0 else .82; val hue = if (i == 0) RED else GOLD
        for (a in doubleArrayOf(-8.0, 8.0)) line(c + a * q, 3, c + a * q * .8, 46 * q, LANDMARK, if (a < 0) .85 else .5, hue, 2); line(c - 7.4 * q, 22 * q, c + 7.4 * q, 22 * q, LANDMARK, .8, hue, 1); line(c - 7.8 * q, 4, c + 7 * q, 22 * q, LANDMARK, .6, hue)
        box(c - 34 * q, 46 * q, 56 * q, 2.4, LANDMARK, .9, hue); line(c - 5 * q, 48 * q, c, 66 * q, LANDMARK, .8, hue, 2); line(c, 66 * q, c - 32 * q, 48 * q, WIRE, .4); line(c, 66 * q, c + 20 * q, 48 * q, WIRE, .4)
        box(c + 2, 48 * q, 7, 4, LANDMARK, .6, hue); line(c - 22 * q, 46 * q, c - 22 * q, 24 * q, WIRE, .4); box(c - 26 * q, 21 * q, 8, 3.4, LANDMARK, .75, GREEN)
    }
    for (i in 0 until 9) { val a = x - 38 + i % 5 * 9.4; box(a, 3 + i / 5 * 4.2, 8.8, 3.8, LANDMARK, .6 + r.next() * .3, doubleArrayOf(RED, GREEN, GOLD, 0.0)[(r.next() * 4).toInt()]) }
}

private fun Brush.cableCar(s: Double) {
    val a = left; val b = right; fun y(x: Double) = (26 + 62 * (x - a) / (b - a)) * s - sin(((x - a) / (b - a) * 3) % 1 * 3.1416) * 6
    var x = a; while (x < b) { at(x, y(x), BUILDING, .1); x += .6 / u }
    for (q in doubleArrayOf(1 / 3.0, 2 / 3.0)) { val c = a + (b - a) * q; line(c, 0, c, y(c) + 4, BUILDING, .3, 0.0, 2); line(c - 4, y(c), c + 4, y(c), BUILDING, .2) }
    for (q in doubleArrayOf(.16, .52, .84)) { val c = a + (b - a) * q; val t = y(c); line(c, t - 4, c, t, BUILDING, .1); box(c - 5, t - 11, 10, 7, LANDMARK, .85, if (q == .52) GOLD else RED); box(c - 3.6, t - 8, 7.2, 2.6, WINDOW, 1.0) }
}

private fun Brush.bridge(x0: Double, s: Double) {
    val deck = 11.0; val high = 52 * s; val half = if (roomy) 70.0 else 44.0; val c = x0
    for (q in SIDES) { val x = c + q * half; box(x - 2.4, 0, 1.8, high, LANDMARK, .85, RED); box(x + .8, 0, 1.8, high, LANDMARK, .5, RED); for (y in intArrayOf(24, 38)) box(x - 2.4, y * s, 5, 2, LANDMARK, .8, RED) }
    var x = left; while (x < right) { val d = abs(x - c); val e = if (d < half) (d / half).pow(2) else (1 - (d - half) / (half * .9)).coerceIn(0.0, 1.0).pow(1.5); val y = deck + 3 + (high - deck - 3) * e; at(x, y, LANDMARK, .8, RED); if (rnd(x * u) % 7 == 0 && y > deck + 4) line(x, deck, x, y, WIRE, .45); x += .6 / u }
    box(left, deck - 1.6, right - left, 2.6, LANDMARK, RED) { _, y -> if (y > deck - .2) .85 else .35 }
}
