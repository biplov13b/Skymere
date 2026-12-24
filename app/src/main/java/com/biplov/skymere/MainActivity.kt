package com.biplov.skymere

import android.graphics.Color
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.biplov.skymere.data.Here
import com.biplov.skymere.data.Service
import com.biplov.skymere.data.Store
import com.biplov.skymere.data.Units
import com.biplov.skymere.data.Wind
import com.biplov.skymere.ui.App
import com.biplov.skymere.update.Install
import com.biplov.skymere.update.Updates
import java.io.File

class MainActivity : ComponentActivity() {
    private val model: WeatherModel by viewModels { viewModelFactory { initializer { WeatherModel(Store(File(applicationContext.filesDir, "weather")), Service(), device = Here(applicationContext)::place) } } }

    private val updates: Updates by viewModels { viewModelFactory { initializer { val c = applicationContext
        Updates(File(c.filesDir, "update.json"), File(c.cacheDir, "update"), BuildConfig.VERSION_NAME, BuildConfig.REPO, { Install.fits(c, it) }) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        setContent { App(model, updates) }
    }
    override fun onStart() { super.onStart(); model.phone = phoneUnits(); model.resume(); if (model.settings.updates) updates.daily() }
    /** What is usual where the phone's language and region say it is. */
    private fun phoneUnits(): Units {
        val system = LocaleData.getMeasurementSystem(ULocale.getDefault()); val us = system == LocaleData.MeasurementSystem.US; val miles = us || system == LocaleData.MeasurementSystem.UK
        return Units(us, DateFormat.is24HourFormat(this), if (miles) Wind.MPH else Wind.KMH, us, miles)
    }
    override fun onStop() { model.pause(); super.onStop() }
}
