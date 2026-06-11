package net.noblesite.captainslog.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "log_entries")
data class LogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtUtc: Long,
    val createdAtLocal: String,
    val source: String,
    val rawText: String,
    val cleanedText: String,
    val updatedAtUtc: Long? = null,
    val isDeleted: Boolean = false,
)
