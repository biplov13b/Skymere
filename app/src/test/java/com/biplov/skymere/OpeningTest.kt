package com.biplov.skymere

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewParent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalInspectionMode
import com.biplov.skymere.ui.App
import com.biplov.skymere.ui.Launch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/** The opening gives way to the scene. Android only redraws what asks for it, so this looks at what would really be on the screen. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w320dp-h568dp-port-mdpi")
class OpeningTest {
    @Test fun theOpeningLeavesNothingBehind() {
        finishLeftovers(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)) // one frame at a time
        val m = model(1); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); var asked = true
        val home = object : FrameLayout(c.get()) { override fun onDescendantInvalidated(child: View, target: View) { asked = true; super.onDescendantInvalidated(child, target) }
            @Deprecated("Deprecated in Java") override fun invalidateChildInParent(l: IntArray?, d: android.graphics.Rect?): ViewParent? { asked = true; return super.invalidateChildInParent(l, d) } }
        home.addView(ComposeView(c.get()).apply { setContent { CompositionLocalProvider(LocalInspectionMode provides true) { App(m, null, Launch()) } } }); c.get().setContentView(home)
        fun look(): IntArray { val b = Bitmap.createBitmap(home.width, home.height, Bitmap.Config.ARGB_8888); home.draw(Canvas(b)); return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }
        val night = 0xFF08142A.toInt(); fun dots(p: IntArray) = p.count { it == night }
        fun frame() { Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        repeat(12) { frame() }; var screen = look(); assertTrue("the opening covers everything", dots(screen) > screen.size / 2); asked = false
        var clean = 0; var stale = 0; var part = 0
        for (i in 0 until 330) { // the scene is never ready here, so the opening waits four seconds for it
            frame(); if (asked) { screen = look(); asked = false } else if (i > 230 && !look().contentEquals(screen)) stale++
            val n = dots(screen); if (n == 0) clean++ else if (n < screen.size / 2) part++
        }
        println("OPENING dissolving $part, stale $stale, clean $clean"); assertTrue("it dissolves", part > 3)
        assertEquals("pictures that stayed on the screen after they were over", 0, stale); assertTrue("the opening went away", clean > 40); c.pause().stop().destroy()
    }
}
