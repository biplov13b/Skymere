package com.biplov.skymere.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.*
import com.biplov.skymere.data.Place.Companion.NOWHERE
import com.biplov.skymere.scene.Light
import com.biplov.skymere.scene.clockTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CORNER = 24.dp
private val ROW = RoundedCornerShape(16.dp)

/** The part of the menu that is open: at [k] 0 a small piece under the name, at 1 all of it. */
private fun opening(k: Float, size: Size, corner: Float) = RoundRect(0f, 0f, lerp(size.width * .5f, size.width, k), lerp(size.height * .12f, size.height, k), CornerRadius(corner))
private class Opening(private val k: Float, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(opening(k, size, corner))
}

private sealed interface Found { data object Idle : Found; data object Looking : Found; class Some(val list: List<Place>) : Found; class Failed(val why: Trouble) : Found }

/**
 * The small city menu that drops from the city's name: saved cities at first, matches while typing. [unfold] runs from 0 to 1.
 * Holding a city starts [editing], where each city is a box with a cross on its corner. Only Done or closing ends that. Without [onEdit] the list can only be chosen from.
 * [seek] puts the cursor into the search.
 */
@Composable
fun CityMenu(model: WeatherModel, inks: Inks4, open: Boolean, unfold: () -> Float, editing: Boolean, onEdit: ((Boolean) -> Unit)?, seek: Boolean = false, onNear: () -> Unit, onOpen: (Place) -> Unit) {
    val focus = LocalFocusManager.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { model.forgetRemoved() } }
    LaunchedEffect(open) { if (open) model.refreshAll() }
    LaunchedEffect(model.removed) { if (model.removed != null) { delay(7000); model.forgetRemoved() } }
    LaunchedEffect(model.places.isEmpty()) { if (model.places.isEmpty()) onEdit?.invoke(false) }
    val field = remember { FocusRequester() }; LaunchedEffect(seek) { if (seek) field.requestFocus() }
    var typed by rememberSaveable { mutableStateOf("") }; var attempt by remember { mutableIntStateOf(0) }; var found by remember { mutableStateOf<Found>(Found.Idle) }
    LaunchedEffect(typed.trim(), attempt) {
        if (typed.trim().length < 2) { found = Found.Idle; return@LaunchedEffect }
        delay(300)
        val slow = launch { delay(700); found = Found.Looking } // a quick answer replaces the old list without a blink
        val answer = try { Found.Some(model.search(typed)) } catch (e: ServiceException) { Found.Failed(e.trouble) }
        slow.cancel(); found = answer
    }
    val body = TextStyle(inks.light, 17.sp, fontFamily = Sans); val small = TextStyle(inks.soft, 14.sp, fontFamily = Sans)

    // The lifted row follows the finger: [top] is where its upper edge should be, whatever the rows around it do.
    val list = rememberLazyListState(); var lifted by remember { mutableStateOf<Long?>(null) }; var top by remember { mutableFloatStateOf(0f) }; var settling by remember { mutableStateOf<Job?>(null) }
    fun row(id: Long?) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
    fun lift(p: Place) { val own = row(p.id) ?: return; settling?.cancel(); top = own.offset.toFloat(); lifted = p.id }
    /** Moves the lifted row, and changes places with the one whose middle it has passed. */
    fun pull(dy: Float) {
        top += dy; val own = row(lifted) ?: return; val middle = top + own.size / 2f
        val other = list.layoutInfo.visibleItemsInfo.firstOrNull { r -> r.key != lifted && model.places.any { it.id == r.key } && middle >= r.offset && middle <= r.offset + r.size } ?: return
        if (if (other.offset > own.offset) middle < other.offset + other.size / 2f else middle > other.offset + other.size / 2f) return
        val p = model.places.firstOrNull { it.id == lifted } ?: return; val to = model.places.indexOfFirst { it.id == other.key }
        // Keeps the list still when the row at its top is one of the two.
        if (own.index == list.firstVisibleItemIndex || other.index == list.firstVisibleItemIndex) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        model.moveTo(p, to); if (model.settings.ticks) view.tick()
    }
    fun drop() {
        val id = lifted ?: return
        settling = scope.launch { animate(0f, 1f, animationSpec = tween(180)) { k, _ -> row(id)?.let { top += (it.offset - top) * k } }; lifted = null }
    }
    // Held against the upper or lower edge, a row takes a long list along.
    val step = with(LocalDensity.current) { 5.dp.toPx() }
    val push by remember { derivedStateOf { val own = row(lifted); val area = list.layoutInfo; if (own == null) 0 else if (top < area.viewportStartOffset - 2) -1 else if (top + own.size > area.viewportEndOffset + 2) 1 else 0 } }
    LaunchedEffect(push) { while (push != 0) { withFrameNanos {}; if (list.scrollBy(push * step) == 0f) break; pull(0f) } }

    val roomy = LocalDensity.current.fontScale.coerceIn(1f, 1.3f); val wide by animateDpAsState((if (editing) 304.dp else 292.dp) * roomy, tween(220), label = "width")
    Column(Modifier.width(wide).then(if (open) Modifier else Modifier.clearAndSetSemantics {})) { // once it is closing, only the name speaks
        Box(Modifier.weight(1f, fill = false).heightIn(max = 620.dp).graphicsLayer { val k = unfold(); alpha = (k / .2f).coerceIn(0f, 1f); translationY = (k - 1) * 10.dp.toPx(); shape = Opening(k, CORNER.toPx()); clip = true }
            .background(inks.dark).animateContentSize(spring(Spring.DampingRatioNoBouncy, 500f)).pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }) {
            Column(Modifier.padding(8.dp)) {
                if (editing) Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Edit cities", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Edit cities. Drag to reorder." }, body.copy(fontWeight = FontWeight.Medium))
                    Chip("Done", inks.light, inks.dark, Modifier.padding(end = 6.dp)) { onEdit?.invoke(false) }
                } else BasicTextField(typed, { typed = it.take(80) }, Modifier.fillMaxWidth().focusRequester(field).semantics { contentDescription = "Search for a city" }, textStyle = body, singleLine = true, cursorBrush = SolidColor(inks.light),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); attempt++ }),
                    decorationBox = { words ->
                        Row(Modifier.heightIn(min = 50.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Line(Sign.SEARCH, inks.light, Modifier.padding(end = 13.dp))
                            Box(Modifier.weight(1f)) { if (typed.isEmpty()) BasicText("Search", style = body); words() }
                            if (typed.isNotEmpty()) Box(Modifier.size(48.dp).clickable(onClickLabel = "Clear", role = Role.Button) { typed = "" }.semantics { contentDescription = "Clear" }, Alignment.Center) { Line(Sign.CROSS, inks.soft) }
                        }
                    })
                Rule(inks)
                LazyColumn(Modifier.weight(1f, fill = false), list) {
                    val f = found
                    if (editing || f == Found.Idle) items(model.places, key = { it.id }) { p ->
                        val up = lifted == p.id
                        CityRow(model, p, inks, editing, up, onEdit != null, if (up) Modifier.zIndex(1f).graphicsLayer {
                            val own = row(p.id) ?: return@graphicsLayer; val area = list.layoutInfo
                            translationY = top.coerceIn(area.viewportStartOffset.toFloat(), maxOf(area.viewportStartOffset, area.viewportEndOffset - own.size).toFloat()) - own.offset
                        } else Modifier.animateItem(), if (onEdit == null) Modifier else Modifier.pointerInput(p.id) {
                            detectDragGesturesAfterLongPress({ focus.clearFocus(); if (model.settings.ticks) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); lift(p); onEdit(true) }, ::drop, ::drop) { e, d -> e.consume(); pull(d.y) }
                        }, Modifier.pointerInput(p.id) { detectDragGestures({ lift(p) }, ::drop, ::drop) { e, d -> e.consume(); pull(d.y) } }, { model.remove(p) }) { if (!editing) { focus.clearFocus(); onOpen(p) } }
                    }
                    else when (f) {
                        Found.Idle -> {}
                        Found.Looking -> item { BasicText("Looking...", Modifier.padding(12.dp), small) }
                        is Found.Failed -> item { Column(Modifier.padding(12.dp)) { BasicText(f.why.says + ".", style = body); Spacer(Modifier.height(12.dp)); Press("Try again", inks) { attempt++ } } }
                        is Found.Some -> if (f.list.isEmpty()) item { BasicText("No city found with that name. Check the spelling, or try a bigger town nearby.", Modifier.padding(12.dp), body) }
                            else items(f.list, key = { "found ${it.id}" }) { p ->
                                Row(Modifier.fillMaxWidth().clip(ROW).clickable(role = Role.Button) { focus.clearFocus(); onOpen(p) }.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) { BasicText(p.name, style = body); if (p.where.isNotEmpty()) BasicText(p.where, style = small) }
                                    if (model.saved(p)) BasicText("Saved", style = small)
                                }
                            }
                    }
                }
                if (model.places.isNotEmpty() || found != Found.Idle) Rule(inks)
                Near(model, inks, body) { focus.clearFocus(); onEdit?.invoke(false); onNear() }
            }
            // A faint edge that travels with the opening.
            Box(Modifier.matchParentSize().drawBehind {
                val o = opening(unfold(), size, CORNER.toPx()); val pen = 1.dp.toPx()
                drawRoundRect(inks.light.copy(alpha = .14f), Offset(pen / 2, pen / 2), Size(o.width - pen, o.height - pen), CornerRadius(o.topLeftCornerRadius.x - pen / 2), style = Stroke(pen))
            })
        }
        model.removed?.let { (_, p) ->
            Row(Modifier.padding(top = 10.dp).graphicsLayer { alpha = unfold() }.clip(CircleShape).background(inks.dark).border(1.dp, inks.light.copy(alpha = .14f), CircleShape).heightIn(min = 50.dp).padding(start = 18.dp, end = 7.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                BasicText("${p.name} removed", Modifier.weight(1f, fill = false).padding(end = 14.dp), body.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Chip("Undo", lerp(inks.dark, inks.light, .18f), inks.light) { model.undoRemove() }
            }
        }
    }
}

@Composable
private fun Rule(inks: Inks4) = Box(Modifier.padding(horizontal = 12.dp, vertical = 7.dp).fillMaxWidth().height(1.dp).background(inks.light.copy(alpha = .18f)))

/** Goes to the city the user is in. The pin breathes while looking. */
@Composable
private fun Near(model: WeatherModel, inks: Inks4, style: TextStyle, onClick: () -> Unit) {
    val busy = model.loading(NOWHERE); val glow = if (busy) rememberInfiniteTransition(label = "near").animateFloat(1f, .3f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "glow") else null
    Row(Modifier.fillMaxWidth().clip(ROW).clickable(enabled = !busy, role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(Sign.PIN, inks.light, Modifier.padding(end = 13.dp).graphicsLayer { alpha = glow?.value ?: 1f })
        BasicText(if (busy) AnnotatedString("Finding your city...") else buildAnnotatedString {
            append(if (model.trouble(NOWHERE) == null) "City I'm in " else "Couldn't find it "); withStyle(SpanStyle(inks.soft, 15.sp)) { append(if (model.trouble(NOWHERE) == null) "(auto-detect)" else "(try again)") }
        }, style = style)
    }
}

/** One saved city. While editing it is a box with a handle and, on its corner, a cross. */
@Composable
private fun CityRow(model: WeatherModel, p: Place, inks: Inks4, editing: Boolean, up: Boolean, editable: Boolean, place: Modifier, hold: Modifier, grip: Modifier, onRemove: () -> Unit, onOpen: () -> Unit) {
    val units = model.units; val clock24 = units.clock24
    val forecast = model.forecast(p); val today = forecast?.today(model.now); val scene = remember(p, forecast, today, units.fahrenheit) { sceneOf(p, forecast, model.now, fahrenheit = units.fahrenheit) }
    val time = forecast?.local(model.now); val hour = time?.hour ?: 0; val exact = time?.let { it.hour + it.minute / 60.0 } ?: 0.0
    val temp = if (scene.known) scene.day.hours[hour].temp else null
    val said = if (time != null && temp != null) "${clockTime(exact, clock24)}, ${scene.day.label(hour.toDouble(), clock24)}" else if (model.loading(p)) "Getting the weather" else model.trouble(p)?.says ?: "No recent weather"
    val at = model.places.indexOfFirst { it.id == p.id }; val here = model.current?.id == p.id
    val spoken = listOfNotNull(p.name, temp?.let { "$it ${units.degrees}" }, said, if (here) "showing now" else null).joinToString(", ")
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    val boxed by animateFloatAsState(if (editing) 1f else 0f, tween(200), label = "boxed"); val raised by animateFloatAsState(if (up) 1f else 0f, tween(140), label = "raised")
    // Warms up while it is held, so it is plain that holding does something.
    val fill by animateColorAsState(if (up) lerp(inks.dark, inks.mid, .75f) else if (editing) lerp(inks.dark, inks.mid, .45f) else if (pressed) lerp(inks.dark, inks.light, .24f) else if (here) lerp(inks.dark, inks.light, .13f) else inks.dark, tween(if (pressed) 350 else 180), label = "fill")
    Box(place.fillMaxWidth()) {
        Row(Modifier.padding(start = 2.dp * boxed, top = 9.dp * boxed, end = 9.dp * boxed, bottom = 1.dp * boxed).fillMaxWidth().graphicsLayer { scaleX = 1 + .03f * raised; scaleY = scaleX; shadowElevation = 10.dp.toPx() * raised; shape = ROW; clip = true }
            .background(fill).border((1.5f + .5f * raised).dp, inks.light.copy(alpha = boxed), ROW)
            .clickable(touch, null, enabled = !editing, role = Role.Button, onClick = onOpen).then(hold)
            .clearAndSetSemantics {
                contentDescription = spoken; role = Role.Button; onClick("Open") { onOpen(); true }
                if (editable) customActions = listOf(CustomAccessibilityAction("Remove") { onRemove(); true }, CustomAccessibilityAction("Move up") { model.move(p, -1); true }, CustomAccessibilityAction("Move down") { model.move(p, 1); true }).filterIndexed { i, _ -> i == 0 || (if (i == 1) at > 0 else at < model.places.lastIndex) }
            }.heightIn(min = 50.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box((if (editing) grip else Modifier).size(44.dp, 50.dp), Alignment.Center) { if (editing) Line(Sign.GRIP, inks.light, width = 22.dp) else if (here) Line(Sign.TICK, inks.light) }
            BasicText(p.name, Modifier.weight(1f).padding(end = 8.dp), TextStyle(inks.light, 17.sp, fontFamily = Sans), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (temp != null) {
                val now = scene.day.hours[hour]; val night = scene.day.light == Light.SUN_STAYS_DOWN || scene.day.light == Light.ORDINARY && (exact < scene.day.sunrise || exact > scene.day.sunset)
                Pixels(weatherIcon(now.sky, night), inks.light, inks.soft)
            }
            BasicText(if (temp != null) "$temp°" else if (model.loading(p)) "..." else "--", Modifier.widthIn(min = 46.dp).padding(start = 6.dp), TextStyle(if (temp != null) inks.light else inks.soft, 17.sp, FontWeight.Medium, fontFamily = Sans, textAlign = TextAlign.End), maxLines = 1)
        }
        if (editing && !up) Box(Modifier.align(Alignment.TopEnd).size(44.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onRemove).semantics { contentDescription = "Remove ${p.name}" }, Alignment.TopEnd) {
            Box(Modifier.graphicsLayer { scaleX = boxed; scaleY = boxed }.size(26.dp).clip(CircleShape).background(inks.light), Alignment.Center) { Line(Sign.CROSS, inks.dark, width = 15.dp) }
        }
    }
}

/** A small filled button that looks light but is a fingertip tall. */
@Composable
private fun Chip(text: String, fill: Color, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick), Alignment.Center) {
        BasicText(text, Modifier.clip(CircleShape).background(fill).padding(horizontal = 17.dp, vertical = 8.dp), TextStyle(ink, 16.sp, FontWeight.Medium, fontFamily = Sans), maxLines = 1)
    }

/** A text button, at least a fingertip tall. */
@Composable
fun Press(text: String, inks: Inks4, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = CircleShape
    Box(modifier.clip(shape).clickable(role = Role.Button, onClick = onClick).border(1.5.dp, inks.light.copy(alpha = .4f), shape).heightIn(min = 48.dp).padding(horizontal = 20.dp), Alignment.Center) {
        BasicText(text, style = TextStyle(inks.light, 16.sp, FontWeight.Medium, fontFamily = Sans), maxLines = 1)
    }
}
