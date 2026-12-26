package com.biplov.skymere.widget

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.ui.*
import java.io.File

/** Asks which city a widget should show, when it is placed and whenever it is set up again. */
class WidgetSetup : ComponentActivity() {
    private val model: WeatherModel by viewModels { viewModelFactory { initializer { WeatherModel(Store(File(applicationContext.filesDir, "weather")), Service(), device = Here(applicationContext)::place, keep = false) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(EXTRA_APPWIDGET_ID, 0); val answer = Intent().putExtra(EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, answer); if (id == 0) return finish() // leaving without a choice places no widget
        model.phone = phoneUnits(this)
        setContent { WhichCity(model, "Which city should this widget show?") { Widgets.choose(applicationContext, id, it); setResult(RESULT_OK, answer); finish() } }
    }
}

/** The saved cities and the search on a page of their own, under the question [asks]. [seek] puts the cursor into the search. */
@Composable
internal fun WhichCity(model: WeatherModel, asks: String, seek: Boolean = false, grey: Boolean = model.settings.grey, onChoose: (Place) -> Unit) = CompositionLocalProvider(LocalGrey provides grey) {
    val inks = remember { val p = model.current; val f = p?.let(model::forecast); Inks4(SceneMotion(if (p == null) Sample.greeting else sceneOf(p, f, model.now), hourNow(model)).palette(grey)) }
    val context = LocalContext.current; val before = remember { model.visit }
    LaunchedEffect(model.visit) { if (model.visit != before) model.current?.let(onChoose) } // the city the user is in has been found
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.find() }
    Box(Modifier.fillMaxSize().background(lerp(inks.dark, inks.mid, .3f)).safeDrawingPadding().padding(horizontal = 24.dp), Alignment.TopCenter) {
        Column(Modifier.width(292.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.3f))) { // as wide as the list
            BasicText(asks, Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 20.dp).semantics { heading() }, TextStyle(inks.light, 24.sp, FontWeight.Medium, fontFamily = Sans, lineHeight = 30.sp))
            CityMenu(model, inks, true, { 1f }, false, null, seek = seek, onNear = { if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) model.find() else ask.launch(ACCESS_COARSE_LOCATION) }, onOpen = onChoose)
        }
    }
}
