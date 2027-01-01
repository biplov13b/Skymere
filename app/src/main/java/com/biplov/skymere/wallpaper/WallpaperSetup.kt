package com.biplov.skymere.wallpaper

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.*
import com.biplov.skymere.gl.GlPainter
import com.biplov.skymere.gl.Print
import com.biplov.skymere.gl.SceneView
import com.biplov.skymere.scene.Insets
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.ui.*
import com.biplov.skymere.widget.WhichCity
import java.io.File
import kotlin.math.roundToInt

/** Asks which city the live wallpaper should show, and whether in black and white. Android's wallpaper page opens it, and so do the app's settings. */
class WallpaperSetup : ComponentActivity() {
    private val model: WeatherModel by viewModels { viewModelFactory { initializer { WeatherModel(store(), Service(), device = Here(applicationContext)::place, keep = false) } } }
    private var used by mutableStateOf(false); private var asked = false
    private fun store() = Store(File(applicationContext.filesDir, "weather"))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        model.phone = phoneUnits(this); val before = store().wallpaper(); val home = store().here(); val fromApp = intent.getBooleanExtra(FROM_APP, false)
        if (savedInstanceState == null) (before?.place ?: model.current)?.let { p -> model.open(model.places.firstOrNull { it.id == p.id } ?: p) }
        setContent {
            // Android's page has the button that sets the wallpaper, so coming from there this one only keeps the choice.
            WallpaperPage(model, home, before?.place == null, before?.grey ?: model.settings.grey, before?.degrees == true, !fromApp, if (!fromApp) "Done" else if (used) "Save" else "Set wallpaper", ::finish) { w ->
                Wallpapers.choose(applicationContext, w)
                if (!fromApp || used) finish() else if (Wallpapers.set(this)) asked = true else Toast.makeText(this, "This phone can't show live wallpapers", Toast.LENGTH_LONG).show()
            }
        }
    }
    override fun onResume() { super.onResume(); used = Wallpapers.inUse(this); if (asked && used) finish(); asked = false }
    companion object { private const val FROM_APP = "app"; fun open(c: Context) = c.startActivity(Intent(c, WallpaperSetup::class.java).putExtra(FROM_APP, true)) }
}

/** The page in its two shapes: [full] with the picture behind a small card, otherwise a small picture over a list. [home] is the city open in the app, which the wallpaper can follow, and [act] is what the button says. */
@Composable
internal fun WallpaperPage(model: WeatherModel, home: Place?, sameBefore: Boolean, greyBefore: Boolean, degreesBefore: Boolean, full: Boolean, act: String, onBack: () -> Unit, onDone: (Wall) -> Unit) {
    var same by rememberSaveable { mutableStateOf(sameBefore && home != null) }; var grey by rememberSaveable { mutableStateOf(greyBefore) }; var degrees by rememberSaveable { mutableStateOf(degreesBefore) }; var adding by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalGrey provides grey) {
        val place = model.current; val forecast = place?.let(model::forecast); val today = forecast?.today(model.now)
        val hot = model.units.fahrenheit; val scene = remember(place, forecast, today, hot) { if (place == null) Wallpapers.bare(Sample.greeting) else sceneOf(place, forecast, model.now, today, hot) }
        val context = LocalContext.current; val hour = hourNow(model)
        val motion = remember { SceneMotion(scene, hour).apply { calm = true; hush = 1f; numbers(degrees, atOnce = true); still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } }; SideEffect { motion.grey = grey; motion.numbers(degrees) }
        val stood = remember { arrayOf(place?.id) }
        LaunchedEffect(scene, hour) { motion.update(scene); if (stood[0] != place?.id) motion.leapTo(hour) else motion.glideTo(hour); stood[0] = place?.id }
        // The page takes its colours from the scene of the city shown.
        val k by animateFloatAsState(if (grey) 1f else 0f, tween(320), label = "grey"); val now = remember(scene, hour) { val p = scene.day.palette(hour); Inks4(p) to Inks4(p.grey()) }; val inks = now.first.to(now.second, k)
        val go = { if (place == null) adding = true else onDone(Wall(if (same) null else place, grey, degrees)) }; val words = if (place == null) "Choose a city" else act
        /** A city of its own, or that of the app without one. */
        fun pick(p: Place?) { same = p == null; (p ?: home)?.let { if (model.current?.id != it.id) model.open(it) }; adding = false }
        val first = home?.let { same }

        Box(Modifier.fillMaxSize().background(inks.dark)) { CompositionLocalProvider(LocalCovered provides adding) {
            val flips: @Composable (Dp, @Composable () -> Unit) -> Unit = { side, between -> Flip(GREY, "Only the wallpaper, not the app", grey, inks, side) { grey = it }; between(); Flip("Temperature", "On the home screen only", degrees, inks, side) { degrees = it } }
            if (full) Full(model, motion, inks, first, flips, words, go, { adding = true }, ::pick)
            else { // the button stays in reach however long the list is
                Page("Skymere wallpaper", inks, rememberScrollState(), onBack) { Listed(model, motion, inks, first, flips, { adding = true }, ::pick); Spacer(Modifier.height(64.dp)) }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) { Fill(words, inks, Modifier.widthIn(max = 640.dp).fillMaxWidth(), go) }
            }
            }; if (adding) { BackHandler { adding = false }; WhichCity(model, "Which city should the wallpaper show?", seek = true, grey = grey) { pick(it) } }
        }
    }
}

@Composable
private fun BoxScope.Full(model: WeatherModel, motion: SceneMotion, inks: Inks4, same: Boolean?, flips: @Composable (Dp, @Composable () -> Unit) -> Unit, act: String, onAct: () -> Unit, onAdd: () -> Unit, onPick: (Place?) -> Unit) {
    val density = LocalDensity.current
    if (LocalInspectionMode.current) Picture(motion, Modifier.fillMaxSize()) else BoxWithConstraints(Modifier.fillMaxSize()) {
        val context = LocalContext.current; val view = remember { SceneView(context, motion) }; val bars = bars(); val l = remember(constraints, bars) { SceneLayout.wallpaper(constraints.maxWidth, constraints.maxHeight, density.density, bars, degrees = true) }; SideEffect { view.sceneLayout = l }
        val owner = LocalLifecycleOwner.current; LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { view.setActive(true); try { kotlinx.coroutines.awaitCancellation() } finally { view.setActive(false) } } }
        DisposableEffect(Unit) { onDispose { view.close() } }; AndroidView({ view }, Modifier.fillMaxSize())
    }
    val card = lerp(inks.dark, inks.mid, .5f)
    Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp).widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(card).verticalScroll(rememberScrollState()).padding(vertical = 18.dp)) {
        Say("Skymere wallpaper", 20.sp, inks.light, Modifier.padding(horizontal = 18.dp).semantics { heading() }, strong = true); Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
            if (same != null) Pill(SAME, same, inks, Modifier.selectable(same, role = Role.RadioButton) { onPick(null) })
            Pill("Add a city", false, inks, Modifier.clickable(role = Role.Button, onClick = onAdd), Sign.PLUS)
            for (p in model.places) { val on = same != true && p.id == model.current?.id; Pill(p.name, on, inks, Modifier.selectable(on, role = Role.RadioButton) { onPick(p) }) }
        }
        Spacer(Modifier.height(4.dp)); flips(18.dp) {}; Spacer(Modifier.height(8.dp))
        Fill(act, inks, Modifier.padding(horizontal = 18.dp).fillMaxWidth(), onAct)
    }
}

@Composable
private fun Pill(text: String, on: Boolean, inks: Inks4, act: Modifier, sign: Sign? = null) = Row(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) inks.light else inks.dark).then(act).padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
    if (sign != null) Line(sign, inks.light, Modifier.padding(end = 8.dp), width = 16.dp); Say(text, 15.sp, if (on) inks.dark else inks.light, strong = true, lines = 1) }

@Composable
private fun ColumnScope.Listed(model: WeatherModel, motion: SceneMotion, inks: Inks4, same: Boolean?, flips: @Composable (Dp, @Composable () -> Unit) -> Unit, onAdd: () -> Unit, onPick: (Place?) -> Unit) {
    val screen = screen(LocalContext.current); val shape = screen.width() / screen.height().toFloat(); val high = if (shape > 1) 170.dp else 372.dp
    Picture(motion, Modifier.padding(top = 4.dp, bottom = 18.dp).align(Alignment.CenterHorizontally).size(high * shape.coerceIn(.4f, 2.4f), high).border(1.dp, inks.light.copy(alpha = .22f), RoundedCornerShape(20.dp)).padding(1.dp).clip(RoundedCornerShape(19.dp)))
    Card(inks) {
        Column(Modifier.selectableGroup()) {
            if (same != null) { Choice(same, inks, { onPick(null) }) { Say(SAME, 17.sp, inks.light); Say("Changes with the city you open there", 14.sp, inks.quiet) }; Divide(inks) }
            for (p in model.places) { Choice(same != true && p.id == model.current?.id, inks, { onPick(p) }) { Say(p.name, 17.sp, inks.light, lines = 1) }; Divide(inks) } }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAdd).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Line(Sign.PLUS, inks.light, Modifier.padding(end = 12.dp), width = 18.dp); Say("Add a city", 17.sp, inks.light) }
    }
    Spacer(Modifier.height(12.dp)); Card(inks) { flips(16.dp) { Divide(inks) } }
}

private const val SAME = "Same as the app"
@Composable
private fun Choice(on: Boolean, inks: Inks4, onPick: () -> Unit, words: @Composable ColumnScope.() -> Unit) = Row(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onPick).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f), content = words); if (on) Line(Sign.TICK, inks.light, Modifier.padding(start = 12.dp)) }

private fun screen(c: Context): Rect = if (Build.VERSION.SDK_INT >= 30) c.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds else Rect(0, 0, c.resources.displayMetrics.widthPixels, c.resources.displayMetrics.heightPixels)
@Composable
private fun bars(): Insets { val i = WindowInsets.systemBars.union(WindowInsets.displayCutout); val d = LocalDensity.current; val way = LocalLayoutDirection.current; return Insets(i.getLeft(d, way), i.getTop(d), i.getRight(d, way), i.getBottom(d)) }

/** True while the search lies over the page, so the picture behind it can rest. */
private val LocalCovered = compositionLocalOf { false }

/** The wallpaper in small, moving like the real one. */
@Composable
private fun Picture(motion: SceneMotion, modifier: Modifier) = BoxWithConstraints(modifier.background(lerp(Inks4(motion.palette()).dark, Inks4(motion.palette()).mid, .3f)).semantics { contentDescription = "The wallpaper" }) {
    val context = LocalContext.current; val given = LocalPainter.current; val inspected = LocalInspectionMode.current; val painter = remember { given ?: if (inspected) null else GlPainter(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { painter?.close() } }
    val bars = bars(); val real = LocalDensity.current.density // what the wallpaper will look like on this screen, in small
    val l = remember(constraints, bars) { val screen = screen(context); SceneLayout.wallpaper(screen.width(), screen.height(), real, bars, degrees = true).shrunk(constraints.maxWidth, constraints.maxHeight) }; var print by remember { mutableStateOf<Print?>(null) }; val owner = LocalLifecycleOwner.current; val covered = LocalCovered.current
    if (painter != null && !covered) LaunchedEffect(l, owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        val spare = arrayOfNulls<Bitmap>(3); var turn = 0; var last = withFrameNanos { it }; var due = 0L
        while (true) { val now = withFrameNanos { it }; if (now < due) continue; due = now + 40_000_000; turn = (turn + 1) % spare.size; painter.paint(l, motion, ((now - last) / 1e9).coerceIn(0.0, .25), spare[turn])?.let { spare[turn] = it.bitmap; print = it }; last = now }
    } }
    Canvas(Modifier.fillMaxSize()) { print?.let { drawImage(it.bitmap.asImageBitmap(), dstOffset = IntOffset(0, 0), dstSize = IntSize((l.w * l.cell), (l.h * l.cell)), filterQuality = FilterQuality.None) } }
}
