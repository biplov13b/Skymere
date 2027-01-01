package com.biplov.skymere

import com.biplov.skymere.data.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Asks the real service. Runs only with LIVE=1, so ordinary tests never need the internet. */
class LiveCheck {
    @Test fun realPlaces() {
        assumeTrue(System.getenv("LIVE") == "1")
        val s = Service(); val now = System.currentTimeMillis()
        val typed = listOf("Pune", "Reykjavik", "Longyearbyen", "Ushuaia", "Kathmandu", "Apia", "Chatham", "Leh", "São Paulo", "東京", "Nuuk", "Yakutsk")
        for (p in FAMOUS.map { it.place } + typed.mapNotNull { t -> s.search(t).firstOrNull().also { if (it == null) println("$t: nothing found") } }) {
            val f = Forecast(s.forecast(p), now); val i = f.today(now); val d = i?.let { f.day(it, now) }; val h = f.local(now).hour
            check(d != null && d.hours.size == 25) { "${p.name}: no day" }
            println("${p.name}, ${p.where}: ${f.local(now).toLocalTime().withNano(0)} ${d.hours[h].temp} C ${d.label(h.toDouble(), true)}, sun ${d.light} %.1f to %.1f, picture ${p.city ?: "lake"}, days ${(0..6).count { f.day(it) != null }}".format(d.sunrise, d.sunset))
        }
    }

    @Test fun nearbyCityAndLand() {
        assumeTrue(System.getenv("LIVE") == "1")
        val s = Service(); val here = s.settle(s.here()); check(here.name.isNotEmpty() && s.here().kmTo(here) < 60); println("nearby city found, settled on a searchable place: ${here.id > 0}")
        for (t in listOf("Shillong", "Leh", "Jaisalmer", "Bergen", "Nairobi", "Suva")) { val p = s.search(t).first(); val f = s.facts(p, 2025); val l = p.copy(facts = f).look; println("${p.name}, ${p.where}: $f -> ${l?.let { "${it.ground} ${it.trees} ${it.main} ${it.second} ${it.front}" } ?: "lake"}") }
    }
}
