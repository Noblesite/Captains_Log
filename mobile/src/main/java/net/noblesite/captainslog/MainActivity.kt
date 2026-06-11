package net.noblesite.captainslog

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.noblesite.captainslog.data.CaptainsLogDatabase
import net.noblesite.captainslog.data.LogExporter
import net.noblesite.captainslog.data.LogRepository
import net.noblesite.captainslog.security.PhoneUnlockGate
import net.noblesite.captainslog.ui.CaptainsLogApp
import net.noblesite.captainslog.ui.LogViewModel

class MainActivity : ComponentActivity() {
    private lateinit var unlockGate: PhoneUnlockGate
    private var unlocked by mutableStateOf(false)
    private var unlockMessage by mutableStateOf("Authentication required.")

    private val viewModel: LogViewModel by viewModels {
        val database = CaptainsLogDatabase.getInstance(applicationContext)
        LogViewModel.Factory(
            repository = LogRepository(database.logEntryDao()),
            exporter = LogExporter(applicationContext),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        unlockGate = PhoneUnlockGate(this)
        setContent {
            if (unlocked) {
                CaptainsLogApp(viewModel = viewModel)
            } else {
                LockedScreen(
                    message = unlockMessage,
                    onUnlock = ::authenticate,
                    onExit = ::finish,
                )
            }
        }
        authenticate()
    }

    override fun onDestroy() {
        unlockGate.cancel()
        super.onDestroy()
    }

    private fun authenticate() {
        unlockGate.authenticate(
            onUnlocked = {
                unlocked = true
                unlockMessage = "Unlocked."
            },
            onUnavailable = {
                unlockMessage = it
            },
            onError = {
                unlockMessage = it
            },
        )
    }
}

@androidx.compose.runtime.Composable
private fun LockedScreen(
    message: String,
    onUnlock: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)
    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF10131A))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Captain’s Log",
                color = Color(0xFFF5C542),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                modifier = Modifier.padding(top = 10.dp, bottom = 22.dp),
                text = message,
                color = Color(0xFFF4F4F5),
                textAlign = TextAlign.Center,
            )
            Button(onClick = onUnlock) {
                Text("Unlock")
            }
        }
    }
}
