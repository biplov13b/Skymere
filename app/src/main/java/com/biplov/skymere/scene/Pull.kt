package com.biplov.skymere.scene

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Pulling the picture down asks for new weather. The finger presses the hour bars down, they run in a wave while the app asks, and then they grow to their new heights.
 * The finger and the answer come from the interface thread, [step] from the drawing thread. Lengths are in cells.
 */
class Pull {
    private enum class State { REST, HELD, ASKING, GROWING }
    @Volatile private var state = State.REST
    /** How far it has been pulled. The further it is, the less it gives. */
    @Volatile private var off = 0.0
    private var speed = 0.0
    /** Seconds since it asked, or since the answer came. */
    @Volatile private var time = 0.0
    /** Nothing moves by itself, for people who turn animations off. It still follows the finger. */
    @Volatile var still = false

    /** False from asking until the bars stand again: one question at a time. */
    val free get() = state == State.REST || state == State.HELD
    /** Letting go now asks. */
    val ready get() = state == State.HELD && off >= READY
    /** How many rows the name, the weather and the temperature have come down with it. */
    val drop get() = floor(off * GIVE + .5).toInt()
    val busy get() = if (still) state == State.HELD else state != State.REST || off != 0.0
    /** The way a finger has to go to pull it as far as it is, so that it can be caught on its way back. */
    val travel get() = -EASE * ln(1 - (off / MOST).coerceAtMost(.99))
    /** The same as long as it looks the same. */
    val key get() = "$state $off $time"

    /** The finger has gone [by] cells down. */
    @Synchronized fun hold(by: Double) { if (!free) return; state = State.HELD; speed = 0.0; off = if (by <= 0) 0.0 else MOST * (1 - exp(-by / EASE)) }
    /** The finger has left. True when that asks for new weather, which it never does without [ok]. */
    @Synchronized fun letGo(ok: Boolean = true): Boolean { if (state != State.HELD) return false; val asks = ok && ready; begin(if (asks) State.ASKING else State.REST); return asks }
    /** Asks without a finger. False when it is asking already. */
    @Synchronized fun ask(): Boolean { if (state != State.REST) return false; begin(State.ASKING); return true }
    /** The answer is there, whether it is new weather or not. */
    @Synchronized fun answered() { if (state == State.ASKING) begin(if (still) State.REST else State.GROWING) }
    /** Another city has come, or the week. */
    @Synchronized fun end() { letGo(false); answered() }
    private fun begin(s: State) { state = s; time = 0.0; if (still) off = 0.0 }

    @Synchronized fun step(seconds: Double) {
        if (state == State.REST && off == 0.0) return
        time += seconds; if (state == State.GROWING && time >= GROWS || still && state == State.GROWING) begin(State.REST)
        if (state == State.HELD) return
        if (still) { off = 0.0; speed = 0.0; return }
        val k = if (state == State.ASKING) 320.0 else 210.0; var left = seconds
        while (left > 1e-9) { val dt = minOf(left, 1 / 240.0); left -= dt; speed += (-k * off - 2 * sqrt(k) * speed) * dt; off += speed * dt }
        if (off < .05) { off = 0.0; speed = 0.0 }
    }

    private val press get() = (off / READY).coerceIn(0.0, 1.0)
    /** How high bar [i] stands now, [high] being its full height. */
    fun bar(i: Int, high: Double) = when (state) {
        State.REST, State.HELD -> if (off == 0.0) high else high * (1 - press)
        State.ASKING -> if (still) 0.0 else (time / .25).coerceAtMost(1.0) * (crest(i, 0.0) + crest(i, .5))
        // One after the other, each a little too far and back.
        State.GROWING -> { val k = ((time - i * .013) / .42).coerceIn(0.0, 1.0) - 1; if (k <= -1) 0.0 else high * (1 + 2.2 * k * k * k + 1.2 * k * k) }
    }
    /** One of two crests that run from left to right, a round in [ROUND] seconds. */
    private fun crest(i: Int, behind: Double): Double { val p = (time / ROUND + behind) % 1 * 31 - 3; return 5.4 * exp(-(i - p) * (i - p) * .28) }
    /** How far the marker has been pressed down with the bars. */
    val sink get() = floor(4 * (when (state) { State.ASKING -> 1.0; State.GROWING -> 1 - time / GROWS; else -> press }).coerceIn(0.0, 1.0) + .5).toInt()

    companion object {
        /** How far it can be pulled at most, and from where letting go asks. */
        private const val MOST = 72.0; const val READY = 42.0
        private const val EASE = 112.0; private const val GIVE = .4; private const val ROUND = .95
        /** Seconds until the last bar stands. */
        const val GROWS = .75
    }
}
