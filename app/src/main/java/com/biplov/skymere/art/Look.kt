package com.biplov.skymere.art

import kotlin.math.abs

/**
 * What the land around a place is really like. Heights in metres, [rain] in millimetres a year, [cold] and [warm] the means of the coldest and warmest month.
 * [peak] is the highest of the points looked at within 30 km, [sea] how many of those 16 lie at sea level.
 */
data class Facts(val height: Int, val peak: Int, val sea: Int, val rain: Int, val cold: Int, val warm: Int) {
    companion object {
        /** A fair guess from the latitude, until the real facts are known. */
        fun guess(lat: Double): Facts { val a = abs(lat); return Facts(50, 120, 0, if (a in 18.0..32.0) 500 else 1000, (27 - maxOf(0.0, a - 12) * .72).toInt(), (29 - maxOf(0.0, a - 25) * .42).toInt()) }
    }
}

enum class Ground { FLAT, LOW_HILLS, HIGH_HILLS, SNOW_PEAKS, DUNES, MESAS }
enum class Trees { PALM, JUNGLE, BROAD, PINE, ACACIA, CYPRESS, NONE }
enum class Piece { TEMPLE_TOWER, TEMPLE, MOSQUE, CHURCH, ONION_DOMES, STUPA, PAGODA, FORT, WINDMILL, LIGHTHOUSE, WATCHTOWER, PYLONS, TURBINES, WATER_TOWER, CRANES, CABLE_CAR, BRIDGE, GURDWARA, BENT_ROOFS, RIBBED_TOWER, PRAYER_HALL, STEP_POOL, TIMBER_TOWER }
/** How people build: ordinary houses, red tiles over a veranda, carved balconies, or bamboo on stilts. */
enum class Homes { PLAIN, TILED, BALCONIES, STILTS }
/** What lies between the houses and the water, or on the slopes. */
enum class Field { NONE, STEPS, BLOSSOM, SALT, TERRACES, MANGROVES }
enum class Front { RAIL, LAMPS, GARDEN, PALMS, REEDS, WIRES, ROCKS, JETTY, FENCE }

/** How an ordinary place is drawn. The same place always gives the same look. [size] runs from 0, a few houses, to 3, a metropolis, and [steep] from 0 to 2. */
data class Look(val seed: Int, val ground: Ground, val trees: Trees, val green: Boolean, val sand: Boolean, val coast: Boolean, val size: Int, val flatRoofs: Boolean, val tinRoofs: Boolean,
                val tea: Boolean, val steep: Int, val main: Piece?, val second: Piece?, val front: Front,
                val homes: Homes = Homes.PLAIN, val field: Field = Field.NONE, /** The landmark stands on a rise. */ val raised: Boolean = false, /** A tongue of land reaches into the water from the left (-1) or the right (1). */ val spit: Int = 0) {
    companion object {
        /** Null means the lake with the cottage: a small place among cool, wooded mountains. */
        fun of(seed: Int, country: String, region: String, people: Int, f: Facts): Look? {
            val r = Rng(seed); fun <T> pick(vararg a: T) = a[(r.next() * a.size).toInt()]
            val rise = f.peak - f.height; val tropical = f.cold >= 17; val dry = f.rain < 300 && f.warm > 17 && f.cold > 2; val polar = f.warm < 10 && f.cold < -3; val coast = f.sea >= 3
            val size = if (people < 20_000) 0 else if (people < 350_000) 1 else if (people < 3_000_000) 2 else 3
            if (size == 0 && rise >= 350 && f.cold < 6 && f.warm in 8..22 && f.rain > 450 && !coast && country !in EAST) return null
            val ground = when {
                rise >= 500 && f.cold - rise * .0065 < -4 -> Ground.SNOW_PEAKS
                dry && rise < 160 -> Ground.DUNES
                dry -> Ground.MESAS
                rise >= 300 || rise >= 180 && (f.height > 900 || region in NORTHEAST) -> Ground.HIGH_HILLS
                rise >= 60 -> Ground.LOW_HILLS
                else -> Ground.FLAT
            }
            val trees = when {
                polar -> Trees.NONE
                dry -> if (f.cold > 8) Trees.PALM else Trees.NONE
                tropical && f.rain > 1700 -> if (coast) Trees.PALM else Trees.JUNGLE
                tropical && f.rain > 1000 -> if (coast) Trees.PALM else Trees.BROAD
                tropical -> Trees.ACACIA
                f.cold < -1 -> Trees.PINE
                f.cold in 3..13 && f.warm > 22 && f.rain < 1100 && country in SOUTH_EUROPE -> Trees.CYPRESS
                f.rain > 1400 && f.cold > 8 -> Trees.JUNGLE
                else -> Trees.BROAD
            }
            val northeast = region in NORTHEAST; val kits = ArrayList<Piece>()
            when {
                region in setOf("Tamil Nadu", "Andhra Pradesh", "Karnataka", "Puducherry") -> kits += Piece.TEMPLE_TOWER
                region == "Telangana" -> kits += listOf(Piece.MOSQUE, Piece.TEMPLE_TOWER)
                region == "Kerala" || region == "Goa" -> kits += Piece.CHURCH
                region == "Punjab" && country == "India" || region == "Chandigarh" -> kits += Piece.GURDWARA
                region == "West Bengal" || region == "Tripura" -> kits += if (rise >= 300) Piece.STUPA else Piece.BENT_ROOFS
                region == "Odisha" -> kits += Piece.RIBBED_TOWER
                region == "Assam" -> kits += Piece.PRAYER_HALL
                region == "Gujarat" -> kits += listOf(Piece.STEP_POOL, Piece.STEP_POOL, Piece.TEMPLE)
                region == "Himachal Pradesh" || region == "Uttarakhand" && f.height > 900 -> kits += Piece.TIMBER_TOWER
                region == "Maharashtra" -> kits += listOf(Piece.TEMPLE, Piece.FORT)
                region == "Madhya Pradesh" -> kits += listOf(Piece.TEMPLE, Piece.STUPA, Piece.FORT)
                region == "Bihar" -> kits += listOf(Piece.TEMPLE, Piece.STUPA)
                region in setOf("Meghalaya", "Nagaland", "Mizoram") -> kits += Piece.CHURCH
                region in setOf("Sikkim", "Arunachal Pradesh", "Ladakh") -> kits += Piece.STUPA
                region == "Rajasthan" -> kits += Piece.FORT
                region in setOf("Jammu and Kashmir", "Kashmir") -> kits += Piece.MOSQUE
                country in setOf("India", "Nepal") -> kits += if (country == "Nepal") listOf(Piece.PAGODA, Piece.STUPA) else listOf(Piece.TEMPLE)
                country == "Sri Lanka" -> kits += listOf(Piece.STUPA, Piece.TEMPLE_TOWER)
                country in STUPAS -> kits += Piece.STUPA
                country in EAST -> kits += Piece.PAGODA
                country in MOSQUES -> kits += Piece.MOSQUE
                country in ONIONS -> kits += Piece.ONION_DOMES
                country == "Netherlands" -> kits += listOf(Piece.WINDMILL, Piece.CHURCH)
                country in CHURCHES -> kits += Piece.CHURCH
            }
            val useful = ArrayList<Piece>()
            if (coast) useful += if (size >= 2) listOf(Piece.CRANES, Piece.LIGHTHOUSE) else listOf(Piece.LIGHTHOUSE)
            if (dry) useful += listOf(Piece.PYLONS, Piece.WATER_TOWER)
            else if (rise >= 230) useful += if (tropical || trees == Trees.JUNGLE) listOf(Piece.WATCHTOWER, Piece.PYLONS) else listOf(Piece.CABLE_CAR, Piece.PYLONS, Piece.WATCHTOWER)
            if (!coast && !dry && rise < 230) useful += when { country in setOf("United States", "Canada", "Australia") -> listOf(Piece.WATER_TOWER, Piece.TURBINES); country in EUROPE -> listOf(Piece.TURBINES, Piece.PYLONS); trees == Trees.ACACIA -> listOf(Piece.WATCHTOWER, Piece.PYLONS); else -> listOf(Piece.PYLONS, Piece.WATER_TOWER) }
            if (size >= 2 && !dry && rise < 230) useful += Piece.BRIDGE
            val main = if (kits.isEmpty()) null else pick(*kits.toTypedArray()); val second = pick(*useful.toTypedArray())
            val front = when {
                dry -> pick(Front.WIRES, Front.ROCKS, Front.PALMS)
                trees == Trees.ACACIA -> pick(Front.FENCE, Front.REEDS, Front.WIRES)
                tropical || trees == Trees.JUNGLE -> if (size >= 2 && rise < 230) pick(Front.PALMS, Front.RAIL, Front.GARDEN) else pick(Front.GARDEN, Front.FENCE, Front.WIRES)
                size >= 2 -> pick(Front.LAMPS, Front.RAIL, Front.WIRES)
                coast -> pick(Front.ROCKS, Front.JETTY)
                else -> pick(Front.REEDS, Front.FENCE, Front.JETTY, Front.WIRES)
            }
            val green = !dry && !polar && f.rain > 1100 && f.cold > 3; val india = country == "India"
            val tea = f.rain > 1500 && rise >= 230 && f.cold > 8 && (northeast || region in setOf("West Bengal", "Kerala") || country in setOf("Sri Lanka", "China", "Japan", "Taiwan", "Kenya"))
            val homes = when {
                region == "Kerala" || region == "Goa" || region == "Karnataka" && coast || country == "Sri Lanka" -> Homes.TILED
                region == "Rajasthan" || region == "Gujarat" -> Homes.BALCONIES
                northeast && region != "Sikkim" || country in ON_STILTS && size <= 1 -> Homes.STILTS
                else -> Homes.PLAIN
            }
            val field = when {
                region == "Gujarat" && f.rain < 650 -> Field.SALT
                !coast && rise < 300 && region in setOf("Uttar Pradesh", "Bihar", "Uttarakhand") -> Field.STEPS
                india && region in setOf("Punjab", "Haryana", "Chandigarh") -> Field.BLOSSOM
                !tea && !dry && rise >= 300 && f.rain > 1200 && f.cold > 3 && (northeast || region in setOf("Himachal Pradesh", "Uttarakhand") || country in TERRACED) -> Field.TERRACES
                coast && f.cold >= 20 && (f.rain > 1200 && region in setOf("West Bengal", "Andhra Pradesh") || f.rain > 1700 && r.next() < .5) -> Field.MANGROVES
                else -> Field.NONE
            }
            val raised = main != null && green && main != Piece.STEP_POOL && main != Piece.FORT && field != Field.STEPS && ground != Ground.FLAT && ground != Ground.DUNES && r.next() < .55
            return Look(seed, ground, trees, green, sand = dry, coast, size, flatRoofs = dry || country in MOSQUES && f.rain < 600,
                tinRoofs = northeast || tropical && rise >= 230, tea, steep = if (region in NORTHEAST) 2 else if (rise < 400) 0 else if (rise < 900) 1 else 2, main, second, front,
                homes, field, raised, spit = if (r.next() < .45) (if (r.next() < .5) -1 else 1) else 0)
        }

        private val NORTHEAST = setOf("Assam", "Meghalaya", "Nagaland", "Manipur", "Mizoram", "Tripura", "Arunachal Pradesh", "Sikkim")
        private val ON_STILTS = setOf("Thailand", "Myanmar", "Laos", "Cambodia", "Malaysia", "Indonesia", "Philippines", "Brunei", "Papua New Guinea")
        private val TERRACED = setOf("Philippines", "Indonesia", "Vietnam", "China", "Nepal", "Laos", "Bhutan")
        private val EAST = setOf("Japan", "China", "South Korea", "North Korea", "Taiwan", "Vietnam")
        private val STUPAS = setOf("Thailand", "Myanmar", "Laos", "Cambodia", "Bhutan", "Mongolia")
        private val MOSQUES = setOf("Pakistan", "Bangladesh", "Afghanistan", "Iran", "Iraq", "Turkey", "Türkiye", "Saudi Arabia", "United Arab Emirates", "Qatar", "Kuwait", "Bahrain", "Oman", "Yemen", "Jordan", "Syria", "Lebanon", "Palestine", "Egypt",
            "Libya", "Tunisia", "Algeria", "Morocco", "Mauritania", "Senegal", "Mali", "Niger", "Sudan", "Somalia", "Djibouti", "Indonesia", "Malaysia", "Brunei", "Maldives", "Uzbekistan", "Turkmenistan", "Tajikistan", "Kyrgyzstan", "Kazakhstan", "Azerbaijan", "Kosovo")
        private val ONIONS = setOf("Russia", "Ukraine", "Belarus", "Bulgaria", "Serbia", "Moldova", "Georgia")
        private val SOUTH_EUROPE = setOf("Italy", "Spain", "Portugal", "Greece", "Croatia", "Malta", "Cyprus", "France", "Albania", "Montenegro", "Turkey", "Türkiye", "Lebanon", "Israel")
        private val EUROPE = SOUTH_EUROPE + setOf("Germany", "Austria", "Switzerland", "Belgium", "Netherlands", "Luxembourg", "United Kingdom", "Ireland", "Denmark", "Sweden", "Norway", "Finland", "Iceland", "Poland", "Czechia", "Czech Republic", "Slovakia", "Slovenia", "Hungary", "Romania", "Estonia", "Latvia", "Lithuania", "Greenland", "Faroe Islands", "Svalbard")
        private val CHURCHES = EUROPE + setOf("Mexico", "Guatemala", "Honduras", "El Salvador", "Nicaragua", "Costa Rica", "Panama", "Cuba", "Dominican Republic", "Colombia", "Venezuela", "Ecuador", "Peru", "Bolivia", "Chile", "Argentina", "Uruguay", "Paraguay", "Brazil", "Philippines", "Ethiopia", "Armenia", "Samoa", "Tonga", "Fiji", "Canada", "New Zealand", "South Africa", "Kenya", "Uganda", "Ghana", "Angola", "Mozambique")
    }
}
