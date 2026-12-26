package com.biplov.skymere.data

import org.json.JSONException
import org.json.JSONObject
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

enum class Wind(val label: String, val spoken: String, private val per: Double) {
    KMH("km/h", "kilometres an hour", 1.0), MPH("mph", "miles an hour", .621371), MS("m/s", "metres a second", 1 / 3.6), KNOTS("knots", "knots", .539957);
    fun of(kmh: Double) = (kmh * per).roundToInt()
}

/** What everything is shown in. The services always answer in Celsius, km/h, mm and metres. */
data class Units(val fahrenheit: Boolean = false, val clock24: Boolean = false, val wind: Wind = Wind.KMH, val inches: Boolean = false, val miles: Boolean = false) {
    val degrees get() = if (fahrenheit) "degrees Fahrenheit" else "degrees Celsius"
    fun temp(celsius: Double) = degree(celsius, fahrenheit)
    /** Null for an amount too small to name. */
    fun rain(mm: Double): String? = if (mm < if (inches) .127 else .1) null else if (inches) String.format(Locale.ROOT, "%.2f in", max(.01, mm / 25.4)) else "${short(mm)} mm"
    fun sight(metres: Double): String = if (miles) { val mi = metres / 1609.344; "${if (mi < 9.95) short(max(.1, mi)) else mi.roundToInt().toString()} mi" }
        else if (metres < 950) "${(metres / 50).roundToInt() * 50} m" else "${short(metres / 1000)} km"

    companion object {
        fun degree(celsius: Double, fahrenheit: Boolean) = floor((if (fahrenheit) celsius * 1.8 + 32 else celsius) + .5).toInt()
        /** One decimal for small numbers, none for large ones. */
        private fun short(v: Double) = if (v >= 9.95) v.roundToInt().toString() else ((v * 10).roundToInt() / 10.0).toString().removeSuffix(".0")
    }
}

/** What the user chose in the settings. Whatever is null follows the phone. */
data class Settings(val fahrenheit: Boolean? = null, val clock24: Boolean? = null, val wind: Wind? = null, val inches: Boolean? = null, val miles: Boolean? = null,
                    /** Looks for a new version of the app once a day. */ val updates: Boolean = true,
                    /** Shows a notification when there is one. */ val notices: Boolean = true,
                    /** An alert before rain or snow. */ val rain: Boolean = false,
                    /** Everything in greys. */ val grey: Boolean = false,
                    /** Vibrates a little at every hour that is dragged past, and when a city is moved. */ val ticks: Boolean = true,
                    /** Has been through the welcome page. */ val welcomed: Boolean = false,
                    /** The last [NEWS] that was shown, or that somebody new has started with. */ val seen: Int = 0) {
    fun units(phone: Units) = Units(fahrenheit ?: phone.fahrenheit, clock24 ?: phone.clock24, wind ?: phone.wind, inches ?: phone.inches, miles ?: phone.miles)

    fun toJson(): String = JSONObject().put("fahrenheit", fahrenheit).put("clock24", clock24).put("wind", wind?.name).put("inches", inches).put("miles", miles).put("updates", updates).put("notices", notices).put("rain", rain).put("grey", grey).put("ticks", ticks).put("welcomed", welcomed).put("seen", seen).toString()
    companion object {
        /** Goes up by one with every version that has something to tell on its What's new page. */
        const val NEWS = 1
        /** Anything unreadable is as if it had never been chosen. */
        fun of(text: String): Settings = try {
            val o = JSONObject(text); fun flag(k: String) = o.opt(k) as? Boolean
            Settings(flag("fahrenheit"), flag("clock24"), Wind.entries.firstOrNull { it.name == o.opt("wind") }, flag("inches"), flag("miles"), flag("updates") ?: true, flag("notices") ?: true, flag("rain") ?: false, flag("grey") ?: false, flag("ticks") ?: true, flag("welcomed") ?: false, o.optInt("seen"))
        } catch (e: JSONException) { Settings() }
    }
}
