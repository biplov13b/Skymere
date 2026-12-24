package com.biplov.skymere.data

import org.json.JSONObject

/** Air quality on the United States scale, hour by hour, as Open-Meteo sent it. It reaches fewer days ahead than the weather. */
class Air(text: String, val fetchedAt: Long) {
    private val index = HashMap<Long, Int>().apply {
        val h = JSONObject(text).getJSONObject("hourly"); val time = h.getJSONArray("time"); val aqi = h.getJSONArray("us_aqi")
        for (i in 0 until minOf(time.length(), aqi.length())) if (!aqi.isNull(i)) put(slot(time.getLong(i)), aqi.getInt(i))
    }
    fun at(seconds: Long): Int? = index[slot(seconds)]
    private fun slot(seconds: Long) = Math.floorDiv(seconds, 3600L)

    companion object {
        fun band(aqi: Int) = when { aqi <= 50 -> "Good"; aqi <= 100 -> "Moderate"; aqi <= 150 -> "Unhealthy for sensitive groups"; aqi <= 200 -> "Unhealthy"; aqi <= 300 -> "Very unhealthy"; else -> "Hazardous" }
    }
}
