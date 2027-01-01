package com.biplov.skymere

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.biplov.skymere.ui.App
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** Runs the screens on Android 10 (API 29) to catch calls that only exist on newer phones. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [29], qualifiers = PHONE)
class Port29Test {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun theAppDrawsOnAndroid10() {
        finishLeftovers()
        val m = model(2)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        a.setContent { CompositionLocalProvider(LocalInspectionMode provides true) { App(m) } }
        ui.waitForIdle()
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); ui.waitForIdle() }
        c.pause().stop().destroy()
    }

    @Test fun theFirstRunDrawsOnAndroid10() {
        finishLeftovers()
        val m = model(0, new = true)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        a.setContent { CompositionLocalProvider(LocalInspectionMode provides true) { App(m) } }
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        c.pause().stop().destroy()
    }

    @Test fun theActivityStartsOnAndroid10() {
        finishLeftovers()
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        c.pause().stop().destroy()
    }
}
