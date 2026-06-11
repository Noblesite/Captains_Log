package net.noblesite.captainslog.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoField
import java.util.Locale

object StardateFormatter {
    fun format(epochMillis: Long = System.currentTimeMillis()): String {
        val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        val year = date.year % 100
        val dayOfYear = date.get(ChronoField.DAY_OF_YEAR)
        val dayFraction = (
            date.hour * 3_600 + date.minute * 60 + date.second
            ) / 86_400.0
        val value = year * 1000 + dayOfYear + dayFraction
        return String.format(Locale.US, "%.1f", value)
    }
}
