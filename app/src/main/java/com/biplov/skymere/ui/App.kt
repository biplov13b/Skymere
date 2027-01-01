package com.biplov.skymere.ui

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.art.Look
import com.biplov.skymere.data.Place.Companion.NOWHERE
import com.biplov.skymere.data.sceneOf
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.scene.Palette
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.update.Notice
import com.biplov.skymere.update.Updates
import com.biplov.skymere.wallpaper.Wallpapers
import kotlinx.coroutines.delay
import java.time.LocalTime

/** The scene's four inks at one moment, for the plain screens around it. */
class Inks4(val dark: Color, val mid: Color, val soft: Color, val light: Color) {
    constructor(p: Palette) : this(ink(p, 0), ink(p, 1), ink(p, 2), ink(p, 3))
    fun to(b: Inks4, k: Float) = if (k <= 0f) this else if (k >= 1f) b else Inks4(lerp(dark, b.dark, k), lerp(mid, b.mid, k), lerp(soft, b.soft, k), lerp(light, b.light, k))
    private companion object { fun ink(p: Palette, i: Int) = Color(p.ink(i) or (0xFF shl 24)) }
}
/** The scene's inks as they are now, for a page over it. They stay, except that black and white fades in and out. */
@Composable
internal fun inksOf(motion: SceneMotion, grey: Boolean): Inks4 {
    val own = remember { Inks4(motion.palette(false)) }; val greys = remember { Inks4(motion.palette(true)) }; val k by animateFloatAsState(if (grey) 1f else 0f, tween(320), label = "grey")
    return remember(k) { own.to(greys, k) }
}

/** The hour it is now at the place shown, or on the phone when that is not known. */
fun hourNow(model: WeatherModel): Double = (model.current?.let(model::forecast)?.local(model.now)?.hour ?: LocalTime.now().hour).toDouble()

/** The welcome page: not there, for someone new, or seen again from the settings. */
private enum class Guide { NONE, FIRST, AGAIN }

/** The scene, with the city list dropping down over it when asked for. [launch] is there when Android's launch screen has to be taken over. */
@Composable
fun App(model: WeatherModel, updates: Updates? = null, launch: Launch? = null) = CompositionLocalProvider(LocalGrey provides model.settings.grey) { Box(Modifier.fillMaxSize()) { // without this box a page that is taken away stays on the screen until something else moves
    val grey = model.settings.grey
    var guide by rememberSaveable { mutableStateOf(if (model.greeting) Guide.FIRST else Guide.NONE) }; var leaving by rememberSaveable { mutableStateOf(false) }; val lake = guide != Guide.NONE && !leaving
    val new = remember { guide == Guide.FIRST }; var curtain by remember { mutableStateOf(launch != null) }; var painted by remember { mutableStateOf(false) }
    val place = model.current ?: NOWHERE; val forecast = model.forecast(place); val today = forecast?.today(model.now)
    val hot = model.units.fahrenheit; val quarter = model.now / 900_000 // the present hour follows the weather every quarter of an hour
    val days = remember(forecast, today, hot, quarter) { forecast?.let { Ahead.of(it, model.now, hot) } ?: emptyList() }
    // Another day stays chosen only until a city is opened, the app has been away for long, or that day is over.
    var choice by rememberSaveable(stateSaver = listSaver({ it?.toList() ?: emptyList() }, { if (it.isEmpty()) null else it[0] to it[1] })) { mutableStateOf<Pair<Long, Long>?>(null) }
    val chosen = choice?.takeIf { it.first == model.visit.toLong() }?.let { c -> days.indexOfFirst { it.date.toEpochDay() == c.second } }?.coerceAtLeast(0) ?: 0
    val shown = remember(place, forecast, today, chosen, hot, lake, quarter) { if (lake) Sample.greeting else sceneOf(place, forecast, model.now, days.getOrNull(chosen)?.at, hot) }
    val motion = remember { SceneMotion(shown, if (lake) DAWN else hourNow(model)) }; SideEffect { motion.grey = grey }
    val last = remember { intArrayOf(model.visit) }; val had = remember { booleanArrayOf(shown.known) }; val dreamt = remember { booleanArrayOf(lake) }
    val lift = rememberLift(motion); val stood = remember { longArrayOf(place.id) }
    LaunchedEffect(shown.known) { if (!shown.known) lift.show(false) }
    LaunchedEffect(shown, model.visit) { // open on the present hour, but never move the day under someone who is only getting fresher weather
        motion.pace = if (lake) LAKE_PACE else 0.0
        if (lake != dreamt[0]) motion.show(shown, if (lake) DAWN else hourNow(model)) else if (last[0] != model.visit || !had[0] && shown.known) motion.show(shown, hourNow(model)) else motion.update(shown)
        if (last[0] != model.visit && stood[0] == place.id) lift.show(false) // back after a long break; another city keeps the week open
        stood[0] = place.id; last[0] = model.visit; had[0] = shown.known; dreamt[0] = lake
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { delay(20_000); model.tick() } } }

    var open by rememberSaveable { mutableStateOf(false) }; var editing by rememberSaveable { mutableStateOf(false) }; val context = LocalContext.current
    /** Search was chosen on the welcome page. Someone who then picks nothing still gets a city. */
    var seek by rememberSaveable { mutableStateOf(false) }
    fun close() { open = false; editing = false; if (seek) { seek = false; if (model.current == null) model.find() } }
    BackHandler(open) { if (editing) editing = false else close() }
    // The settings lie over everything and slide in from below.
    var setup by rememberSaveable { mutableStateOf(false) }; val page = remember { Animatable(if (setup) 1f else 0f) }; val paged by remember { derivedStateOf { page.value > 0f } }
    LaunchedEffect(setup) { page.animateTo(if (setup) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (setup) 380f else 560f, .001f)) }
    // What came after the version somebody had lies over everything too, once: a page, or a card over the bars when there were only fixes.
    var before by rememberSaveable { mutableIntStateOf(model.settings.seen) }; val told = remember(before) { model.since(before) }; val covers by rememberUpdatedState(told.any { it.page })
    var news by rememberSaveable { mutableStateOf(false) }; val sheet = remember { Animatable(if (news) 1f else 0f) }; val sheeted by remember { derivedStateOf { sheet.value > 0f } }; val hidden by remember { derivedStateOf { page.value == 1f || covers && sheet.value == 1f } }
    LaunchedEffect(news) { sheet.animateTo(if (news) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (news) 380f else 560f, .001f)) }
    // A card for another scene of the open city, over the bars.
    var scenes by rememberSaveable { mutableStateOf(false) }; val card = remember { Animatable(if (scenes) 1f else 0f) }; val carded by remember { derivedStateOf { card.value > 0f } }; val raised = remember { { maxOf(card.value, if (covers) 0f else sheet.value) } }
    LaunchedEffect(scenes) { card.animateTo(if (scenes) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (scenes) 380f else 560f, .001f)) }
    BackHandler(scenes) { scenes = false }
    fun tell() { before = model.settings.seen; news = true }
    fun heard() { news = false; model.toldNews() }
    fun choose(n: Int) { choice = if (n == 0) null else model.visit.toLong() to days[n].date.toEpochDay() }
    BackHandler(!open && !scenes && (lift.open || chosen > 0)) { if (lift.open) lift.show(false) else { choose(0); motion.glideTo(hourNow(model)) } }
    // Asked only here, when somebody taps it. Whatever the answer, a city is found: a refusal just means a rougher guess.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.find() }
    fun leave() { leaving = true; model.welcomed() }
    val askFirst = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { leave(); if (it) model.find() else seek = true } // a refusal goes on with the search
    val visit = remember { intArrayOf(model.visit) }
    LaunchedEffect(model.visit) { if (visit[0] != model.visit) { if (!editing) close(); scenes = false }; visit[0] = model.visit }
    // One number moves everything: the menu drops from the name, the arrow turns and the scene goes out of focus. It can turn back halfway.
    val unfold = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) { unfold.animateTo(if (open) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (open) 420f else 560f, .001f)) }
    val there by remember { derivedStateOf { unfold.value > 0f } }; val opened = remember { { unfold.value } }
    var name by remember { mutableStateOf(Rect.Zero) }
    // The first menu after a start is slow to build. So it is built twice out of sight, plain and in editing, once the scene has settled.
    var rehearsal by remember { mutableIntStateOf(0) }; var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!new) delay(1200); while (curtain || motion.busy) delay(100); for (step in 1..2) { rehearsal = step; delay(100) }; rehearsal = 0; delay(100); ready = true }
    // The open city in each of its scenes, for the card and the page that offer them.
    val four = if (model.current != null && (scenes || carded || covers && (news || sheeted))) remember(place.copy(scene = 0), forecast, today, chosen, hot, quarter) { List(Look.SCENES) { Wallpapers.bare(sceneOf(place.copy(scene = it), forecast, model.now, days.getOrNull(chosen)?.at, hot)) } } else emptyList()
    // What the settings cover is out of reach for screen readers too.
    BoxWithConstraints(Modifier.fillMaxSize().then(if (setup || news) Modifier.clearAndSetSemantics {} else Modifier)) {
        var sceneLayout by remember { mutableStateOf<SceneLayout?>(null) }
        SceneScreen(model, place, shown, motion, open, opened, raised, remember(days, chosen, ready, model.visit) { Week(days, chosen, lift, ready, ::choose) }, hidden, updates?.news == true, { if (open) close(); scenes = false; setup = true }, { name = it }, guide != Guide.NONE, { sceneLayout = it }, { painted = true }) { scenes = false; if (open) close() else open = true }
        if (guide != Guide.NONE) Welcome(sceneLayout, motion, !leaving, curtain, guide == Guide.AGAIN,
            { if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) { leave(); model.find() } else askFirst.launch(ACCESS_COARSE_LOCATION) }, { leave(); seek = true },
            { val first = guide == Guide.FIRST; leave(); if (first) model.find() }) { guide = Guide.NONE; leaving = false; if (seek) open = true }
        if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.clearAndSetSemantics {})
        if (rehearsal > 0 && !open && !there) Box(Modifier.offset(maxWidth * 2).fillMaxSize()) {
            CityMenu(model, remember { Inks4(motion.palette()) }, false, { 1f }, rehearsal == 2, {}, onScene = {}, onNear = {}) {}
        }
        if ((open || there) && name != Rect.Zero) with(LocalDensity.current) {
            val inks = remember { Inks4(motion.palette()) }
            val left = (name.left.toDp() - PILL_X).coerceAtLeast(0.dp); val below = name.bottom.toDp() + PILL_Y + APART
            // The name lies under the catch-all above, so its pill gets a touch area of its own. It also turns a closing menu round.
            Box(Modifier.offset(left, (name.top.toDp() - PILL_Y).coerceAtLeast(0.dp)).size(name.width.toDp() + PILL_X + PILL_END, name.height.toDp() + PILL_Y * 2)
                .clickable(remember { MutableInteractionSource() }, null) { if (open) close() else open = true }.clearAndSetSemantics {})
            Box(Modifier.offset(name.right.toDp() + PILL_END + APART, (name.top.toDp() - PILL_Y).coerceAtLeast(0.dp)).size(name.height.toDp() + PILL_Y * 2) // and so does the gear's circle
                .clickable(remember { MutableInteractionSource() }, null) { close(); setup = true }.clearAndSetSemantics {})
            Box(Modifier.fillMaxSize().padding(start = left, top = below, end = left, bottom = WindowInsets.safeDrawing.getBottom(this).toDp() + 12.dp)) {
                CityMenu(model, inks, open, opened, editing, { editing = it }, seek = seek, onScene = { close(); lift.show(false); scenes = true }, onNear = { if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) model.find() else ask.launch(ACCESS_COARSE_LOCATION) }) { model.open(it) }
            }
        }
        if (scenes) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { scenes = false } }.clearAndSetSemantics {})
        if ((scenes || carded) && four.isNotEmpty()) ChangeScene(four, place.scene, remember { motion.target }, grey, inksOf(motion, grey), maxHeight < 480.dp, { card.value }, { if (scenes) model.showScene(it) }) { scenes = false }
    }
    if (setup || paged) SettingsPage(model, updates, inksOf(motion, grey), setup, { page.value }, { setup = false; guide = Guide.AGAIN; leaving = false }, { lift.show(false); tell(); setup = false }) { setup = false }
    val settled = !curtain && guide == Guide.NONE && !model.greeting; val clear = settled && !open && !there && !scenes && !carded && !setup && !paged && !lift.open && !news && !sheeted
    if (clear && model.news) LaunchedEffect(Unit) { delay(900); tell() }
    if (news || sheeted) { val inks = inksOf(motion, grey); val at = remember { motion.target }
        if (covers) WhatsNew(model, inks, told, four, at, news, { sheet.value }, ::heard)
        else { BackHandler(news) { heard() }; if (news) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { heard() } }.clearAndSetSemantics {}); Fixes(told, inks, { sheet.value }) { if (news) heard() } } }
    LaunchedEffect(owner, model.settings, model.phone) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { WeatherNotice.plan(context, model.settings) } }
    if (updates != null) {
        // It looks for a new version by itself only once the scene is there, so that it can say so.
        if (settled && !model.news && model.settings.updates) LaunchedEffect(owner, updates) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { delay(900); updates.daily() } }
        LaunchedEffect(owner, model.settings.updates, model.settings.notices) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { Notice.plan(context, model.settings) } }
        val free = clear && !model.news && !updates.quietly
        Offer(model, updates, free && shown.known)
        Announce(updates, free) { Inks4(motion.palette()) }
        Checking(settled && updates.quietly)
    }
    if (curtain && launch != null) Opening(launch, new, remember { grey }, { painted }) { curtain = false }
} }
