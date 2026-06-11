package net.noblesite.captainslog.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

class LogExporter(private val context: Context) {
    fun export(text: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportToDocumentsMediaStore(text)
        } else {
            exportToAppExternalDocuments(text)
        }
    }

    private fun exportToDocumentsMediaStore(text: String): Uri {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/CaptainsLog/"
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val existing = resolver.findExistingLog(collection, relativePath)
        val uri = existing ?: resolver.insert(
            collection,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
        ) ?: error("Unable to create export file")

        resolver.openOutputStream(uri, "wt")?.bufferedWriter().use { writer ->
            writer ?: error("Unable to open export file")
            writer.write(text)
        }
        return uri
    }

    private fun ContentResolver.findExistingLog(collection: Uri, relativePath: String): Uri? {
        query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(FILE_NAME, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return ContentUris.withAppendedId(collection, id)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun exportToAppExternalDocuments(text: String): Uri {
        // API 26-28 devices may require manual file access expectations during sideload testing.
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
            "CaptainsLog",
        )
        check(dir.mkdirs() || dir.exists()) { "Unable to create export directory" }
        val file = File(dir, FILE_NAME)
        file.writeText(text)
        return Uri.fromFile(file)
    }

    companion object {
        private const val FILE_NAME = "CaptainsLog.txt"
    }
}
