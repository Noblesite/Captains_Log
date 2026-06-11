package net.noblesite.captainslog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.noblesite.captainslog.data.LogEntry
import net.noblesite.captainslog.data.StardateFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptainsLogApp(viewModel: LogViewModel) {
    val entries by viewModel.entries.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val status by viewModel.status.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var manualDialogOpen by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LogEntry?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<LogEntry?>(null) }
    val stardate = remember { StardateFormatter.format() }
    val latestWatchEntry = entries.lastOrNull { it.source == "watch" }

    LaunchedEffect(status) {
        status?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    MaterialTheme(
        colorScheme = captainColorScheme(),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SpaceGray,
            contentColor = SoftWhite,
        ) {
            Scaffold(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                containerColor = SpaceGray,
                contentColor = SoftWhite,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = "Captain’s Log",
                                    color = FederationGold,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp,
                                )
                                Text(
                                    text = "Personal Event Recording System",
                                    color = SoftWhite.copy(alpha = 0.82f),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        },
                    )
                },
            ) { padding ->
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .padding(horizontal = 16.dp)
                        .fillMaxSize(),
                ) {
                    StatusHeader(
                        stardate = stardate,
                        entryCount = entries.size,
                        lastWatchSync = latestWatchEntry?.createdAtLocal,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = { manualDialogOpen = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FederationGold,
                                contentColor = Color.Black,
                            ),
                        ) {
                            Text("New Log")
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = viewModel::exportLog,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PanelGray,
                                contentColor = SoftWhite,
                            ),
                            border = BorderStroke(1.dp, MutedBlue),
                        ) {
                            Text("Export Log")
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = query,
                        onValueChange = { viewModel.searchQuery.value = it },
                        singleLine = true,
                        label = { Text("Search log") },
                    )

                    Spacer(Modifier.height(12.dp))

                    LogDocument(
                        entries = entries,
                        onEdit = { editingEntry = it },
                        onDelete = { pendingDeleteEntry = it },
                    )
                }
            }
        }
    }

    if (manualDialogOpen) {
        NoteDialog(
            title = "New Log",
            initialText = "",
            confirmText = "Record",
            onDismiss = { manualDialogOpen = false },
            onConfirm = {
                viewModel.addManualNote(it)
                manualDialogOpen = false
            },
        )
    }

    editingEntry?.let { entry ->
        NoteDialog(
            title = "Edit note",
            initialText = entry.cleanedText,
            confirmText = "Save",
            onDismiss = { editingEntry = null },
            onConfirm = {
                viewModel.updateEntry(entry, it)
                editingEntry = null
            },
        )
    }

    pendingDeleteEntry?.let { entry ->
        DeleteConfirmationDialog(
            entry = entry,
            onDismiss = { pendingDeleteEntry = null },
            onConfirm = {
                viewModel.deleteEntry(entry)
                pendingDeleteEntry = null
            },
        )
    }
}

@Composable
private fun LogDocument(
    entries: List<LogEntry>,
    onEdit: (LogEntry) -> Unit,
    onDelete: (LogEntry) -> Unit,
) {
    if (entries.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 36.dp)
                .border(1.dp, MutedBlue.copy(alpha = 0.4f))
                .background(PanelGray)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "No entries recorded.",
                style = MaterialTheme.typography.titleMedium,
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Open the watch app or tap New Log to begin.",
                style = MaterialTheme.typography.bodyMedium,
                color = SoftWhite.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val grouped = entries.groupBy { it.localDateLabel() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        grouped.forEach { (date, dateEntries) ->
            item(key = "date-$date") {
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = date,
                    style = MaterialTheme.typography.titleMedium,
                    color = FederationGold,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(dateEntries, key = { it.id }) { entry ->
                LogEntryCard(
                    entry = entry,
                    onEdit = onEdit,
                    onDelete = onDelete,
                )
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LogEntryCard(
    entry: LogEntry,
    onEdit: (LogEntry) -> Unit,
    onDelete: (LogEntry) -> Unit,
) {
    Card(
        border = BorderStroke(1.dp, SoftWhite.copy(alpha = 0.08f)),
        colors = CardDefaults.cardColors(containerColor = PanelGray),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "[${entry.localTimeLabel()}] ${entry.cleanedText}",
                style = MaterialTheme.typography.bodyLarge,
                color = SoftWhite,
            )
            Text(
                text = "Source: ${entry.source.replaceFirstChar { it.titlecase(Locale.getDefault()) }}",
                style = MaterialTheme.typography.bodySmall,
                color = SoftWhite.copy(alpha = 0.72f),
            )
            if (entry.updatedAtUtc != null) {
                Text(
                    text = "Edited",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedBlue,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onEdit(entry) }) {
                    Text("Edit")
                }
                TextButton(onClick = { onDelete(entry) }) {
                    Text("Delete", color = AlertRed)
                }
            }
        }
    }
}

@Composable
private fun NoteDialog(
    title: String,
    initialText: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = text,
                onValueChange = { text = it },
                minLines = 4,
                label = { Text("Note") },
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = { onConfirm(text) },
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun DeleteConfirmationDialog(
    entry: LogEntry,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete log entry?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This uses soft delete, but it removes the entry from the active log and export.")
                Text(
                    text = "[${entry.localTimeLabel()}] ${entry.cleanedText.take(120)}",
                    color = SoftWhite.copy(alpha = 0.82f),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = AlertRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun StatusHeader(
    stardate: String,
    entryCount: Int,
    lastWatchSync: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(PanelGray, SpaceGray),
                ),
            )
            .border(1.dp, FederationGold.copy(alpha = 0.35f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DeltaMark(modifier = Modifier.size(42.dp))
            Column {
                Text(
                    text = "Record Events. Preserve Facts. Maintain the Log.",
                    color = SoftWhite,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Stardate $stardate - decorative only",
                    color = MutedBlue,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Text(
            text = buildString {
                append("Entries: ")
                append(entryCount)
                append("  |  Watch sync: ")
                append(lastWatchSync ?: "Awaiting first note")
            },
            color = SoftWhite.copy(alpha = 0.72f),
            style = MaterialTheme.typography.labelMedium,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(FederationGold),
        )
    }
}

@Composable
private fun DeltaMark(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val path = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.05f)
            lineTo(size.width * 0.9f, size.height * 0.95f)
            lineTo(size.width * 0.5f, size.height * 0.78f)
            lineTo(size.width * 0.1f, size.height * 0.95f)
            close()
        }
        drawPath(path, FederationGold)
        drawCircle(
            color = PanelGray,
            radius = size.minDimension * 0.13f,
            center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.43f),
        )
        drawLine(
            color = PanelGray,
            start = androidx.compose.ui.geometry.Offset(size.width * 0.37f, size.height * 0.62f),
            end = androidx.compose.ui.geometry.Offset(size.width * 0.63f, size.height * 0.62f),
            strokeWidth = size.minDimension * 0.06f,
        )
        drawLine(
            color = PanelGray,
            start = androidx.compose.ui.geometry.Offset(size.width * 0.39f, size.height * 0.72f),
            end = androidx.compose.ui.geometry.Offset(size.width * 0.61f, size.height * 0.72f),
            strokeWidth = size.minDimension * 0.05f,
        )
    }
}

private val SpaceGray = Color(0xFF10131A)
private val PanelGray = Color(0xFF1A1D24)
private val FederationGold = Color(0xFFF5C542)
private val SoftWhite = Color(0xFFF4F4F5)
private val MutedBlue = Color(0xFF4A90E2)
private val AlertRed = Color(0xFFD9534F)

private fun captainColorScheme() = androidx.compose.material3.darkColorScheme(
    primary = FederationGold,
    onPrimary = Color.Black,
    secondary = MutedBlue,
    onSecondary = Color.Black,
    background = SpaceGray,
    onBackground = SoftWhite,
    surface = PanelGray,
    onSurface = SoftWhite,
    surfaceVariant = PanelGray,
    onSurfaceVariant = SoftWhite,
    error = AlertRed,
)

private fun LogEntry.localDateLabel(): String {
    return DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(createdAtUtc))
}

private fun LogEntry.localTimeLabel(): String {
    return DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(createdAtUtc))
}
