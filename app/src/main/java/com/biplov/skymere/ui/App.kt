package com.biplov.skymere.ui

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.Place.Companion.NOWHERE
import com.biplov.skymere.data.sceneOf
import com.biplov.skymere.scene.Palette
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.update.Updates
import kotlinx.coroutines.delay
import java.time.LocalTime

/** The scene's four inks at one moment, for the plain screens around it. */
class Inks4(p: Palette) { val dark = ink(p, 0); val mid = ink(p, 1); val soft = ink(p, 2); val light = ink(p, 3); private fun ink(p: Palette, i: Int) = Color(p.ink(i) or (0xFF shl 24)) }

/** The hour it is now at the place shown, or on the phone when that is not known. */
fun hourNow(model: WeatherModel): Double = (model.current?.let(model::forecast)?.local(model.now)?.hour ?: LocalTime.now().hour).toDouble()

/** The scene, with the city list dropping down over it when asked for. */
@Composable
fun App(model: WeatherModel, updates: Updates? = null) {
    val place = model.current ?: NOWHERE; val forecast = model.forecast(place); val today = forecast?.today(model.now)
    val hot = model.units.fahrenheit
    val days = remember(forecast, today, hot) { forecast?.let { Ahead.of(it, model.now, hot) } ?: emptyList() }
    // Another day stays chosen only until a city is opened, the app has been away for long, or that day is over.
    var choice by rememberSaveable(stateSaver = listSaver({ it?.toList() ?: emptyList() }, { if (it.isEmpty()) null else it[0] to it[1] })) { mutableStateOf<Pair<Long, Long>?>(null) }
    val chosen = choice?.takeIf { it.first == model.visit.toLong() }?.let { c -> days.indexOfFirst { it.date.toEpochDay() == c.second } }?.coerceAtLeast(0) ?: 0
    val shown = remember(place, forecast, today, chosen, hot) { sceneOf(place, forecast, model.now, days.getOrNull(chosen)?.at, hot) }
    val motion = remember { SceneMotion(shown, hourNow(model)) }
    val last = remember { intArrayOf(model.visit) }; val had = remember { booleanArrayOf(shown.known) }
    val lift = rememberLift(motion); val stood = remember { longArrayOf(place.id) }
    LaunchedEffect(shown.known) { if (!shown.known) lift.show(false) }
    LaunchedEffect(shown, model.visit) { // open on the present hour, but never move the day under someone who is only getting fresher weather
        if (last[0] != model.visit || !had[0] && shown.known) motion.show(shown, hourNow(model)) else motion.update(shown)
        if (last[0] != model.visit && stood[0] == place.id) lift.show(false) // back after a long break; another city keeps the week open
        stood[0] = place.id; last[0] = model.visit; had[0] = shown.known
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { delay(20_000); model.tick() } } }

    var open by rememberSaveable { mutableStateOf(false) }; var editing by rememberSaveable { mutableStateOf(false) }; val context = LocalContext.current
    fun close() { open = false; editing = false }
    BackHandler(open) { if (editing) editing = false else close() }
    // The settings lie over everything and slide in from below.
    var setup by rememberSaveable { mutableStateOf(false) }; val page = remember { Animatable(if (setup) 1f else 0f) }; val covered by remember { derivedStateOf { page.value == 1f } }; val paged by remember { derivedStateOf { page.value > 0f } }
    LaunchedEffect(setup) { page.animateTo(if (setup) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (setup) 380f else 560f, .001f)) }
    fun choose(n: Int) { choice = if (n == 0) null else model.visit.toLong() to days[n].date.toEpochDay() }
    BackHandler(!open && (lift.open || chosen > 0)) { if (lift.open) lift.show(false) else { choose(0); motion.glideTo(hourNow(model)) } }
    // Asked only here, when the user wants it. Whatever the answer, a city is found: a refusal just means a rougher guess.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.find() }
    val visit = remember { intArrayOf(model.visit) }
    LaunchedEffect(model.visit) { if (visit[0] != model.visit && !editing) close(); visit[0] = model.visit }
    // One number moves everything: the menu drops from the name, the arrow turns and the scene goes out of focus. It can turn back halfway.
    val unfold = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) { unfold.animateTo(if (open) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (open) 420f else 560f, .001f)) }
    val there by remember { derivedStateOf { unfold.value > 0f } }; val opened = remember { { unfold.value } }
    var name by remember { mutableStateOf(Rect.Zero) }
    // The first menu after a start is slow to build. So it is built twice out of sight, plain and in editing, once the scene has settled.
    var rehearsal by remember { mutableIntStateOf(0) }; var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1200); while (motion.busy) delay(200); for (step in 1..2) { rehearsal = step; delay(100) }; rehearsal = 0; delay(100); ready = true }
    // What the settings cover is out of reach for screen readers too.
    BoxWithConstraints(Modifier.fillMaxSize().then(if (setup) Modifier.clearAndSetSemantics {} else Modifier)) {
        SceneScreen(model, place, shown, motion, open, opened, remember(days, chosen, ready, model.visit) { Week(days, chosen, lift, ready, ::choose) }, covered, updates?.news == true, { setup = true }, { name = it }) { if (open) close() else open = true }
        if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.clearAndSetSemantics {})
        if (rehearsal > 0 && !open && !there) Box(Modifier.offset(maxWidth * 2).fillMaxSize()) {
            CityMenu(model, remember { Inks4(motion.day.palette(motion.hour.coerceIn(0.0, 24.0))) }, false, { 1f }, rehearsal == 2, {}, {}) {}
        }
        if ((open || there) && name != Rect.Zero) with(LocalDensity.current) {
            val inks = remember { Inks4(motion.day.palette(motion.hour.coerceIn(0.0, 24.0))) }
            val left = (name.left.toDp() - PILL_X).coerceAtLeast(0.dp); val below = name.bottom.toDp() + PILL_Y + 10.dp
            // The name lies under the catch-all above, so its pill gets a touch area of its own. It also turns a closing menu round.
            Box(Modifier.offset(left, (name.top.toDp() - PILL_Y).coerceAtLeast(0.dp)).size(name.width.toDp() + PILL_X + 11.dp, name.height.toDp() + PILL_Y * 2)
                .clickable(remember { MutableInteractionSource() }, null) { if (open) close() else open = true }.clearAndSetSemantics {})
            Box(Modifier.fillMaxSize().padding(start = left, top = below, end = left, bottom = WindowInsets.safeDrawing.getBottom(this).toDp() + 12.dp)) {
                CityMenu(model, inks, open, opened, editing, { editing = it }, { if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) model.find() else ask.launch(ACCESS_COARSE_LOCATION) }) { model.open(it) }
            }
        }
    }
    if (setup || paged) SettingsPage(model, updates, remember { Inks4(motion.day.palette(motion.hour.coerceIn(0.0, 24.0))) }, setup, { page.value }) { setup = false }
}
