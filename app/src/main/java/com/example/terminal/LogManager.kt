package com.example.terminal

import com.example.models.LogCategory
import com.example.models.LogEntry
import com.example.models.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class LogManager(private val maxEntries: Int = 2000) {
    private val nextId = AtomicLong(1L)
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(level: LogLevel, category: LogCategory, message: String) {
        val entry = LogEntry(
            id = nextId.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category,
            message = message
        )
        _logs.update { current ->
            val updated = current + entry
            if (updated.size > maxEntries) updated.takeLast(maxEntries) else updated
        }
    }

    fun info(category: LogCategory, message: String) = log(LogLevel.INFO, category, message)
    fun warn(category: LogCategory, message: String) = log(LogLevel.WARN, category, message)
    fun error(category: LogCategory, message: String) = log(LogLevel.ERROR, category, message)
    fun success(category: LogCategory, message: String) = log(LogLevel.SUCCESS, category, message)
    fun debug(category: LogCategory, message: String) = log(LogLevel.DEBUG, category, message)

    fun clear() {
        _logs.value = emptyList()
    }

    fun exportAsText(entries: List<LogEntry> = _logs.value): String = buildString {
        for (e in entries) {
            val ts = synchronized(timeFormat) { timeFormat.format(Date(e.timestampMs)) }
            appendLine("[$ts] [${e.level.tag}] [${e.category.label}] ${e.message}")
        }
    }

    fun writeLogsToFile(file: File, entries: List<LogEntry> = _logs.value) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(exportAsText(entries))
        }
    }
}
