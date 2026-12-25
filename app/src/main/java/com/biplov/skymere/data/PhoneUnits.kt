package com.biplov.skymere.data

import android.content.Context
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.text.format.DateFormat

/** What is usual where the phone's language and region say it is. */
fun phoneUnits(c: Context): Units {
    val system = LocaleData.getMeasurementSystem(ULocale.getDefault()); val us = system == LocaleData.MeasurementSystem.US; val miles = us || system == LocaleData.MeasurementSystem.UK
    return Units(us, DateFormat.is24HourFormat(c), if (miles) Wind.MPH else Wind.KMH, us, miles)
}
