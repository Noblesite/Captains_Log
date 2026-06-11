package net.noblesite.captainslog.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LogExportFormatter {
    private val dateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val generatedFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy h:mm a", Locale.getDefault())

    fun format(entries: List<LogEntry>, generatedAtUtc: Long): String {
        val zone = ZoneId.systemDefault()
        return buildString {
            appendLine("CAPTAIN’S LOG")
            appendLine("Record Events. Preserve Facts. Maintain the Log.")
            appendLine("Generated: ${generatedFormatter.withZone(zone).format(Instant.ofEpochMilli(generatedAtUtc))}")
            appendLine()
            appendLine("---")
            appendLine()

            entries.groupBy { dateFormatter.withZone(zone).format(Instant.ofEpochMilli(it.createdAtUtc)) }
                .forEach { (date, dateEntries) ->
                    appendLine(date)
                    appendLine()
                    dateEntries.forEach { entry ->
                        val time = timeFormatter.withZone(zone).format(Instant.ofEpochMilli(entry.createdAtUtc))
                        appendLine("[$time] ${entry.cleanedText}")
                        appendLine("Source: ${entry.source.replaceFirstChar { it.titlecase(Locale.getDefault()) }}")
                        if (entry.updatedAtUtc != null) {
                            appendLine("Updated: ${generatedFormatter.withZone(zone).format(Instant.ofEpochMilli(entry.updatedAtUtc))}")
                        }
                        appendLine()
                    }
                }
        }.trimEnd() + "\n"
    }
}
