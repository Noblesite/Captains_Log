package net.noblesite.captainslog.wear.shared

import org.json.JSONObject

object WatchPayload {
    const val NOTE_PATH = "/captains-log/note"

    fun encode(rawText: String, cleanedText: String): ByteArray {
        return JSONObject()
            .put("rawText", rawText)
            .put("cleanedText", cleanedText)
            .put("source", "watch")
            .toString()
            .toByteArray(Charsets.UTF_8)
    }
}
