package com.biplov.skymere

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.*
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import com.biplov.skymere.ui.App
import com.biplov.skymere.ui.SceneScreen
import com.biplov.skymere.ui.hourNow
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files
import java.time.Duration

/** Takes over a minute, because the test tool never comes to rest while a lazy list scrolls. Kept apart from ScreenDump so that both can run at once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScrollDump : ScreenTest() {
    /** A row held at the lower edge must take a list along that is too long for the screen. */
    @Test fun draggingScrollsALongList() {
        val m = model(5); val a = app(m, SIDE); row("Mumbai").performTouchInput { down(center) }; ui.mainClock.advanceTimeBy(700); settle()
        val far = with(ui.density) { 40.dp.toPx() }; repeat(12) { row("Mumbai").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, far)) }; settle() }; save("longdrag", a)
        row("Mumbai").performTouchInput { up() }; settle(); assertEquals("Mumbai", m.places.last().name)
    }
}
