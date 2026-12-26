package com.biplov.skymere

import com.biplov.skymere.art.*
import com.biplov.skymere.scene.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The original component's square picture, for checking the port against it. */
internal val CARD = SceneLayout(1, 276, 284, false, 1.0, 142, 210, 23, 253, 266, 19, 13, 258, 16, 1.0, 116, 158, 92, 50)

/** Real places with the facts the services gave for 2025, and what the look should follow from. */
internal class Real(val name: String, val region: String, val country: String, val people: Int, val facts: Facts)
internal val REAL = listOf(
    Real("Shillong", "Meghalaya", "India", 143229, Facts(1513, 1750, 0, 1501, 12, 21)), Real("Guwahati", "Assam", "India", 899094, Facts(59, 448, 0, 2646, 18, 29)),
    Real("Pune", "Maharashtra", "India", 2935744, Facts(562, 810, 0, 1242, 22, 31)), Real("Chennai", "Tamil Nadu", "India", 4328063, Facts(9, 60, 6, 1400, 25, 32)),
    Real("Jaisalmer", "Rajasthan", "India", 58286, Facts(242, 285, 0, 230, 16, 34)), Real("Leh", "Ladakh", "India", 28639, Facts(3467, 5465, 0, 353, -10, 18)),
    Real("Panaji", "Goa", "India", 65586, Facts(6, 83, 8, 3525, 26, 30)), Real("Varanasi", "Uttar Pradesh", "India", 1164404, Facts(80, 90, 0, 1050, 16, 33)),
    Real("Dubai", "Dubai", "United Arab Emirates", 3478300, Facts(0, 92, 7, 37, 20, 36)), Real("Reykjavik", "Capital Region", "Iceland", 118918, Facts(40, 365, 6, 1585, -1, 12)),
    Real("Amsterdam", "North Holland", "Netherlands", 741636, Facts(11, 11, 15, 778, 4, 19)), Real("Zermatt", "Valais", "Switzerland", 5643, Facts(1608, 3953, 0, 947, -4, 12)),
    Real("Nairobi", "Nairobi", "Kenya", 4397073, Facts(1667, 2328, 0, 769, 17, 22)), Real("Denver", "Colorado", "United States", 715522, Facts(1612, 2334, 0, 430, -6, 25)),
    Real("Tromso", "Troms", "Norway", 38980, Facts(9, 560, 4, 1582, -6, 15)), Real("Siena", "Tuscany", "Italy", 53062, Facts(320, 500, 0, 850, 6, 26)),
    Real("Yakutsk", "Sakha", "Russia", 235600, Facts(100, 220, 0, 260, -38, 20)), Real("Kyoto", "Kyoto", "Japan", 1459640, Facts(50, 850, 0, 1500, 5, 29)),
    Real("Omaha", "Nebraska", "United States", 486051, Facts(320, 390, 0, 780, -4, 26)), Real("Chiang Mai", "Chiang Mai", "Thailand", 200952, Facts(310, 1500, 0, 1150, 21, 29)),
    Real("Marrakesh", "Marrakesh-Safi", "Morocco", 839296, Facts(460, 700, 0, 210, 12, 30)), Real("Bergen", "Vestland", "Norway", 213585, Facts(12, 640, 5, 2600, 2, 16)),
    Real("Lyon", "Auvergne-Rhone-Alpes", "France", 522969, Facts(170, 330, 0, 830, 4, 23)), Real("Maun", "North West", "Botswana", 55784, Facts(940, 950, 0, 450, 17, 28)),
    Real("Amritsar", "Punjab", "India", 1132383, Facts(234, 245, 0, 1161, 12, 32)), Real("Kolkata", "West Bengal", "India", 4631392, Facts(11, 11, 2, 1858, 21, 31)),
    Real("Puri", "Odisha", "India", 200564, Facts(8, 9, 10, 1477, 21, 30)), Real("Jorhat", "Assam", "India", 153889, Facts(91, 139, 0, 3491, 17, 29)),
    Real("Ahmedabad", "Gujarat", "India", 5570585, Facts(53, 82, 0, 946, 22, 34)), Real("Bhuj", "Gujarat", "India", 188236, Facts(105, 245, 0, 548, 19, 31)),
    Real("Shimla", "Himachal Pradesh", "India", 169578, Facts(2132, 2252, 0, 1430, 5, 19)), Real("Udaipur", "Rajasthan", "India", 451100, Facts(585, 878, 0, 941, 18, 33)),
    Real("Imphal", "Manipur", "India", 268243, Facts(780, 1297, 0, 1272, 14, 25)), Real("Kakinada", "Andhra Pradesh", "India", 443028, Facts(6, 47, 5, 1245, 23, 30)),
    Real("Patna", "Bihar", "India", 1684222, Facts(55, 59, 0, 1030, 16, 31)), Real("Kochi", "Kerala", "India", 604696, Facts(7, 101, 11, 2951, 25, 28)))
internal val WORLD = listOf(
    Real("Denver", "Colorado", "United States", 715522, Facts(1612, 1800, 0, 430, 0, 24)),
    Real("Salina", "Kansas", "United States", 46889, Facts(373, 430, 0, 780, -1, 27)),
    Real("Melbourne", "Victoria", "Australia", 4917750, Facts(25, 140, 5, 620, 10, 21)),
    Real("Dubbo", "New South Wales", "Australia", 38943, Facts(265, 330, 0, 590, 9, 26)),
    Real("Himeji", "Hyogo", "Japan", 481493, Facts(15, 420, 1, 1300, 5, 28)),
    Real("Miyajima", "Hiroshima", "Japan", 12000, Facts(10, 480, 8, 1600, 5, 28)),
    Real("Xi'an", "Shaanxi", "China", 6501190, Facts(400, 640, 0, 560, 1, 27)),
    Real("Munich", "Bavaria", "Germany", 1260391, Facts(520, 640, 0, 950, 0, 19)),
    Real("Edinburgh", "Scotland", "United Kingdom", 464990, Facts(47, 260, 4, 700, 4, 15)),
    Real("Bergen", "Vestland", "Norway", 213585, Facts(12, 640, 5, 2600, 2, 16)),
    Real("Santorini", "South Aegean", "Greece", 15550, Facts(200, 400, 10, 370, 11, 25)),
    Real("Lisbon", "Lisbon", "Portugal", 517802, Facts(45, 210, 5, 770, 11, 23)),
    Real("Oaxaca", "Oaxaca", "Mexico", 262566, Facts(1555, 1980, 0, 730, 17, 22)),
    Real("Merida", "Yucatan", "Mexico", 777615, Facts(10, 20, 0, 1000, 23, 29)),
    Real("Cartagena", "Bolivar", "Colombia", 952024, Facts(3, 60, 8, 1050, 27, 29)),
    Real("Isfahan", "Isfahan", "Iran", 1547164, Facts(1570, 1900, 0, 320, 4, 29)),
    Real("Doha", "Doha", "Qatar", 1186023, Facts(10, 20, 6, 75, 18, 36)),
    Real("Ubud", "Bali", "Indonesia", 30000, Facts(200, 520, 0, 2100, 25, 27)),
    Real("Djenne", "Mopti", "Mali", 26267, Facts(270, 280, 0, 520, 24, 33)),
    Real("Quebec", "Quebec", "Canada", 528595, Facts(60, 220, 0, 1180, -12, 19)),
    Real("Ipoh", "Perak", "Malaysia", 657892, Facts(40, 300, 0, 2400, 26, 28)))

/** Saves the inputs of many frames, so they can be drawn with the app's own shaders on a computer. */
class FrameDump {
    @Test fun dump() {
        val out = File("build/frames").apply { deleteRecursively(); mkdirs() }; val index = ArrayList<String>()
        fun save(p: ScenePlace, hour: Double, l: SceneLayout, density: Float, group: String, seconds: Double = 9.0, veil: Float = 0f, rise: Float = 0f, grey: Boolean = false) {
            val m = SceneMotion(p, 12.0); m.still = true; m.veil = veil; m.rise = rise; m.grey = grey; m.drag(hour); m.step(.0); m.still = false
            repeat((seconds * 60 + .5).toInt()) { m.step(1 / 60.0) }
            val map = drawLand(l, p.seed, p.look); val f = Frame(l, map, p.seed, p.look); f.draw(m)
            val id = "$group-${p.seed}-$hour-${l.w}x${l.h}"
            File(out, "$id.bin").writeBytes(map.rgba + f.cells + ByteBuffer.allocate(f.clouds.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asFloatBuffer().put(f.clouds) }.array())
            val d = p.day; val hours = d.hours.joinToString { """{"temp":${it.temp},"condition":"${it.sky.name.lowercase().replace('_', '-')}","intensity":${it.strength}}""" }
            index += """{"id":"$id","name":"${p.name}","label":"${d.label(hour, false)}","w":${l.w},"h":${l.h},"cell":${l.cell},"density":$density,"horizon":${l.horizon},"lift":${f.lift},"grey":${if (grey) 1 else 0},"clouds":${f.cloudCount},"F":[${f.values.joinToString()}],"A":[${f.palette.a.floats.joinToString()}],"B":[${f.palette.b.floats.joinToString()}],"ink":[${(0..3).joinToString { f.palette.ink(it).toString() }}],
"nx":${l.nameX},"ny":${l.nameY},"bx":[${intArrayOf(0, 6, 12, 18).joinToString { (l.barX(it.toDouble()).toInt() - 3).toString() }}],"by":${l.barBase + 4},"hx":${l.barX(hour)},"ht":${l.barBase - if (l.wide) 27 else 32},"hour":$hour,"t":${m.worldTime},"rainT":${m.rainTime},"flash":${m.flash},"bolt":${m.sinceStrike < .4},"negative":${m.negative},"sunrise":${d.sunrise},"sunset":${d.sunset},"hours":[$hours]}"""
        }
        val lake = Sample.places[0]; val snow = ScenePlace("Snowy lake", 11, Sample.places[6].day); val storm = ScenePlace("Stormy lake", 11, Sample.places[4].day)
        for (h in listOf(2.0, 4.8, 5.6, 6.3, 7.0, 7.6, 9.0, 10.7, 12.0, 13.4, 14.0, 15.0, 16.3, 17.5, 19.0, 19.7, 21.0, 23.0)) save(lake, h, CARD, 1f, "card")
        for (h in listOf(9.0, 13.0, 17.0, 21.0)) save(snow, h, CARD, 1f, "cardsnow")
        fun layout(p: ScenePlace, w: Int, h: Int, density: Float, insets: Insets) = SceneLayout.of(w, h, density, insets, (p.name.length * 12.8 * density).toInt(), Digits.room(p.day))
        val phone = Insets(0, 132, 0, 63)
        fun tall(p: ScenePlace, h: Double, g: String) = save(p, h, layout(p, 1080, 2400, 2.625f, phone), 2.625f, g)
        for (h in listOf(2.0, 7.0)) for (k in 0..3) save(lake, h, CARD, 1f, "motion$k", 9.0 + k * .75) // four moments, to see what moves
        for (h in listOf(2.0, 5.6, 7.0, 9.0, 13.0, 14.3, 15.0, 17.7, 19.0, 20.3)) tall(lake, h, "lake"); for (h in listOf(0.0, 24.0)) for (p in listOf(lake, Sample.places[1])) tall(p, h, "midnight")
        for (h in listOf(13.0, 21.0)) Sample.places[1].let { save(it, h, layout(it, 1080, 2400, 2.625f, phone), 2.625f, "undermenu", veil = 1f) }
        tall(snow, 13.0, "lakesnow"); tall(storm, 15.0, "lakestorm")
        for (p in Sample.places.drop(1)) for (h in listOf(9.0, 13.0, 21.0)) tall(p, h, "city")
        for (p in Sample.places) for (h in listOf(9.0, 13.0, 18.0, 21.0)) save(p, h, SceneLayout.small(735, 268, 2.625f), 1f, "place")
        for (i in listOf(0, 1, 5, 9)) { val p = Sample.places[i]
            save(p, 17.3, layout(p, 2400, 1080, 2.625f, Insets(132, 63, 0, 63)), 2.625f, "wide")
            save(p, 13.0, layout(p, 2560, 1600, 2f, Insets(0, 48, 0, 48)), 2f, "tablet"); save(p, 9.0, layout(p, 1600, 2560, 2f, Insets(0, 48, 0, 48)), 2f, "tablet") }
        // A week of different weather over one city, without the temperature: pictures for design boards.
        listOf(Hour(32), Hour(31, Sky.PARTLY_CLOUDY), Hour(29, Sky.CLOUDY), Hour(27, Sky.RAIN), Hour(26, Sky.STORM), Hour(28, Sky.RAIN, .4), Hour(31, Sky.WIND)).forEachIndexed { i, h ->
            val p = ScenePlace("Mumbai $i", Sample.places[1].seed, Day(List(25) { h }, 7.1, 18.1))
            for (at in listOf(13.0, 21.0)) { save(p, at, layout(p, 1080, 2400, 2.625f, phone), 2.625f, "week$i", veil = 1f) }
        }
        val foggy = Day(List(24) { Hour(9, Sky.FOG) }, 6.5, 17.0)
        for (h in listOf(1.0, 5.0, 7.0, 12.0)) for (p in listOf(ScenePlace("Foggy lake", 11, foggy), ScenePlace("Shillong", 5000, foggy, look = Look.of(5000, REAL[0].country, REAL[0].region, REAL[0].people, REAL[0].facts)))) tall(p, h, "fog")
        REAL.forEachIndexed { i, q -> val look = Look.of(5000 + i * 7919, q.country, q.region, q.people, q.facts); println("${q.name}: $look")
            val d = Sample.places[if (q.facts.cold < -8) 6 else 1].day; val p = ScenePlace(q.name, 5000 + i * 7919, d, look = look)
            tall(p, 13.0, "region${i / 8}"); if (i % 3 == 0) tall(p, if (i % 2 == 0) 18.0 else 21.0, "regionlate")
            if (i % 4 == 1) save(p, 10.0, layout(p, 2400, 1080, 2.625f, Insets(132, 63, 0, 63)), 2.625f, "regionwide") }
        // The main scene and the strip over the open week, with the forecast that ScreenDump shows, so the two can be laid together.
        val f = com.biplov.skymere.data.Forecast(javaClass.getResource("/api/mumbai.json")!!.readText(), 0); val now = 1798097000000L; val mumbai = com.biplov.skymere.data.FAMOUS[0].place; val room = (0..6).maxOf { Digits.room(f.day(it)!!) }
        for ((n, w) in listOf("" to Triple(1080, 2400, 2.625f), "side" to Triple(2400, 1080, 2.625f), "tablet" to Triple(2560, 1600, 2f), "tall" to Triple(1600, 2560, 2f))) for (d in if (n == "") listOf(0, 2) else listOf(0)) for (rise in listOf(0f, .2f, 1f)) {
            val l = SceneLayout.of(w.first, w.second, w.third, Insets(), (110 * w.third).toInt(), room); if (rise != .2f || n == "") save(com.biplov.skymere.data.sceneOf(mumbai, f, now, d), 12.0, l, w.third, "open$n$d-${(rise * 10).toInt()}", rise = rise) }
        // Black and white at every kind of hour, in weather and over landmarks in colours of their own.
        for ((i, h) in listOf(0 to 2.0, 1 to 13.0, 2 to 7.0, 4 to 15.0, 5 to 18.0, 6 to 13.0, 8 to 21.0, 9 to 16.0)) Sample.places[i].let { save(it, h, layout(it, 1080, 2400, 2.625f, phone), 2.625f, "grey$i", grey = true) }
        // The words have to be readable in front of any sky.
        for ((i, k) in listOf(Sky.PARTLY_CLOUDY, Sky.CLOUDY, Sky.RAIN, Sky.STORM, Sky.SNOW, Sky.FOG, Sky.WIND, Sky.CLEAR).withIndex()) { val p = ScenePlace("Paris", 208, Day(List(25) { Hour(6, k) }, 8.0, 17.5)); save(p, 13.0, layout(p, 1080, 2400, 2.625f, phone), 2.625f, "words$i") }
        // The widest temperatures: three digits in Fahrenheit and a double-digit frost.
        for ((n, t) in listOf("hot" to 104, "frost" to -18)) { val day = Day(List(25) { Hour(t) }, 7.1, 18.1)
            for (rise in listOf(0f, 1f)) save(ScenePlace("Mumbai", Sample.places[1].seed, day), 12.0, SceneLayout.of(1080, 2400, 2.625f, Insets(), 289, Digits.room(day)), 2.625f, "$n-${(rise * 10).toInt()}", rise = rise) }
        File(out, "index.json").writeText(index.joinToString(",\n", "[", "]"))
    }
}
