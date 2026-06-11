package net.noblesite.captainslog.wear.presentation

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.google.android.gms.wearable.Wearable
import net.noblesite.captainslog.wear.shared.LogTextCleaner
import net.noblesite.captainslog.wear.shared.WatchPayload

class MainActivity : ComponentActivity() {
    private var status by mutableStateOf("Listening...")
    private var retryPayload by mutableStateOf<ByteArray?>(null)

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        Log.d(TAG, "Speech activity resultCode=${result.resultCode}")
        if (result.resultCode == Activity.RESULT_OK) {
            val rawText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            Log.d(TAG, "Speech transcript received rawLength=${rawText.length}")
            if (rawText.isBlank()) {
                Log.w(TAG, "Speech transcript was blank")
                status = "Transmission Failed"
                return@registerForActivityResult
            }
            val cleanedText = LogTextCleaner.clean(rawText)
            Log.d(TAG, "Cleaned transcript cleanedLength=${cleanedText.length}")
            sendToPhone(WatchPayload.encode(rawText, cleanedText.ifBlank { rawText.trim() }))
        } else {
            Log.w(TAG, "Speech recognition canceled or failed resultCode=${result.resultCode}")
            status = "Transmission Failed"
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Log.d(TAG, "Microphone permission result granted=$granted")
        if (granted) {
            startSpeechRecognition()
        } else {
            status = "Microphone permission needed."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "Watch activity created")
        setContent {
            WatchLogScreen(
                status = status,
                canRetry = retryPayload != null,
                onRetry = { retryPayload?.let(::sendToPhone) },
                onListen = { requestMicrophoneAndListen() },
                onCancel = { finish() },
            )
        }
        requestMicrophoneAndListen()
    }

    private fun requestMicrophoneAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Microphone permission already granted")
            startSpeechRecognition()
        } else {
            // Sideloaded Wear OS builds still need this runtime permission grant.
            Log.d(TAG, "Requesting microphone permission")
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startSpeechRecognition() {
        Log.d(TAG, "Starting system speech recognizer")
        status = "Listening..."
        retryPayload = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Captain’s Log")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        speechLauncher.launch(intent)
    }

    private fun sendToPhone(payload: ByteArray) {
        Log.d(TAG, "Preparing to send payload bytes=${payload.size}")
        status = "Sending..."
        retryPayload = payload
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodes ->
                Log.d(TAG, "Connected nodes count=${nodes.size} names=${nodes.joinToString { it.displayName }}")
                if (nodes.isEmpty()) {
                    Log.w(TAG, "No connected phone/watch nodes available")
                    status = "Transmission Failed"
                    return@addOnSuccessListener
                }

                var remaining = nodes.size
                var sent = false
                nodes.forEach { node ->
                    Log.d(TAG, "Sending log payload to node id=${node.id} name=${node.displayName}")
                    Wearable.getMessageClient(this)
                        .sendMessage(node.id, WatchPayload.NOTE_PATH, payload)
                        .addOnSuccessListener {
                            Log.i(TAG, "Message send succeeded node=${node.displayName} requestId=$it")
                            sent = true
                            status = "Entry Recorded"
                            retryPayload = null
                            window.decorView.postDelayed({ finish() }, 900)
                        }
                        .addOnFailureListener {
                            Log.e(TAG, "Message send failed node=${node.displayName}", it)
                            remaining -= 1
                            if (!sent && remaining == 0) {
                                status = "Transmission Failed"
                            }
                        }
                }
            }
            .addOnFailureListener {
                Log.e(TAG, "Unable to query connected nodes", it)
                status = "Transmission Failed"
            }
    }

    companion object {
        private const val TAG = "CaptainsLogWear"
    }
}

@Composable
private fun WatchLogScreen(
    status: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onListen: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = when (status) {
        "Entry Recorded" -> "Entry Recorded"
        "Transmission Failed" -> "Transmission Failed"
        else -> "Captain’s Log"
    }
    val subtitle = when (status) {
        "Entry Recorded" -> "Log synchronized."
        "Transmission Failed" -> "Unable to reach phone."
        else -> status
    }

    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SpaceGray),
            contentAlignment = Alignment.Center,
        ) {
            TimeText()
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    textAlign = TextAlign.Center,
                    color = FederationGold,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    textAlign = TextAlign.Center,
                    color = SoftWhite,
                )
                if (canRetry) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) {
                            Text("Retry")
                        }
                        Button(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                } else if (status == "Transmission Failed") {
                    Button(onClick = onListen) {
                        Text("Listen")
                    }
                }
            }
        }
    }
}

private val SpaceGray = Color(0xFF10131A)
private val FederationGold = Color(0xFFF5C542)
private val SoftWhite = Color(0xFFF4F4F5)
