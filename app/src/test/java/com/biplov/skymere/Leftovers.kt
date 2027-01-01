package com.biplov.skymere

import android.view.Choreographer
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlin.coroutines.ContinuationInterceptor

/**
 * Compose has one queue for the main thread, and it lives as long as the process. Robolectric empties the main thread between tests, so when a test ends
 * with something still in that queue its wake-up call is lost: the queue counts on it and never asks again, and later tests wait for ever.
 * This does what the lost call would have done. To be called before anything else when a test begins.
 */
internal fun finishLeftovers() {
    val queue = AndroidUiDispatcher.Main[ContinuationInterceptor]!!; val type = AndroidUiDispatcher::class.java
    fun field(name: String) = type.getDeclaredField(name).apply { isAccessible = true }
    val call = field("dispatchCallback").get(queue)
    val now = field("scheduledTrampolineDispatch").getBoolean(queue)
    if (now) (call as Runnable).run()
    if (field("scheduledFrameDispatch").getBoolean(queue)) (call as Choreographer.FrameCallback).doFrame(System.nanoTime())
}
