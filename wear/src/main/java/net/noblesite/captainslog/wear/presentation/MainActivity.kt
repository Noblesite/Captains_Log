package net.noblesite.captainslog.wear.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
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
import net.noblesite.captainslog.wear.shared.WatchPayload

class MainActivity : ComponentActivity() {
    private var status by mutableStateOf(UiState.Listening)
    private var currentTranscript by mutableStateOf("")
    private var accumulatedTranscript = ""
    private var retryPayload by mutableStateOf<ByteArray?>(null)
    private var isFinalizing = false
    private var speechRecognizer: SpeechRecognizer? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Log.d(TAG, "Microphone permission result granted=$granted")
        if (granted) {
            startListening(resetTranscript = true)
        } else {
            status = UiState.TransmissionFailed
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "Watch activity created")
        setContent {
            WatchLogScreen(
                status = status,
                transcript = currentTranscript,
                canRetry = retryPayload != null && status == UiState.TransmissionFailed,
                canSendNow = currentTranscript.isNotBlank() && status == UiState.Listening,
                onSendNow = { finalizeAndSend(currentTranscript) },
                onRetry = { retryPayload?.let(::sendToPhone) },
                onListen = { requestMicrophoneAndListen() },
                onCancel = { finish() },
            )
        }
        requestMicrophoneAndListen()
    }

    override fun onResume() {
        super.onResume()
        setKeepScreenAwake(enabled = true)
    }

    override fun onPause() {
        setKeepScreenAwake(enabled = false)
        super.onPause()
    }

    override fun onDestroy() {
        Log.d(TAG, "Destroying SpeechRecognizer")
        speechRecognizer?.setRecognitionListener(null)
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    private fun setKeepScreenAwake(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun requestMicrophoneAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Microphone permission already granted")
            startListening(resetTranscript = true)
        } else {
            Log.d(TAG, "Requesting microphone permission")
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening(resetTranscript: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e(TAG, "SpeechRecognizer is not available on this watch")
            status = UiState.TransmissionFailed
            return
        }

        isFinalizing = false
        retryPayload = null
        if (resetTranscript) {
            accumulatedTranscript = ""
            currentTranscript = ""
        }
        status = UiState.Listening

        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
            speechRecognizer = it
        }
        recognizer.setRecognitionListener(logRecognitionListener)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Captain’s Log")
        }

        Log.d(TAG, "Starting SpeechRecognizer listening session")
        recognizer.startListening(intent)
    }

    private val logRecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            Log.d(TAG, "SpeechRecognizer ready")
            status = UiState.Listening
        }

        override fun onBeginningOfSpeech() {
            Log.d(TAG, "Speech began")
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            Log.d(TAG, "Speech ended")
            if (!isFinalizing) {
                status = UiState.Processing
            }
        }

        override fun onError(error: Int) {
            Log.w(TAG, "SpeechRecognizer error=$error isFinalizing=$isFinalizing currentLength=${currentTranscript.length}")
            if (isFinalizing) return

            if (currentTranscript.isBlank()) {
                status = UiState.NoLogContent
            } else {
                status = UiState.Listening
                restartListeningAfterPause()
            }
        }

        override fun onResults(results: Bundle?) {
            val transcript = bestTranscript(results)
            Log.d(TAG, "Final results transcriptLength=${transcript.length} isFinalizing=$isFinalizing")
            if (transcript.isNotBlank()) {
                currentTranscript = mergeTranscript(accumulatedTranscript, transcript)
            }
            if (!isFinalizing) {
                val (cleaned, commandDetected) = cleanTranscript(currentTranscript)
                if (commandDetected) {
                    Log.i(TAG, "End phrase detected from final results")
                    finalizeAndSend(currentTranscript)
                } else {
                    accumulatedTranscript = cleaned
                    currentTranscript = accumulatedTranscript
                    status = UiState.Listening
                    restartListeningAfterPause()
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (isFinalizing) return

            val transcript = bestTranscript(partialResults)
            if (transcript.isBlank()) return

            val combinedTranscript = mergeTranscript(accumulatedTranscript, transcript)
            currentTranscript = combinedTranscript
            val (cleaned, commandDetected) = cleanTranscript(combinedTranscript)
            Log.d(
                TAG,
                "Partial transcript rawLength=${combinedTranscript.length} cleanedLength=${cleaned.length} commandDetected=$commandDetected",
            )
            if (commandDetected) {
                Log.i(TAG, "End phrase detected from partial results")
                speechRecognizer?.stopListening()
                finalizeAndSend(combinedTranscript)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun bestTranscript(bundle: Bundle?): String {
        return bundle
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    }

    private fun restartListeningAfterPause() {
        window.decorView.postDelayed(
            {
                if (!isFinishing && !isDestroyed && !isFinalizing && status == UiState.Listening) {
                    Log.d(TAG, "Restarting SpeechRecognizer after pause")
                    startListening(resetTranscript = false)
                }
            },
            RESTART_LISTENING_DELAY_MS,
        )
    }

    private fun mergeTranscript(existing: String, latest: String): String {
        val oldText = existing.trim()
        val newText = latest.trim()
        if (oldText.isBlank()) return newText
        if (newText.isBlank()) return oldText
        if (oldText.equals(newText, ignoreCase = true)) return oldText
        if (oldText.contains(newText, ignoreCase = true)) return oldText
        if (newText.contains(oldText, ignoreCase = true)) return newText
        return "$oldText $newText"
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun finalizeAndSend(rawTranscript: String) {
        if (isFinalizing) {
            Log.d(TAG, "Ignoring duplicate finalize request")
            return
        }
        isFinalizing = true
        status = UiState.Processing
        runCatching { speechRecognizer?.stopListening() }

        val raw = rawTranscript.trim()
        val (cleaned, commandDetected) = cleanTranscript(raw)
        Log.d(
            TAG,
            "Finalizing transcript rawLength=${raw.length} cleanedLength=${cleaned.length} commandDetected=$commandDetected",
        )

        if (cleaned.isBlank()) {
            Log.w(TAG, "No log content detected after cleaning")
            retryPayload = null
            isFinalizing = false
            status = UiState.NoLogContent
            return
        }

        sendToPhone(WatchPayload.encode(raw, cleaned))
    }

    private fun cleanTranscript(raw: String): Pair<String, Boolean> {
        var cleaned = raw.trim()
        var commandDetected = false
        endCommandRegexes.forEach { regex ->
            if (regex.containsMatchIn(cleaned)) {
                commandDetected = true
                cleaned = regex.replace(cleaned, "").trim()
            }
        }
        cleaned = cleaned
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned to commandDetected
    }

    private fun sendToPhone(payload: ByteArray) {
        Log.d(TAG, "Preparing to send payload bytes=${payload.size}")
        status = UiState.Processing
        retryPayload = payload
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodes ->
                Log.d(TAG, "Connected nodes count=${nodes.size} names=${nodes.joinToString { it.displayName }}")
                if (nodes.isEmpty()) {
                    Log.w(TAG, "No connected phone/watch nodes available")
                    isFinalizing = false
                    status = UiState.TransmissionFailed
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
                            status = UiState.EntryRecorded
                            retryPayload = null
                            window.decorView.postDelayed({ finish() }, 900)
                        }
                        .addOnFailureListener {
                            Log.e(TAG, "Message send failed node=${node.displayName}", it)
                            remaining -= 1
                            if (!sent && remaining == 0) {
                                isFinalizing = false
                                status = UiState.TransmissionFailed
                            }
                        }
                }
            }
            .addOnFailureListener {
                Log.e(TAG, "Unable to query connected nodes", it)
                isFinalizing = false
                status = UiState.TransmissionFailed
            }
    }

    companion object {
        private const val TAG = "CaptainsLogWear"
        private const val RESTART_LISTENING_DELAY_MS = 350L

        private val endCommandRegexes = listOf(
            endCommandRegex("\\bcomputer\\s+(?:end|and)\\s+log\\b"),
            endCommandRegex("\\bcapt(?:ain|in)(?:['’]?s)?\\s+(?:end|and)\\s+log\\b"),
            endCommandRegex("\\b(?:end|and)\\s+capt(?:ain|in)(?:['’]?s)?\\s+log\\b"),
            endCommandRegex("\\bend\\s+log\\b"),
        )

        private fun endCommandRegex(pattern: String): Regex {
            return Regex(
                "(?:$pattern)\\s*(?:[.!?,;:]\\s*)?$",
                RegexOption.IGNORE_CASE,
            )
        }
    }
}

private enum class UiState(
    val title: String,
    val subtitle: String,
) {
    Listening("Captain’s Log", "Listening"),
    Processing("Captain’s Log", "Processing"),
    EntryRecorded("Entry Recorded", "Log synchronized."),
    NoLogContent("No Log Content", "No log content detected."),
    TransmissionFailed("Transmission Failed", "Unable to reach phone."),
}

@Composable
private fun WatchLogScreen(
    status: UiState,
    transcript: String,
    canRetry: Boolean,
    canSendNow: Boolean,
    onSendNow: () -> Unit,
    onRetry: () -> Unit,
    onListen: () -> Unit,
    onCancel: () -> Unit,
) {
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SpaceGray),
            contentAlignment = Alignment.Center,
        ) {
            TimeText()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = status.title,
                    textAlign = TextAlign.Center,
                    color = FederationGold,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = status.subtitle,
                    textAlign = TextAlign.Center,
                    color = SoftWhite,
                )
                if (transcript.isNotBlank() && status == UiState.Listening) {
                    TranscriptPreview(
                        transcript = transcript,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }
                if (canRetry) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) {
                            Text("Retry")
                        }
                        Button(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                } else if (canSendNow) {
                    Button(onClick = onSendNow) {
                        Text("Send Now")
                    }
                } else if (status == UiState.NoLogContent || status == UiState.TransmissionFailed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onListen) {
                            Text("Listen")
                        }
                        Button(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptPreview(
    transcript: String,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    LaunchedEffect(transcript, scrollState.maxValue) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            text = transcript,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            textAlign = TextAlign.Center,
            color = SoftWhite.copy(alpha = 0.78f),
        )
    }
}

private val SpaceGray = Color(0xFF10131A)
private val FederationGold = Color(0xFFF5C542)
private val SoftWhite = Color(0xFFF4F4F5)
