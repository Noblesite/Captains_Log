package net.noblesite.captainslog.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LogEntryDao {
    @Query(
        """
        SELECT * FROM log_entries
        WHERE isDeleted = 0
        AND (:query = '' OR cleanedText LIKE '%' || :query || '%' OR rawText LIKE '%' || :query || '%')
        ORDER BY createdAtUtc ASC
        """
    )
    fun observeActiveEntries(query: String): Flow<List<LogEntry>>

    @Query("SELECT * FROM log_entries WHERE isDeleted = 0 ORDER BY createdAtUtc ASC")
    suspend fun getActiveEntriesForExport(): List<LogEntry>

    @Query(
        """
        SELECT id FROM log_entries
        WHERE isDeleted = 0
        AND source = :source
        AND rawText = :rawText
        AND cleanedText = :cleanedText
        AND createdAtUtc >= :createdAfterUtc
        ORDER BY createdAtUtc DESC
        LIMIT 1
        """
    )
    suspend fun findRecentDuplicate(
        source: String,
        rawText: String,
        cleanedText: String,
        createdAfterUtc: Long,
    ): Long?

    @Insert
    suspend fun insert(entry: LogEntry): Long

    @Update
    suspend fun update(entry: LogEntry)

    @Query("UPDATE log_entries SET cleanedText = :cleanedText, updatedAtUtc = :updatedAtUtc WHERE id = :id")
    suspend fun updateText(id: Long, cleanedText: String, updatedAtUtc: Long)

    @Query("UPDATE log_entries SET isDeleted = 1, updatedAtUtc = :updatedAtUtc WHERE id = :id")
    suspend fun softDelete(id: Long, updatedAtUtc: Long)
}
