package com.biplov.skymere.notice

import com.biplov.skymere.data.Forecast
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Units
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.scene.nightAt
import com.biplov.skymere.ui.hourName
import kotlin.math.roundToInt

/** A stretch of rain, snow or storms in the next 24 hours. Times are in milliseconds, and [until] is null when it goes on for longer. [likely] is a chance of at least one in two. */
class Spell(val kind: String, val likely: Boolean, val from: Long, val until: Long?, val chance: Int?)

/** The weather of now and the next 24 hours in words: [line] is the short remark, [more] what an opened notification says. [next] is rain that is likely and has not begun. */
class Outlook(val title: String, val line: String, val more: String, val sky: Sky, val night: Boolean, val next: Spell?)

private val WET = setOf(Sky.RAIN, Sky.SNOW, Sky.STORM)
/** One hour. Its [level] is 2 when rain or snow is likely, 1 when it is possible, else 0. */
private class Slot(val at: Long, val sky: Sky, val cold: Boolean, val chance: Int?) {
    val wet = sky in WET
    val level = if (chance == null) { if (wet) 2 else 0 } else if (chance >= 50) 2 else if (wet) 1 else 0
}
/** The present hour and the 24 after it, as far as the forecast goes. An hour that a change of clocks leaves out is not counted twice. */
private fun slots(f: Forecast, now: Long): List<Slot> {
    val ahead = f.ahead(now); val today = ahead.firstOrNull() ?: return emptyList(); val h = f.local(now).hour
    return (h..h + 24).mapNotNull { n -> val i = today + n / 24; if (i !in ahead) null else f.reading(i, n % 24, now).let { r -> val hour = f.day(i, now)!!.hours[n % 24]; Slot(r.time * 1000, hour.sky, hour.temp <= 0, r.chance?.roundToInt()) } }.distinctBy { it.at }
}
/** The first hours of at least this level. A single dry hour between them does not end the rain. */
private fun List<Slot>.stretch(least: Int): IntRange? {
    val a = indexOfFirst { it.level >= least }; if (a < 0) return null; var b = a
    for (i in a + 1..lastIndex) if (this[i].level >= least) { if (i - b > 2) break; b = i }
    return a..b
}
private fun List<Slot>.spell(r: IntRange) = subList(r.first, r.last + 1).let { all -> val first = all.first()
    Spell(if (all.any { it.sky == Sky.STORM }) "Thunderstorms" else if (first.sky == Sky.SNOW || first.sky != Sky.RAIN && first.cold) "Snow" else "Rain", all.any { it.level == 2 }, first.at, if (r.last == lastIndex) null else all.last().at + 3_600_000, all.mapNotNull { it.chance }.maxOrNull()) }

/** Null when the forecast has run out. */
fun outlook(p: Place, f: Forecast, now: Long, units: Units): Outlook? {
    val today = f.today(now) ?: return null; val h = f.local(now).hour; val day = f.day(today, now, units.fahrenheit) ?: return null; val all = slots(f, now); val first = all.firstOrNull() ?: return null
    fun later(t: Long) = f.local(t).let { it.toLocalDate() != f.local(now).toLocalDate() && it.hour >= 5 }
    /** "6 pm", or "9 am tomorrow". The small hours still belong to the night that comes. */
    fun hour(t: Long, plain: Boolean = false) = hourName(f.local(t).hour, units.clock24).lowercase() + if (!plain && later(t)) " tomorrow" else ""
    val present = if (first.level > 0) all.stretch(1) else null; val rest = all.drop(present?.let { it.last + 1 } ?: 0); val next = rest.stretch(2)?.let { rest.spell(it) }
    val spell = present?.let { all.spell(it) } ?: next ?: all.stretch(1)?.let { all.spell(it) }; val end = spell?.until; val chance = spell?.chance?.let { ", $it%" } ?: ""
    val line: String; val more: String
    when {
        spell == null -> { line = if (all.size < 24) "" else "No ${if (all.all { it.cold }) "snow" else if (all.any { it.cold }) "rain or snow" else "rain"} in the next 24 hours"; more = line }
        first.wet -> { line = if (end == null) "For at least the next 24 hours" else "Until about ${hour(end)}"; more = "${spell.kind} ${line.replaceFirstChar(Char::lowercase)}$chance" }
        first.level > 0 -> { line = "${spell.kind} likely ${if (end == null) "for the next 24 hours" else "until about ${hour(end)}"}"; more = line + chance }
        else -> { val maybe = "${spell.kind} ${if (spell.likely) "likely" else "possible"} from "; line = maybe + hour(spell.from)
            more = (if (end == null) line else maybe + hour(spell.from, later(end)) + " to " + hour(end)) + chance }
    }
    val feels = f.reading(today, h, now).feels?.let { "Feels like ${units.temp(it)}°. " } ?: ""; val degrees = day.hours.dropLast(1).map { it.temp }
    return Outlook("${day.hours[h].temp}° in ${p.name}, ${day.label(h.toDouble(), units.clock24).replaceFirstChar(Char::lowercase)}", line, (if (more.isEmpty()) "" else "$more.\n") + "${feels}High ${degrees.max()}°, low ${degrees.min()}°.",
        day.hours[h].sky, nightAt(day.solar(h.toDouble())) > .5, next)
}
/** What the alert says about a [Spell] that is to come. */
fun alert(p: Place, f: Forecast, s: Spell, units: Units): Pair<String, String> { fun hour(t: Long) = hourName(f.local(t).hour, units.clock24).lowercase()
    return "${s.kind} likely from ${hour(s.from)}" to (s.chance?.let { "$it% in ${p.name}" } ?: "In ${p.name}") + (s.until?.let { ", until about ${hour(it)}" } ?: "") }
