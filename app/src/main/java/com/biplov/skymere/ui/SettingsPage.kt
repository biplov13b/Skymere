package com.biplov.skymere.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.Manifest.permission.POST_NOTIFICATIONS
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.biplov.skymere.BuildConfig
import com.biplov.skymere.R
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.Wind
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.update.Install
import com.biplov.skymere.update.Notice
import com.biplov.skymere.update.Updates
import com.biplov.skymere.update.Updates.State
import com.biplov.skymere.wallpaper.WallpaperSetup
import kotlin.math.max

private val CARD = RoundedCornerShape(24.dp); private val ABOUT = RoundedCornerShape(28.dp); private val BUTTON = RoundedCornerShape(18.dp)
internal const val HOME = "https://github.com/${BuildConfig.REPO}"
private const val MAIL = "biplovbiswas13@gmail.com"
private const val COFFEE = "https://ko-fi.com/biplov13b"
private val GREYS = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
/** The switch that the welcome page shows too. */
internal const val GREY = "Black and white"; internal const val GREY_SAYS = "The whole app in shades of grey"

@Composable
internal fun Say(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, strong: Boolean = false, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, TextStyle(color, size, if (strong) FontWeight.Medium else FontWeight.Normal, fontFamily = Sans, textAlign = align, lineHeight = size * 1.32f), maxLines = lines, overflow = TextOverflow.Ellipsis)
private val Inks4.card get() = lerp(dark, mid, .26f)
private val Inks4.raised get() = lerp(dark, mid, .5f)
/** For the second line of things. Lighter than the soft ink, which is too faint on a raised card in some lights. */
internal val Inks4.quiet get() = lerp(soft, light, .45f)
private val Inks4.edge get() = light.copy(alpha = .14f)

private fun Context.open(i: Intent) = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: android.content.ActivityNotFoundException) { Toast.makeText(this, "No app on this phone can open that", Toast.LENGTH_SHORT).show() }
internal fun Context.web(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
private fun Context.mail() = open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$MAIL")).putExtra(Intent.EXTRA_EMAIL, arrayOf(MAIL)).putExtra(Intent.EXTRA_SUBJECT, "Skymere feedback"))

/** Units, updates and everything about the app. It covers the scene; [shown] runs from 0 to 1 while it comes. */
@Composable
fun SettingsPage(model: WeatherModel, updates: Updates?, inks: Inks4, open: Boolean, shown: () -> Float, onWelcome: () -> Unit, onNews: () -> Unit = {}, onClose: () -> Unit) {
    var credits by rememberSaveable { mutableStateOf(false) }; val scroll = rememberScrollState()
    BackHandler(open) { if (credits) credits = false else onClose() }
    val news = updates?.news == true; LaunchedEffect(news) { if (news) scroll.animateScrollTo(0) } // what was found stands at the top
    LaunchedEffect(news, open) { if (news && open) updates?.heard() }
    Box(Modifier.fillMaxSize().graphicsLayer { val k = shown(); alpha = k; translationY = (1 - k) * 56.dp.toPx() }.background(inks.dark).pointerInput(Unit) { detectTapGestures {} }.then(if (open) Modifier else Modifier.clearAndSetSemantics {}), Alignment.TopCenter) {
        if (credits) Page("Licenses and privacy", inks, rememberScrollState(), { credits = false }) { Credits(inks) }
        else Page("Settings", inks, scroll, onClose) {
            if (updates != null && news) News(updates, inks)
            Label("Look and feel", inks); Card(inks) {
                Flip(GREY, GREY_SAYS, model.settings.grey, inks) { model.choose(model.settings.copy(grey = it)) }; Divide(inks)
                Flip("Vibration", "A tick for every hour you drag past, firmer where rain or snow begins", model.settings.ticks, inks) { model.choose(model.settings.copy(ticks = it)) }; Divide(inks)
                val context = LocalContext.current
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { WallpaperSetup.open(context) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) { Say("Live wallpaper", 17.sp, inks.light); Say("The scene behind your home screen, in the app's city or another", 14.sp, inks.quiet) }; Line(Sign.NEXT, inks.quiet) } }
            Label("Notifications", inks); Card(inks) { Asked("Precipitation alerts", "One alert when rain or snow is arriving soon", model.settings.rain, WeatherNotice.RAIN, model, inks) { model.choose(model.settings.copy(rain = it)) } }
            Label("Units", inks); Units(model, inks)
            if (updates != null) { Label("Updates", inks); Card(inks) {
                Flip("Look for new versions", "Once a day, on GitHub", model.settings.updates, inks) { model.choose(model.settings.copy(updates = it)) }
                if (model.settings.updates) { Divide(inks); Asked("Notification", "When there is a new version, also while the app is closed", model.settings.notices, Notice.CHANNEL, model, inks) { model.choose(model.settings.copy(notices = it)) } } } }
            Spacer(Modifier.height(20.dp)); About(updates, inks, onWelcome, onNews) { credits = true }
        }
    }
}

/** A page with a title and a way back. */
@Composable
internal fun Page(title: String, inks: Inks4, scroll: ScrollState, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(scroll).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp).wrapContentWidth().widthIn(max = 640.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = (-12).dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, Alignment.Center) { Line(Sign.BACK, inks.light, width = 24.dp) }
            Say(title, 24.sp, inks.light, Modifier.offset(x = (-6).dp).semantics { heading() }, strong = true)
        }
        content()
    }

@Composable internal fun Label(text: String, inks: Inks4) = Say(text, 15.sp, inks.quiet, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() }, strong = true)
@Composable internal fun Card(inks: Inks4, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(CARD).background(inks.card), content = content)
@Composable internal fun Divide(inks: Inks4) = Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(inks.edge))

@Composable
private fun Units(model: WeatherModel, inks: Inks4) = Card(inks) {
    val u = model.units; fun s() = model.settings
    Choice("Temperature", listOf(Option(false, "°C", "Celsius"), Option(true, "°F", "Fahrenheit")), u.fahrenheit, inks) { model.choose(s().copy(fahrenheit = it)) }; Divide(inks)
    Choice("Clock", listOf(Option(false, "12 h", "12 hours"), Option(true, "24 h", "24 hours")), u.clock24, inks) { model.choose(s().copy(clock24 = it)) }; Divide(inks)
    Choice("Wind", Wind.entries.map { Option(it, it.label, it.spoken) }, u.wind, inks) { model.choose(s().copy(wind = it)) }; Divide(inks)
    Choice("Rain", listOf(Option(false, "mm", "millimetres"), Option(true, "in", "inches")), u.inches, inks) { model.choose(s().copy(inches = it)) }; Divide(inks)
    Choice("Distance", listOf(Option(false, "km", "kilometres"), Option(true, "mi", "miles")), u.miles, inks) { model.choose(s().copy(miles = it)) }
}

internal class Option<A>(val value: A, val label: String, val spoken: String)
/** A name and the few things it can be, side by side. Below the name when there are many, or the text is large. */
@Composable
internal fun <A> Choice(name: String, options: List<Option<A>>, chosen: A, inks: Inks4, onPick: (A) -> Unit) {
    val low = options.size > 2 || LocalDensity.current.fontScale > 1.3f
    val bar = @Composable { m: Modifier -> Row(m.clip(RoundedCornerShape(16.dp)).background(inks.dark).padding(3.dp).selectableGroup()) {
        for (o in options) { val on = o.value == chosen; val fill by animateColorAsState(if (on) inks.light else inks.light.copy(alpha = 0f), tween(160), label = "fill")
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(13.dp)).background(fill).selectable(on, role = Role.RadioButton) { onPick(o.value) }.semantics { contentDescription = "$name in ${o.spoken}" }.padding(horizontal = 4.dp), Alignment.Center) {
                Say(o.label, 15.sp, if (on) inks.dark else inks.light, Modifier.clearAndSetSemantics {}, strong = true, lines = 1) } }
    } }
    if (low) Column(Modifier.padding(16.dp)) { Say(name, 17.sp, inks.light); Spacer(Modifier.height(10.dp)); bar(Modifier.fillMaxWidth()) }
    else Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Say(name, 17.sp, inks.light, Modifier.weight(1f)); bar(Modifier.width(164.dp)) }
}

/** A switch with its name. */
@Composable
internal fun Flip(name: String, says: String, on: Boolean, inks: Inks4, side: Dp = 16.dp, onFlip: (Boolean) -> Unit) {
    val k by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "switch")
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onFlip).heightIn(min = 64.dp).padding(horizontal = side, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) { Say(name, 17.sp, inks.light); Say(says, 14.sp, inks.quiet) }
        Canvas(Modifier.size(50.dp, 30.dp)) { val r = size.height / 2
            drawRoundRect(lerp(inks.dark, inks.light, k), cornerRadius = CornerRadius(r)); drawCircle(lerp(inks.soft, inks.dark, k), r - 5.dp.toPx(), Offset(r + (size.width - 2 * r) * k, r)) }
    }
}

/** A switch for one kind of notification. Android has to allow them too, so it shows whether they really come. */
@Composable
internal fun Asked(name: String, says: String, on: Boolean, channel: String, model: WeatherModel, inks: Inks4, side: Dp = 16.dp, onFlip: (Boolean) -> Unit) {
    val context = LocalContext.current; val activity = LocalActivity.current; val owner = LocalLifecycleOwner.current; var allowed by remember { mutableStateOf(WeatherNotice.allowed(context, channel)) }; var before by remember { mutableStateOf(false) }
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = WeatherNotice.allowed(context, channel) } }
    fun explains() = activity?.shouldShowRequestPermissionRationale(POST_NOTIFICATIONS) == true
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = WeatherNotice.allowed(context, channel); if (allowed) { Notice.plan(context, model.settings); WeatherNotice.plan(context, model.settings) }
        if (!allowed && !before && !explains()) context.open(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) } // Android did not ask any more, so its own page has the switch
    Flip(name, says, on && allowed, inks, side) { now -> onFlip(now); if (now && !allowed) {
        if (Notice.allowed(context)) context.open(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)) // only this kind was turned off there
        else if (Build.VERSION.SDK_INT >= 33) { before = explains(); ask.launch(POST_NOTIFICATIONS) } // Android 12 and older allow them with no question
        else context.open(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) } }
}

/** The new version: what is in it, and the one step that comes next. As a card over the scene it has [onLater] instead of the way to say no for good. */
@Composable
internal fun News(updates: Updates, inks: Inks4, modifier: Modifier = Modifier.padding(top = 12.dp), onLater: (() -> Unit)? = null) {
    val state = updates.state; val r = when (state) { is State.Found -> state.release; is State.Loading -> state.release; is State.Ready -> state.release; else -> return }
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; var allowed by remember { mutableStateOf(true) }
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = Install.allowed(context) } } // may have changed while in Android's settings
    Column(modifier.fillMaxWidth().clip(CARD).background(inks.raised).then(if (onLater != null) Modifier.verticalScroll(rememberScrollState()) else Modifier).animateContentSize().padding(18.dp)) {
        Say("Skymere ${r.version} is here", 20.sp, inks.light, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, strong = true)
        Say("You have ${BuildConfig.VERSION_NAME}" + if (r.size > 0) ". The download is ${"%.1f".format(java.util.Locale.ROOT, max(.1, r.size / 1e6))} MB." else ".", 14.sp, inks.quiet)
        val notes = remember(r) { plain(r.notes) }
        if (notes.isNotEmpty()) { Spacer(Modifier.height(12.dp)); Say(notes, 15.sp, inks.light, lines = if (onLater != null) 6 else 10) }
        if (onLater != null) Spacer(Modifier.height(16.dp)) else Say("Read more on GitHub", 14.sp, inks.quiet, Modifier.clip(BUTTON).clickable(role = Role.Button) { context.web(if (r.page.startsWith("$HOME/")) r.page else "$HOME/releases") }.heightIn(min = 48.dp).wrapContentHeight())
        val trouble = (state as? State.Found)?.says ?: if (state is State.Ready && !allowed) "Android asks you to allow this once. Switch it on, then come back here." else null
        if (trouble != null) Say(trouble, 15.sp, inks.light, Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        when (state) {
            is State.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(8.dp).semantics { contentDescription = "Downloading"; progressBarRangeInfo = ProgressBarRangeInfo(state.part, 0f..1f) }.drawBehind { val c = CornerRadius(size.height / 2)
                    drawRoundRect(inks.dark, cornerRadius = c); drawRoundRect(inks.light, size = Size(max(size.height, size.width * state.part), size.height), cornerRadius = c) })
                Spacer(Modifier.width(14.dp)); Press("Stop", inks) { updates.stop() }
            }
            is State.Ready -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Fill(if (allowed) "Install" else "Allow", inks) { if (updates.whole()) if (if (allowed) !Install.open(context, state.file) else !Install.ask(context)) Toast.makeText(context, "Couldn't open Android's installer", Toast.LENGTH_SHORT).show() }; if (onLater != null) Press("Later", inks, onClick = onLater) }
            is State.Found -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Fill(if (state.says == null) "Download" else "Try again", inks) { updates.fetch() }; if (onLater != null) Press("Later", inks, onClick = onLater) else Press("Skip this version", inks) { updates.skip() } }
            else -> {}
        }
    }
}
/** Release notes without their markup, up to the first line drawn across, below which only the install steps follow. */
internal fun plain(notes: String) = notes.replace(Regex("(?s)```.*?```"), "").substringBefore("\n---").lines().map { l -> l.trim().replace(Regex("^#+\\s*"), "").replace(Regex("^[-*]\\s+"), "• ").replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1").replace("**", "").replace("`", "") }
    .filter { !it.startsWith("<") }.joinToString("\n").replace(Regex("\n{2,}"), "\n").trim()

@Composable
internal fun Fill(text: String, inks: Inks4, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.clip(CircleShape).background(inks.light).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 24.dp), Alignment.Center) { Say(text, 16.sp, inks.dark, strong = true, lines = 1) }

@Composable
private fun About(updates: Updates?, inks: Inks4, onWelcome: () -> Unit, onNews: () -> Unit, onCredits: () -> Unit) {
    val context = LocalContext.current; val tile = lerp(inks.dark, inks.mid, .42f)
    Column(Modifier.fillMaxWidth().clip(ABOUT).background(inks.card).border(1.dp, inks.edge, ABOUT).padding(horizontal = 18.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).border(1.5.dp, inks.light.copy(alpha = .36f), RoundedCornerShape(22.dp))) { for (layer in listOf(R.drawable.ic_background, R.drawable.ic_foreground)) Image(painterResource(layer), null, Modifier.fillMaxSize().scale(1.5f), contentScale = ContentScale.Crop, colorFilter = if (LocalGrey.current) GREYS else null) }
        Spacer(Modifier.height(16.dp)); Say("Skymere", 28.sp, inks.light, Modifier.semantics { heading() }, strong = true, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp)); Say("The day's weather over a little lake.", 16.sp, inks.quiet, align = TextAlign.Center)
        Spacer(Modifier.height(14.dp)); Say("Made by Biplov", 17.sp, inks.light, strong = true, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp)); Say("Free, no ads or sign-ups.", 15.sp, inks.quiet, Modifier.padding(horizontal = 8.dp), align = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((sign, name, go) in listOf(Triple(Sign.GITHUB, "GitHub repository") { context.web(HOME) }, Triple(Sign.MAIL, "Email") { context.mail() }))
                Box(Modifier.weight(1f).height(56.dp).clip(BUTTON).background(tile).border(1.dp, inks.edge, BUTTON).clickable(role = Role.Button) { go() }.semantics { contentDescription = name }, Alignment.Center) { Line(sign, inks.light, width = 24.dp) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(BUTTON).background(inks.raised).border(1.dp, inks.light.copy(alpha = .24f), BUTTON).clickable(role = Role.Button, onClickLabel = "Open in the browser") { context.web(COFFEE) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(Sign.CUP, inks.light, width = 28.dp)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Say("Support development", 16.sp, inks.light, strong = true, align = TextAlign.Center); Say("Buy me a coffee on Ko-fi", 14.sp, inks.quiet, align = TextAlign.Center) }
            Box(Modifier.size(28.dp), Alignment.CenterEnd) { Line(Sign.OUT, inks.quiet, width = 18.dp) }
        }
        Box(Modifier.padding(horizontal = 6.dp, vertical = 14.dp).fillMaxWidth().height(1.dp).background(inks.edge))
        if (updates != null) {
            val s = updates.state; val busy = s is State.Looking
            Entry(Sign.LOAD, "Check for updates", when (s) { State.Idle -> "Version ${BuildConfig.VERSION_NAME}, from GitHub releases"; State.Looking -> "Checking..."; State.Newest -> "You have the newest version, ${BuildConfig.VERSION_NAME}"; is State.Failed -> s.says
                is State.Found -> "Version ${s.release.version} is available"; is State.Loading -> "Downloading version ${s.release.version}"; is State.Ready -> "Version ${s.release.version} is ready to install" }, tile, inks, busy) { updates.look(true) }
            Spacer(Modifier.height(10.dp))
        }
        Entry(Sign.PLAY, "How it works", "See the welcome page again", tile, inks, onClick = onWelcome)
        Spacer(Modifier.height(10.dp))
        Entry(Sign.STAR, "What's new", "What version ${BuildConfig.VERSION_NAME} brought", tile, inks, onClick = onNews)
        Spacer(Modifier.height(10.dp))
        Entry(Sign.CODE, "Licenses and privacy", "Credits, libraries and what leaves your phone", tile, inks, onClick = onCredits)
    }
}

/** A wide button with a sign, a name and a line about it. */
@Composable
private fun Entry(sign: Sign, name: String, says: String, fill: Color, inks: Inks4, busy: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(BUTTON).background(fill).border(1.dp, inks.edge, BUTTON).clickable(enabled = !busy, role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(sign, inks.light, Modifier.graphicsLayer { alpha = if (busy) .4f else 1f }, width = 22.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Say(name, 16.sp, inks.light, strong = true); Say(says, 14.sp, inks.quiet, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Line(Sign.NEXT, inks.quiet)
    }

@Composable
private fun Credits(inks: Inks4) {
    val context = LocalContext.current
    @Composable fun note(title: String, says: String, url: String? = null) =
        Row(Modifier.fillMaxWidth().then(if (url != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open the website") { context.web(url) } else Modifier).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Say(title, 16.sp, inks.light, strong = true); Say(says, 14.sp, inks.quiet) }
            if (url != null) Line(Sign.OUT, inks.quiet, Modifier.padding(start = 12.dp), width = 16.dp)
        }
    Label("What leaves your phone", inks); Card(inks) {
        note("The weather", "Open-Meteo receives your searches and the position of your cities. Widgets and the live wallpaper ask about once an hour, also while the app is closed.")
        Divide(inks); note("The city you are in", "Only if you allow it, your location is used, rounded to about a kilometre, and Android's address service turns it into a name. Otherwise GeoJS is asked which city your internet connection is in.")
        Divide(inks); note("New versions", "GitHub is asked once a day whether there is a newer Skymere, unless you switch that off. With notifications on, also while the app is closed.")
        Divide(inks); note("Nothing else", "No ads, no sign-ups, no tracking.", "$HOME/blob/main/PRIVACY.md")
    }
    Label("Skymere", inks); Card(inks) {
        note("Copyright 2026 Biplov", "The app's own code is under the Apache License 2.0.", "https://www.apache.org/licenses/LICENSE-2.0")
        Divide(inks); note("Lake scene", "Adapted from \"Pixel weather\" by Aaditya Chowdhury, used under the chatcn License. The Apache License does not cover those parts.", "https://chatcn.dev/docs/components/pixel-weather")
    }
    Label("Weather and places", inks); Card(inks) {
        note("Open-Meteo.com", "Weather and land data, CC BY 4.0", "https://open-meteo.com/")
        Divide(inks); note("Copernicus Atmosphere Monitoring Service", "Air quality from the CAMS ENSEMBLE data provider, by way of Open-Meteo.com", "https://atmosphere.copernicus.eu/")
        Divide(inks); note("GeoNames", "Place names, CC BY 4.0", "https://www.geonames.org/")
        Divide(inks); note("GeoJS", "City of an internet connection", "https://www.geojs.io/")
    }
    Label("Font and libraries", inks); Card(inks) {
        note("Instrument Sans", "SIL Open Font License 1.1. Copyright 2022 The Instrument Sans Project Authors", "https://github.com/Instrument/instrument-sans")
        Divide(inks); note("Jetpack Compose and AndroidX", "Apache License 2.0. The Android Open Source Project", "https://developer.android.com/jetpack/androidx")
        Divide(inks); note("Kotlin and kotlinx.coroutines", "Apache License 2.0. JetBrains s.r.o. and contributors", "https://kotlinlang.org/")
    }
}
