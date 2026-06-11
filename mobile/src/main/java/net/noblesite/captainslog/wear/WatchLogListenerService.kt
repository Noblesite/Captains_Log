package net.noblesite.captainslog.wear

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import net.noblesite.captainslog.data.CaptainsLogDatabase
import net.noblesite.captainslog.data.LogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WatchLogListenerService : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        Log.d(
            TAG,
            "Message received path=${messageEvent.path} source=${messageEvent.sourceNodeId} bytes=${messageEvent.data.size}",
        )

        if (messageEvent.path != WatchPayload.NOTE_PATH) {
            Log.d(TAG, "Ignoring non-log message path=${messageEvent.path}")
            return
        }

        val payload = runCatching { WatchPayload.decode(messageEvent.data) }
            .onFailure { Log.e(TAG, "Unable to decode watch payload", it) }
            .getOrNull() ?: return

        Log.d(
            TAG,
            "Decoded watch payload rawLength=${payload.rawText.length} cleanedLength=${payload.cleanedText.length} source=${payload.source}",
        )

        if (payload.rawText.isBlank() && payload.cleanedText.isBlank()) {
            Log.w(TAG, "Ignoring blank watch payload")
            return
        }

        serviceScope.launch {
            runCatching {
                val repository = LogRepository(
                    CaptainsLogDatabase.getInstance(applicationContext).logEntryDao(),
                )
                repository.addEntry(
                    source = payload.source,
                    rawText = payload.rawText,
                    cleanedText = payload.cleanedText,
                )
            }.onSuccess { result ->
                if (result.inserted) {
                    Log.i(TAG, "Inserted watch log entry id=${result.id}")
                } else {
                    Log.i(TAG, "Skipped duplicate watch log entry existingId=${result.id}")
                }
            }.onFailure {
                Log.e(TAG, "Failed to insert watch log entry", it)
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CaptainsLogPhone"
    }
}
