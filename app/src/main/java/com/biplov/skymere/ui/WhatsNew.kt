package com.biplov.skymere.ui

import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.skymere.BuildConfig
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.gl.GlPainter
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.gl.Print
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.scene.ScenePlace
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.wallpaper.WallpaperSetup
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Where a city can be asked for. */
private const val WISH = "$HOME/issues/new?template=city_request.yml"

/** What a new version has brought, for people who had an older one. It covers the scene; [shown] runs from 0 to 1 while it comes. */
@Composable
internal fun WhatsNew(model: WeatherModel, inks: Inks4, open: Boolean, shown: () -> Float, onClose: () -> Unit) {
    BackHandler(open, onClose)
    val context = LocalContext.current; val grey = LocalGrey.current; val scroll = rememberScrollState()
    val given = LocalPainter.current; val inspected = LocalInspectionMode.current; val painter = remember { given ?: if (inspected) null else GlPainter(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { painter?.close() } }
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    // The views need one picture each. They come before the small phone starts to move, which keeps the graphics chip to itself from then on.
    val views = remember(grey) { Sample.views.map { (p, hour) -> View(p, hour, grey) } }; val demo = remember(grey) { WallpaperMini(grey).also { it.rest() } }; var ready by remember(grey) { mutableStateOf(false) }
    if (demo.layout != null && views.all { it.layout != null }) LaunchedEffect(demo, demo.layout, views.map { it.layout }) {
        demo.rest(); demo.paint(painter, 0.0); for (v in views) v.paint(painter); ready = true
        if (!still) { var last = withFrameNanos { it }; while (true) { val now = withFrameNanos { it }; if (now - last < 30_000_000 || !open) continue; demo.paint(painter, ((now - last) / 1e9).coerceAtMost(.25)); last = now } }
    }
    if (ready && open && !still) LaunchedEffect(demo, demo.layout) { delay(700); while (true) { demo.play(this); demo.rest() } }

    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { val k = shown(); alpha = k; translationY = (1 - k) * 56.dp.toPx() }.background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.then(if (open) Modifier else Modifier.clearAndSetSemantics {})) {
        val side = maxWidth >= 560.dp; val high = (maxHeight * if (side) .74f else .46f).coerceIn(230.dp, 400.dp)
        Page("What's new in ${BuildConfig.VERSION_NAME}", inks, scroll, onClose) {
            Spacer(Modifier.height(6.dp))
            Card(inks) {
                val phone = @Composable { with(LocalDensity.current) { val h = high.roundToPx(); val w = (h * 411f / 914).roundToInt(); Box(Modifier.clearAndSetSemantics { contentDescription = "The scene moving behind a home screen" }) { MiniPhone(demo, w, h) } } }
                val words = @Composable { m: Modifier -> Column(m) {
                    Title("Live wallpaper", inks); Say("The scene can now live behind your home screen. It shows the city that's open in the app or one of its own, in color or black and white.", 16.sp, inks.quiet)
                    Fill("Set wallpaper", inks, Modifier.padding(top = 16.dp)) { WallpaperSetup.open(context) } } }
                if (side) Row(Modifier.padding(24.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { phone(); words(Modifier.weight(1f)) }
                else { Box(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 18.dp), Alignment.Center) { phone() }; words(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            Card(inks) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { Alert(model, inks) }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) { Title("Rain and snow alerts", inks); Say("One notification when rain or snow is arriving soon. Today's weather can also wait silently among your notifications.", 16.sp, inks.quiet) }
                Asked("Precipitation alerts", "You can change this in the settings", model.settings.rain, WeatherNotice.RAIN, model, inks, 20.dp) { model.choose(model.settings.copy(rain = it)) }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(12.dp))
            Card(inks) {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp).fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) { for (v in views) Picture(v, 104.dp, inks, Modifier.weight(1f)) }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp)) {
                    Title("Artwork closer to home", inks); Say("Many more cities now have artwork of their own, and towns around the world look more like the place they're in. We'll keep adding more with every update.", 16.sp, inks.quiet)
                    Spacer(Modifier.height(12.dp)); Say("Want your city to be next? Drop a comment on GitHub.", 16.sp, inks.light)
                    Press("Ask for your city", inks, Modifier.padding(top = 16.dp)) { context.web(WISH) }
                }
            }
            Spacer(Modifier.height(72.dp))
        }
        // Stays in reach however long the page is.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) { Fill("Got it", inks, Modifier.widthIn(max = 640.dp).fillMaxWidth(), onClose) }
    }
}

@Composable
private fun Title(text: String, inks: Inks4) = Say(text, 21.sp, inks.light, Modifier.padding(bottom = 4.dp).semantics { heading() }, strong = true)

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

/** A small view of a place at one hour. */
private class View(place: ScenePlace, hour: Double, grey: Boolean) {
    private val motion = SceneMotion(place, hour).also { it.grey = grey; it.still = true; it.leapTo(hour) }
    var layout by mutableStateOf<SceneLayout?>(null); var print by mutableStateOf<Print?>(null); private set
    val ground = Inks4(motion.palette()).mid
    suspend fun paint(painter: Painter?) { val l = layout ?: return; print = painter?.paint(l, motion, 0.0, null as Bitmap?) }
}
@Composable
private fun Picture(v: View, high: Dp, inks: Inks4, modifier: Modifier) = BoxWithConstraints(modifier.height(high).clip(RoundedCornerShape(16.dp)).background(lerp(inks.dark, v.ground, .6f))) {
    val real = LocalDensity.current.density; val w = constraints.maxWidth; val h = constraints.maxHeight; val l = remember(w, h, real) { SceneLayout.small(w, h, real).copy(quietX = SceneLayout.NO_WORDS) }; SideEffect { v.layout = l }
    Canvas(Modifier.fillMaxSize()) { v.print?.let { drawImage(it.bitmap.asImageBitmap(), dstOffset = IntOffset(0, 0), dstSize = IntSize(l.w * l.cell, l.h * l.cell), filterQuality = FilterQuality.None) } }
}
