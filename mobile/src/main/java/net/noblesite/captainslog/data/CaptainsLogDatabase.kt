package net.noblesite.captainslog.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LogEntry::class],
    version = 1,
    exportSchema = false,
)
abstract class CaptainsLogDatabase : RoomDatabase() {
    abstract fun logEntryDao(): LogEntryDao

    companion object {
        @Volatile
        private var instance: CaptainsLogDatabase? = null

        fun getInstance(context: Context): CaptainsLogDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CaptainsLogDatabase::class.java,
                    "captains_log.db",
                ).build().also { instance = it }
            }
        }
    }
}
