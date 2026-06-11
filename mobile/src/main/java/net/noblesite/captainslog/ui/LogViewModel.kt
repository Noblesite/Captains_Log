package net.noblesite.captainslog.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import net.noblesite.captainslog.data.LogEntry
import net.noblesite.captainslog.data.LogExporter
import net.noblesite.captainslog.data.LogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class LogViewModel(
    private val repository: LogRepository,
    private val exporter: LogExporter,
) : ViewModel() {
    val searchQuery = MutableStateFlow("")

    val entries: StateFlow<List<LogEntry>> = searchQuery
        .flatMapLatest { repository.observeEntries(it.trim()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val status = MutableStateFlow<String?>(null)

    fun addManualNote(text: String) {
        val note = text.trim()
        if (note.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.addEntry(source = "manual", rawText = note, cleanedText = note)
        }
    }

    fun updateEntry(entry: LogEntry, cleanedText: String) {
        val note = cleanedText.trim()
        if (note.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateEntry(entry, note)
        }
    }

    fun deleteEntry(entry: LogEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.softDelete(entry)
        }
    }

    fun exportLog() {
        viewModelScope.launch {
            runCatching {
                val uri: Uri = withContext(Dispatchers.IO) {
                    exporter.export(repository.exportText())
                }
                status.value = "Exported to Documents/CaptainsLog/CaptainsLog.txt"
                uri
            }.onFailure {
                status.value = "Export failed: ${it.message ?: "unknown error"}"
            }
        }
    }

    fun clearStatus() {
        status.value = null
    }

    class Factory(
        private val repository: LogRepository,
        private val exporter: LogExporter,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LogViewModel(repository, exporter) as T
        }
    }
}
