package com.biplov.skymere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.skymere.data.Forecast
import com.biplov.skymere.scene.Day
import com.biplov.skymere.scene.Palette
import com.biplov.skymere.scene.Sky
import java.time.LocalDate
import java.time.format.TextStyle as NameLength
import java.util.Locale

/** The scene's four colours as they are this instant. Read them while drawing, not while composing: they change with every frame of a drag. */
data class Tones(val dark: Color, val mid: Color, val soft: Color, val light: Color) {
    fun mix(a: Color, b: Color, part: Float) = Color(b.red + (a.red - b.red) * part, b.green + (a.green - b.green) * part, b.blue + (a.blue - b.blue) * part)
    fun after(was: Tones, k: Float) = Tones(mix(dark, was.dark, k), mix(mid, was.mid, k), mix(soft, was.soft, k), mix(light, was.light, k))
    companion object { fun of(p: Palette): Tones { fun c(i: Int) = Color(p.ink(i) or (0xFF shl 24))
        return Tones(c(0), c(1), c(2), c(3)) } }
}

/** One day of the week ahead. [at] is its position in the forecast. */
class Ahead(val at: Int, val date: LocalDate, val name: String, val full: String, val day: Day, val chance: Int?) {
    companion object {
        fun of(f: Forecast, now: Long, fahrenheit: Boolean = false) = f.ahead(now).mapIndexed { n, i -> val d = f.date(i); val w = d.dayOfWeek
            Ahead(i, d, if (n == 0) "Today" else w.getDisplayName(NameLength.SHORT, Locale.ENGLISH), if (n == 0) "Today" else w.getDisplayName(NameLength.FULL, Locale.ENGLISH), f.day(i, now, fahrenheit)!!, f.chance(i)) }
    }
}
private fun say(s: Sky) = when (s) { Sky.CLEAR -> "sunny"; Sky.PARTLY_CLOUDY -> "partly cloudy"; Sky.CLOUDY -> "cloudy"; Sky.RAIN -> "rain"; Sky.STORM -> "thunderstorms"; Sky.SNOW -> "snow"; Sky.FOG -> "fog"; Sky.WIND -> "windy" }

private val EDGE = 12.dp
private val style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal)

@Composable
internal fun Words(text: String, size: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Start, lines: Int = 1, color: () -> Color) =
    BasicText(text, modifier, style.copy(fontSize = size, fontWeight = weight, textAlign = align), maxLines = lines, color = { color() })

/** The next seven days and the details of the chosen hour, on the scene's dark colour. [side] puts the two next to each other. */
@Composable
fun WeekPage(days: List<Ahead>, chosen: Int, moment: String, tiles: List<Tile>, tones: () -> Tones, lift: Lift, side: Boolean, insets: PaddingValues, modifier: Modifier = Modifier, onDay: (Int) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(lift.there) { if (!lift.there) scroll.scrollTo(0) }
    BoxWithConstraints(modifier.nestedScroll(lift).drawBehind { drawRect(tones().dark) }.then(if (lift.open) Modifier else Modifier.clearAndSetSemantics {})) {
        val room = maxWidth; val big = LocalDensity.current.fontScale > 1.3f
        Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(insets), Alignment.TopCenter) {
            if (side) Row(Modifier.widthIn(max = 1160.dp).fillMaxWidth().padding(start = EDGE, end = EDGE, top = 14.dp, bottom = 26.dp), Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(.42f)) { Days(days, chosen, tones, onDay) }
                Column(Modifier.weight(.58f)) { Details(moment, tiles, columns((minOf(room, 1160.dp) - 44.dp) * .58f, big), tones) }
            } else Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = EDGE, end = EDGE, top = 14.dp, bottom = 26.dp)) {
                Days(days, chosen, tones, onDay); Spacer(Modifier.height(20.dp)); Details(moment, tiles, columns(minOf(room, 640.dp) - EDGE * 2, big), tones)
            }
        }
    }
}
private fun columns(room: Dp, big: Boolean) = if (big) (room / 260.dp).toInt().coerceIn(1, 3) else (room / 165.dp).toInt().coerceIn(2, 4)

@Composable
private fun Heading(text: String, tones: () -> Tones) = Words(text, 17.sp, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).semantics { heading() }, FontWeight.Medium, lines = 2) { tones().light }

@Composable
private fun Days(days: List<Ahead>, chosen: Int, tones: () -> Tones, onDay: (Int) -> Unit) {
    Heading(if (days.size > 1) "Next ${days.size} days" else "Today", tones)
    val low = days.minOf { it.day.lowest }; val high = maxOf(days.maxOf { it.day.high }, low + 1)
    // Seven columns of numbers stop growing where they would no longer fit side by side.
    val d = LocalDensity.current; val scale = d.fontScale.coerceAtMost(1.45f); val big = scale > 1.2f
    CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
        fun Modifier.cell(n: Float) = this.width(n.dp * scale)
        for ((n, a) in days.withIndex()) key(a.date) {
            val on = n == chosen; val wet = a.chance?.takeIf { it > 4 }
            Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).drawBehind { if (on) tones().let { drawRoundRect(it.mix(it.light, it.dark, .13f), cornerRadius = CornerRadius(16.dp.toPx())) } }
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Show this day", role = Role.Button) { onDay(n) }.semantics { selected = on }, Alignment.Center) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clearAndSetSemantics {
                    contentDescription = "${a.full}, ${say(a.day.mostly)}, ${wet?.let { "$it percent chance of ${if (a.day.mostly == Sky.SNOW) "snow" else "rain"}, " } ?: ""}low ${a.day.lowest}, high ${a.day.high}" }, verticalAlignment = Alignment.CenterVertically) {
                    Words(a.name, 17.sp, Modifier.cell(62f)) { tones().light }
                    Box(Modifier.width(34.dp)) { Pixels(weatherIcon(a.day.mostly, false), { tones().light }, { tones().soft }) }
                    Words(wet?.let { "$it%" } ?: "", 15.sp, Modifier.cell(46f)) { tones().soft }
                    if (big) Spacer(Modifier.weight(1f))
                    Words("${a.day.lowest}°", 17.sp, Modifier.cell(38f), align = TextAlign.End) { tones().soft }
                    if (!big) Canvas(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp).height(8.dp)) {
                        val t = tones(); val r = CornerRadius(size.height / 2); fun x(v: Int) = (v - low) / (high - low).toFloat() * size.width
                        drawRoundRect(t.mix(t.light, t.dark, .12f), cornerRadius = r); val from = x(a.day.lowest).coerceAtMost(size.width - size.height); drawRoundRect(if (on) t.light else t.soft, Offset(from, 0f), Size((x(a.day.high) - from).coerceAtLeast(size.height), size.height), r)
                    }
                    Words("${a.day.high}°", 17.sp, Modifier.cell(38f), align = TextAlign.End) { tones().light }
                }
            }
        }
    }
}

@Composable
private fun Details(moment: String, tiles: List<Tile>, columns: Int, tones: () -> Tones) {
    Heading(moment, tones)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (line in tiles.chunked(columns)) Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
            for (t in line) TileBox(t, tones, Modifier.weight(1f).fillMaxHeight()); repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TileBox(t: Tile, tones: () -> Tones, modifier: Modifier) =
    Column(modifier.heightIn(min = 158.dp).drawBehind { val c = tones(); drawRoundRect(c.mix(c.mid, c.dark, .26f), cornerRadius = CornerRadius(20.dp.toPx())) }
        .clearAndSetSemantics { contentDescription = listOfNotNull(t.name, t.figure, t.says).joinToString(", ") }.padding(14.dp)) {
        Canvas(Modifier.padding(bottom = 10.dp).size(3.dp * t.art.w, 3.dp * Art.H)) {
            val c = tones(); val s = size.height / Art.H; val a = t.art
            for (y in 0 until Art.H) { var x = 0; while (x < a.w) { val k = a.inks[y * a.w + x].toInt(); var n = 1; while (x + n < a.w && a.inks[y * a.w + x + n].toInt() == k) n++
                if (k > 0) drawRect(when (k) { 4 -> c.light; 3 -> c.soft; 2 -> c.mid; else -> c.dark }, Offset(x * s, y * s), Size(n * s, s)); x += n } }
        }
        Words(t.name, 14.sp) { tones().soft }
        if (t.figure != null) Words(t.figure, 22.sp, Modifier.padding(top = 1.dp), FontWeight.Medium, lines = 2) { tones().light }
        Words(t.says, 14.sp, Modifier.padding(top = 2.dp), lines = 4) { tones().light }
    }
