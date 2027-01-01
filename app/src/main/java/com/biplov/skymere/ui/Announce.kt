package com.biplov.skymere.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.biplov.skymere.R
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.update.Notice
import com.biplov.skymere.update.Updates
import kotlinx.coroutines.delay

private val SLIDE = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** A card over the bars that points out a new version, once for each. While [free] is false something else is on the screen, and it waits. */
@Composable
internal fun BoxScope.Announce(updates: Updates, free: Boolean, inks: () -> Inks4) {
    val here = free && updates.calls
    if (here) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { updates.heard() } }.clearAndSetSemantics {})
    BackHandler(here) { updates.heard() }
    AnimatedVisibility(here, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(340, easing = SLIDE)) { it } + fadeIn(tween(240)), exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(200))) {
        News(updates, remember { inks() }, Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp).widthIn(max = 480.dp).pointerInput(Unit) { detectTapGestures {} }, onLater = { updates.heard() })
    }
}

/** Asks for notifications, once, when the weather is on the screen and nothing else is. Android shows none before that is allowed. */
@Composable
internal fun Offer(model: WeatherModel, updates: Updates, free: Boolean) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Notice.plan(context, model.settings); WeatherNotice.plan(context, model.settings) }
    if (Build.VERSION.SDK_INT >= 33 && free && !updates.calls) LaunchedEffect(owner, updates) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { delay(2500); if (!Notice.allowed(context) && updates.mayAsk()) ask.launch(POST_NOTIFICATIONS) } }
}

/** Says that the app is looking for a new version by itself. Touches go through it. */
@Composable
internal fun BoxScope.Checking(on: Boolean) = AnimatedVisibility(on, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
    val grey = LocalGrey.current; val paper = if (grey) Color(0xFFF0F0F0) else Color(0xFFF3F0E8); val ink = if (grey) Color(0xFF2B2B2B) else Color(0xFF23303A)
    Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 24.dp, end = 24.dp, bottom = 48.dp).shadow(6.dp, CircleShape).background(paper, CircleShape).padding(start = 10.dp, top = 9.dp, end = 18.dp, bottom = 9.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        val greys = remember(grey) { if (grey) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null }
        Box(Modifier.size(24.dp).clip(CircleShape)) { for (layer in listOf(R.drawable.ic_background, R.drawable.ic_foreground)) Image(painterResource(layer), null, Modifier.fillMaxSize().scale(1.5f), colorFilter = greys) }
        Say("Checking for updates", 14.5.sp, ink)
    }
}
