package com.pixelwebdev.pulse.domain

/** Labels for the strap and sync screen. Values come from the live monitor, not samples. */
object StrapStatus {
    fun signalLabel(rssi: Int?): String = when {
        rssi == null -> "Unknown"
        rssi >= -60 -> "Excellent"
        rssi >= -75 -> "Strong"
        rssi >= -85 -> "Fair"
        else -> "Weak"
    }

    /** How many of the four bars are lit. Unknown is zero. */
    fun signalBars(rssi: Int?): Int = when {
        rssi == null -> 0
        rssi >= -60 -> 4
        rssi >= -75 -> 3
        rssi >= -85 -> 2
        else -> 1
    }

    fun batteryWord(percent: Int?): String = when {
        percent == null -> "Unknown"
        percent >= 60 -> "Good"
        percent >= 20 -> "Low"
        else -> "Replace soon"
    }

    fun readingAge(nowMs: Long, readingAtMs: Long?): String {
        if (readingAtMs == null) return "No reading yet"
        val seconds = ((nowMs - readingAtMs) / 1000L).coerceAtLeast(0L)
        return when {
            seconds < 5L -> "Last reading just now"
            seconds < 60L -> "Last reading $seconds s ago"
            seconds < 3600L -> "Last reading ${seconds / 60L} m ago"
            else -> "Last reading ${seconds / 3600L} h ago"
        }
    }

    /** One stored row is one second. Pending rows that are not flushed yet count too. */
    fun sessionLabel(sampleCount: Int): String {
        if (sampleCount <= 0) return "Session time 0 m"
        val minutes = sampleCount / 60
        val hours = minutes / 60
        val remain = minutes % 60
        return if (hours > 0) "Session time $hours h $remain m" else "Session time $remain m"
    }
}
