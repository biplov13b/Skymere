package com.biplov.skymere.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.biplov.skymere.scene.SceneMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The week sliding up over the scene. It follows the finger and comes to rest either closed or [open]. */
@Stable
class Lift(private val scope: CoroutineScope, private val motion: SceneMotion, open: Boolean) : NestedScrollConnection {
    private var place by mutableFloatStateOf(if (open) 1f else 0f)
    /** 0 is closed, 1 is open. */
    var at: Float get() = place; private set(v) { place = v.coerceIn(0f, 1f); motion.rise = place }
    /** Where it rests, or is heading. */
    var open by mutableStateOf(open); private set
    /** Anything of it to be seen. Changes only at the ends, so it is cheap to watch. */
    val there by derivedStateOf { place > 0f }
    /** Pixels between closed and open, and pixels a second that count as a flick. */
    var travel = 1f; var flick = 1000f
    private var job: Job? = null
    init { motion.rise = place }

    /** A finger has caught it on its way. */
    fun hold() { job?.cancel() }
    fun by(dy: Float) { hold(); at = place - dy / travel }
    /** [speed] in pixels a second, downwards. A flick decides, otherwise an eighth of the way is enough. */
    fun letGo(speed: Float) = go(if (speed < -flick) true else if (speed > flick) false else if (open) place > .88f else place > .12f, -speed / travel)
    fun show(on: Boolean) { if (on != open || place != (if (on) 1f else 0f)) go(on, 0f) }
    private fun go(on: Boolean, speed: Float) {
        hold(); open = on; val to = if (on) 1f else 0f
        job = scope.launch { animate(place, to, speed, spring(Spring.DampingRatioNoBouncy, 340f, .0005f)) { x, _ -> at = x }; at = to }
    }

    // A finger on the page: it opens fully before its content scrolls, and comes down once the content is back at its top.
    private fun take(dy: Float): Offset { val from = place; by(dy); return Offset(0f, (from - place) * travel) }
    override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (source == NestedScrollSource.UserInput && place < 1f) take(available.y) else Offset.Zero
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (source == NestedScrollSource.UserInput && available.y > 0) take(available.y) else Offset.Zero
    override suspend fun onPreFling(available: Velocity) = if (place > 0f && place < 1f) { letGo(available.y); available } else Velocity.Zero
}

@Composable
fun rememberLift(motion: SceneMotion): Lift { val scope = rememberCoroutineScope(); return rememberSaveable(motion, saver = Saver({ it.open }, { Lift(scope, motion, it) })) { Lift(scope, motion, false) } }
