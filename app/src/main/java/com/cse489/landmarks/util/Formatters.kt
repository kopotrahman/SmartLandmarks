package com.cse489.landmarks.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val timeFormat = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())

    fun time(millis: Long): String = timeFormat.format(Date(millis))

    fun score(score: Double): String = String.format(Locale.US, "%.1f", score)

    /** Distances from the API are in metres. */
    fun distance(meters: Double?): String = when {
        meters == null -> "—"
        meters >= 1000 -> String.format(Locale.US, "%.2f km", meters / 1000)
        else -> String.format(Locale.US, "%.1f m", meters)
    }

    fun coords(lat: Double, lon: Double): String = String.format(Locale.US, "%.5f, %.5f", lat, lon)
}
