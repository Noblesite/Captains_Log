package net.noblesite.captainslog.wear

import org.json.JSONObject

object WatchPayload {
    const val NOTE_PATH = "/captains-log/note"
    private const val RAW_TEXT = "rawText"
    private const val CLEANED_TEXT = "cleanedText"
    private const val SOURCE = "source"

    data class NotePayload(
        val rawText: String,
        val cleanedText: String,
        val source: String = "watch",
    )

    fun decode(bytes: ByteArray): NotePayload {
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        return NotePayload(
            rawText = json.optString(RAW_TEXT),
            cleanedText = json.optString(CLEANED_TEXT),
            source = json.optString(SOURCE, "watch"),
        )
    }
}
