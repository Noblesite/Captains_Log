package net.noblesite.captainslog.data

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class LogRepository(
    private val dao: LogEntryDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    data class AddEntryResult(
        val id: Long,
        val inserted: Boolean,
    )

    fun observeEntries(query: String): Flow<List<LogEntry>> = dao.observeActiveEntries(query)

    suspend fun addEntry(
        source: String,
        rawText: String,
        cleanedText: String = LogTextCleaner.clean(rawText),
    ): AddEntryResult {
        val now = clock()
        val finalCleanedText = cleanedText.ifBlank { rawText.trim() }
        if (source == SOURCE_WATCH) {
            dao.findRecentDuplicate(
                source = source,
                rawText = rawText,
                cleanedText = finalCleanedText,
                createdAfterUtc = now - DUPLICATE_WINDOW_MS,
            )?.let { existingId ->
                return AddEntryResult(existingId, inserted = false)
            }
        }

        val id = dao.insert(
            LogEntry(
                createdAtUtc = now,
                createdAtLocal = localTimestamp(now),
                source = source,
                rawText = rawText,
                cleanedText = finalCleanedText,
            )
        )
        return AddEntryResult(id, inserted = true)
    }

    suspend fun updateEntry(entry: LogEntry, cleanedText: String) {
        dao.updateText(entry.id, cleanedText.trim(), clock())
    }

    suspend fun softDelete(entry: LogEntry) {
        dao.softDelete(entry.id, clock())
    }

    suspend fun exportText(): String {
        return LogExportFormatter.format(dao.getActiveEntriesForExport(), clock())
    }

    private fun localTimestamp(epochMillis: Long): String {
        val formatter = DateTimeFormatter
            .ofPattern("MMMM d, yyyy h:mm a", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
        return formatter.format(Instant.ofEpochMilli(epochMillis))
    }

    companion object {
        private const val SOURCE_WATCH = "watch"
        private const val DUPLICATE_WINDOW_MS = 2 * 60 * 1000L
    }
}
