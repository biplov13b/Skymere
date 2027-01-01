package com.biplov.skymere.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.skymere.BuildConfig
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.art.landmarkX
import com.biplov.skymere.data.News
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.gl.Print
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.scene.ScenePlace
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.wallpaper.WallpaperSetup
import kotlinx.coroutines.delay

/** Where a city can be asked for. */
private const val WISH = "$HOME/issues/new?template=city_request.yml"
private val TITLE get() = "What's new in ${BuildConfig.VERSION_NAME}"

/**
 * What the versions in [told] have brought, for people who had an older one: only what came after it. It covers the scene; [shown] runs from 0 to 1 while it comes.
 * [scenes] are those of the open city, if there is one, at the [hour] of the big scene. Small phones show how things work, nothing is changed here but the alerts.
 */
@Composable
internal fun WhatsNew(model: WeatherModel, inks: Inks4, told: List<News>, scenes: List<ScenePlace>, hour: Double, open: Boolean, shown: () -> Float, onClose: () -> Unit) {
    BackHandler(open, onClose)
    val context = LocalContext.current; val grey = LocalGrey.current; val units = model.units; val painter = rememberPainter()
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    fun tells(version: Int) = told.any { it.number == version }
    val first = tells(1) // from before the live wallpaper

    val change = remember(grey, scenes.isEmpty()) { if (scenes.isEmpty()) SceneMini(Sample.landmarks.map { it.first }, 0, 16.0, grey, still, painter) else SceneMini(scenes, model.current?.scene?.takeIf { it in scenes.indices } ?: 0, hour, grey, still, painter) }
    val fresh = remember(grey, units.fahrenheit) { PullMini(units.fahrenheit, grey, still) }; val front = remember(grey, units) { FrontMini(units.fahrenheit, units.clock24, grey, still) }
    val minis = remember(change, fresh, front) { listOf(change, fresh, front) }; val marks = remember(grey) { Sample.landmarks.take(3).map { (p, h) -> Shot(p, h, grey) } }
    val seen = remember { mutableStateListOf(0f, 0f, 0f) } // how much of each small phone can be seen
    // Each is painted once. Then they play in turns, as long as they can be seen: one at a time, as each needs a land of its own.
    var turn by remember(minis) { mutableIntStateOf(0) }; var ready by remember(minis) { mutableStateOf(false) }; val cut = remember(minis) { BooleanArray(minis.size) }
    val lit by remember(minis) { derivedStateOf { val there = minis.indices.filter { seen[it] > .5f }; there.firstOrNull { it >= turn } ?: there.firstOrNull() ?: -1 } }
    if (tells(2) && minis.all { it.layout != null }) {
        val sizes = minis.map { it.layout }
        LaunchedEffect(minis, sizes) {
            for (p in minis) p.paint(painter, 0.0); for (m in marks) m.paint(painter); ready = true
            if (!still) { var last = withFrameNanos { it }; while (true) { val now = withFrameNanos { it }; if (now - last < 30_000_000 || !open) continue; val dt = ((now - last) / 1e9).coerceAtMost(.25); last = now; minis.getOrNull(lit)?.paint(painter, dt) } }
        }
        if (ready && open && !still) minis.getOrNull(lit)?.let { p -> val n = lit
            LaunchedEffect(p, sizes) { if (cut[n]) p.rest(); while (true) { cut[n] = true; p.play(this); cut[n] = false; turn = n + 1; delay(250) } } } // whoever was stopped halfway starts afresh
        LaunchedEffect(scenes, change, ready) { if (scenes.isNotEmpty()) { change.follow(scenes); if (still && ready) change.paint(painter, 0.0) } }
    }

    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { val k = shown(); alpha = k; translationY = (1 - k) * 56.dp.toPx() }.background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.then(if (open) Modifier else Modifier.clearAndSetSemantics {})) {
        val side = maxWidth >= 560.dp; val tall = (maxHeight - 184.dp).coerceIn(216.dp, 405.dp) // the first small phone fits on the screen as a whole
        fun Modifier.sight(i: Int) = onGloballyPositioned { seen[i] = it.boundsInRoot().height / it.size.height.coerceAtLeast(1) }
        Page(TITLE, inks, rememberScrollState(), onClose) {
            Spacer(Modifier.height(6.dp))
            if (tells(2)) Plays(change, "A small phone where one scene after the other is chosen", tall, side, inks, Modifier.sight(0)) { Title(change.title, inks); Say(change.says, 16.sp, inks.quiet) }
            if (tells(2)) Part(inks) {
                val picture = @Composable { m: Modifier -> Pulled(fresh, m.sight(1)) }
                val words = @Composable { m: Modifier -> Column(m) { Title(fresh.title, inks); Say(fresh.says, 16.sp, inks.quiet) } }
                if (side) Row(verticalAlignment = Alignment.CenterVertically) { picture(Modifier.weight(1f)); words(Modifier.weight(1f).padding(horizontal = 24.dp, vertical = 20.dp)) }
                else { picture(Modifier.fillMaxWidth()); words(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp)) }
            }
            if (tells(2)) Plays(front, "A small phone with the temperature on its home screen, but not on its lock screen", tall, side, inks, Modifier.sight(2)) {
                Title(if (first) "Live wallpaper" else front.title, inks)
                Say(if (first) "The scene can now live behind your home screen, in color or black and white. It can show the temperature there too, while your lock screen stays clear." else front.says, 16.sp, inks.quiet)
                Fill(if (first) "Set wallpaper" else "Wallpaper settings", inks, Modifier.padding(top = 16.dp)) { WallpaperSetup.open(context) }
            }
            if (first) Part(inks) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { Alert(model, inks) }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) { Title("Rain and snow alerts", inks); Say("One notification when rain or snow is arriving soon. Today's weather can also wait silently among your notifications.", 16.sp, inks.quiet) }
                Asked("Precipitation alerts", "You can change this in the settings", model.settings.rain, WeatherNotice.RAIN, model, inks, 20.dp) { model.choose(model.settings.copy(rain = it)) }
                Spacer(Modifier.height(8.dp))
            }
            if (tells(2)) Part(inks) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp).clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) { for (m in marks) Mark(m, inks, Modifier.weight(1f).height(104.dp)) }
                Words {
                    Title("More variety for towns", inks)
                    Say(if (first) "Many more cities have artwork of their own. Everywhere else, there are now stations, markets, old bridges and big wheels." else "Sixteen new landmarks, such as stations, markets, old bridges and big wheels. Cities already in your list keep the scene they have.", 16.sp, inks.quiet)
                    Spacer(Modifier.height(12.dp)); Say("Want artwork made for your city? Drop a comment on GitHub.", 16.sp, inks.light)
                    Press("Ask for your city", inks, Modifier.padding(top = 16.dp)) { context.web(WISH) }
                }
            }
            if (told.any { !it.page }) Part(inks) { Words { Title("Fixes and improvements", inks); Lines(told, inks, Modifier.padding(top = 8.dp)) } }
            Spacer(Modifier.height(60.dp))
        }
        // Stays in reach however long the page is.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) { Fill("Got it", inks, Modifier.widthIn(max = 640.dp).fillMaxWidth(), onClose) }
    }
}

/** The few lines of versions that only put things right, on a card over the scene. */
@Composable
internal fun BoxScope.Fixes(told: List<News>, inks: Inks4, k: () -> Float, onDone: () -> Unit) = LowCard(inks, k) {
    Say(TITLE, 20.sp, inks.light, Modifier.semantics { heading() }, strong = true); Lines(told, inks, Modifier.padding(top = 12.dp, bottom = 18.dp)); Fill("Got it", inks, Modifier.fillMaxWidth(), onDone)
}
/** The newest comes first. */
@Composable
private fun Lines(told: List<News>, inks: Inks4, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) { for (t in told.reversed().flatMap { it.fixes }) Row { Box(Modifier.height(with(LocalDensity.current) { 21.sp.toDp() }), Alignment.Center) { Line(Sign.TICK, inks.light) }; Spacer(Modifier.width(12.dp)); Say(t, 16.sp, inks.quiet) } }

@Composable
private fun Part(inks: Inks4, content: @Composable ColumnScope.() -> Unit) { Card(inks, content); Spacer(Modifier.height(12.dp)) }
/** A small phone, [tall] as it is, with the [words] below it, or beside it where there is room. To a screen reader it [tells] what it shows. */
@Composable
private fun Plays(p: Mini, tells: String, tall: Dp, side: Boolean, inks: Inks4, sight: Modifier, words: @Composable ColumnScope.() -> Unit) = Part(inks) {
    val h = with(LocalDensity.current) { tall.roundToPx() }
    val phone = @Composable { Box(sight.clearAndSetSemantics { contentDescription = tells }) { MiniPhone(p, h * 182 / 405, h, corner = 16f / 182); Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures {} }) } } // nothing in it can be pressed
    if (side) Row(Modifier.padding(24.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { phone(); Column(Modifier.weight(1f), content = words) }
    else { Box(Modifier.fillMaxWidth().padding(top = 22.dp), Alignment.Center) { phone() }; Words(words) }
}
@Composable
private fun Words(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp), content = content)
@Composable
private fun Title(text: String, inks: Inks4, modifier: Modifier = Modifier) = Say(text, 21.sp, inks.light, modifier.padding(bottom = 4.dp).semantics { heading() }, strong = true)

/** What an alert looks like when Android shows it, with the city that is open. */
@Composable
private fun Alert(model: WeatherModel, inks: Inks4) {
    val grey = LocalGrey.current; val paper = if (grey) Color(0xFFF0F0F0) else Color(0xFFF3F0E8); val ink = if (grey) Color(0xFF2B2B2B) else Color(0xFF23303A); val blue = if (grey) Color(0xFF505050) else Color(0xFF14607F); val clock = model.units.clock24
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(paper).padding(horizontal = 16.dp, vertical = 14.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(blue), Alignment.Center) { Pixels(weatherIcon(Sky.RAIN, false), if (grey) Color.White else Color(0xFFFFF6DA), if (grey) Color(0xFFC8C8C8) else Color(0xFF9AD6D8), dot = 2.5.dp) }
        Column(Modifier.weight(1f)) {
            Say("Skymere, an example", 13.sp, lerp(ink, paper, .3f)); Say("Rain likely from ${hourName(18, clock).lowercase()}", 16.sp, ink, strong = true)
            Say("80% in ${model.current?.name ?: "your city"}, until about ${hourName(21, clock).lowercase()}", 14.5.sp, lerp(ink, paper, .15f), lines = 2)
        }
    }
}

/** A picture of a scene without its bars. */
private class Shot(val place: ScenePlace, hour: Double, grey: Boolean) {
    private val motion = SceneMotion(place, hour).also { it.hush = 1f; it.grey = grey; it.still = true; it.numbers(false, atOnce = true) }
    var print by mutableStateOf<Print?>(null); private set
    suspend fun paint(painter: Painter?) { painter?.paint(SMALL, motion)?.let { print = it } }
}

/** The main page as it is pulled down, without the empty rows at its top and bottom. */
@Composable
private fun Pulled(p: PullMini, modifier: Modifier) = BoxWithConstraints(modifier.aspectRatio(270f / 242).clipToBounds().clearAndSetSemantics { contentDescription = "The main page pulled down to check the weather" }) {
    val w = constraints.maxWidth; MiniPhone(p, w, w, Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset { IntOffset(0, -w * 12 / 270) }, corner = 0f)
}

/** One landmark. */
@Composable
private fun Mark(s: Shot, inks: Inks4, modifier: Modifier) { val x = remember(s) { landmarkX(SMALL, s.place.seed, s.place.look) }; Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(lerp(inks.dark, inks.mid, .6f))) { s.print?.let { cut(it.bitmap, x, 90f, .76f) } } }
