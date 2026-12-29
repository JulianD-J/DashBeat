package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticLogCategory(val badge: String) {
    CRASH("CRASH"),
    AERODASH("AERODASH"),
    PLAYBACK("AUDIO"),
    SCAN("SCAN"),
    PERF("PERF")
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMs: Long,
    val category: DiagnosticLogCategory,
    val title: String,
    val details: String = "",
    val isError: Boolean = false
) {
    fun formattedTime(): String {
        val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }
}

data class StartupMetricsSnapshot(
    val appOnCreateMs: Long = 0L,
    val firstFrameTotalMs: Long = 0L,
    val activityCreateToFirstFrameMs: Long = 0L,
    val totalRamMb: Long = 0L,
    val availRamMb: Long = 0L,
    val lowMemory: Boolean = false,
    val isCarFastModeActive: Boolean = false,
    val lastTrimLevel: String = "OK"
)

object StartupPerformanceTracker {
    @Volatile
    private var appStartElapsedMs: Long = 0L

    @Volatile
    private var activityStartElapsedMs: Long = 0L

    @Volatile
    private var appOnCreateDurationMs: Long = 0L

    @Volatile
    private var firstFrameRecorded: Boolean = false

    @Volatile
    private var firstFrameTotalMs: Long = 0L

    @Volatile
    private var activityToFirstFrameMs: Long = 0L

    @Volatile
    private var lastTrimLevel: String = "OK"

    fun markAppStart(): Long {
        val now = SystemClock.elapsedRealtime()
        appStartElapsedMs = now
        return now
    }

    fun markAppOnCreateFinished(startElapsedMs: Long) {
        appOnCreateDurationMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
    }

    fun markActivityOnCreate() {
        activityStartElapsedMs = SystemClock.elapsedRealtime()
    }

    fun markFirstFrameRendered(logStore: CrashAndAeroLogStore? = null): Boolean {
        if (firstFrameRecorded) return false
        firstFrameRecorded = true
        val now = SystemClock.elapsedRealtime()
        if (appStartElapsedMs > 0L) {
            firstFrameTotalMs = (now - appStartElapsedMs).coerceAtLeast(0L)
        }
        if (activityStartElapsedMs > 0L) {
            activityToFirstFrameMs = (now - activityStartElapsedMs).coerceAtLeast(0L)
        }
        logStore?.record(
            category = DiagnosticLogCategory.PERF,
            title = "First frame rendered (${firstFrameTotalMs}ms total)",
            details = "App.onCreate=${appOnCreateDurationMs}ms • Activity->Frame1=${activityToFirstFrameMs}ms • API ${Build.VERSION.SDK_INT}",
            isError = false
        )
        return true
    }

    fun markTrimMemory(level: Int, logStore: CrashAndAeroLogStore? = null) {
        lastTrimLevel = "TRIM_$level"
        if (level >= 15) { // ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            logStore?.record(
                category = DiagnosticLogCategory.PERF,
                title = "Low memory warning ($lastTrimLevel)",
                details = "Android requested cache release on ${Build.MODEL}",
                isError = true
            )
        }
    }

    fun snapshot(context: Context, carFastModeActive: Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q): StartupMetricsSnapshot {
        var totalMb = 0L
        var availMb = 0L
        var lowMem = false
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                totalMb = info.totalMem / (1024L * 1024L)
                availMb = info.availMem / (1024L * 1024L)
                lowMem = info.lowMemory
            }
        }
        return StartupMetricsSnapshot(
            appOnCreateMs = appOnCreateDurationMs,
            firstFrameTotalMs = firstFrameTotalMs,
            activityCreateToFirstFrameMs = activityToFirstFrameMs,
            totalRamMb = totalMb,
            availRamMb = availMb,
            lowMemory = lowMem,
            isCarFastModeActive = carFastModeActive,
            lastTrimLevel = lastTrimLevel
        )
    }
}

/**
 * Bounded local crash & AeroDash diagnostic event log (max 40 entries).
 * Persists crashes synchronously via commit() so stack traces survive abrupt process death.
 */
class CrashAndAeroLogStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(loadEntriesInternal())
    val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

    val crashCount: Int
        get() = _entries.value.count { it.category == DiagnosticLogCategory.CRASH }

    val errorCount: Int
        get() = _entries.value.count { it.isError }

    fun recordCrash(threadName: String, throwable: Throwable) {
        val stackSnippet = runCatching {
            throwable.stackTraceToString().lineSequence().take(18).joinToString("\n")
        }.getOrDefault(throwable.message.orEmpty())
        val details = buildString {
            appendLine("Thread: $threadName")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • API ${Build.VERSION.SDK_INT}")
            appendLine("Exception: ${throwable.javaClass.simpleName}: ${throwable.message ?: "(no message)"}")
            append(stackSnippet)
        }.take(MAX_DETAILS_CHARS)

        record(
            category = DiagnosticLogCategory.CRASH,
            title = "${throwable.javaClass.simpleName}: ${throwable.message?.take(80) ?: "Crash"}",
            details = details,
            isError = true,
            commitSync = true
        )
    }

    fun recordAeroDashEvent(title: String, details: String = "", isError: Boolean = false) {
        record(
            category = DiagnosticLogCategory.AERODASH,
            title = title,
            details = details,
            isError = isError,
            commitSync = false
        )
    }

    fun record(
        category: DiagnosticLogCategory,
        title: String,
        details: String = "",
        isError: Boolean = false,
        commitSync: Boolean = false
    ) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val nextId = maxOf(now, (_entries.value.maxOfOrNull { it.id } ?: 0L) + 1L)
            val newEntry = DiagnosticLogEntry(
                id = nextId,
                timestampMs = now,
                category = category,
                title = title.take(140),
                details = details.take(MAX_DETAILS_CHARS),
                isError = isError
            )
            val updated = (listOf(newEntry) + _entries.value).take(MAX_ENTRIES)
            saveEntriesInternal(updated, commitSync)
            _entries.value = updated
        }
    }

    fun clearAll() {
        synchronized(lock) {
            prefs.edit().remove(KEY_LOG_JSON).commit()
            _entries.value = emptyList()
        }
    }

    fun buildFormattedReport(
        trackCount: Int = 0,
        carFastModeActive: Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q,
        extraHeader: String = ""
    ): String {
        val metrics = StartupPerformanceTracker.snapshot(appContext, carFastModeActive)
        val sb = StringBuilder()
        sb.appendLine("=== DashBeat Diagnostic Report ===")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("RAM: ${metrics.availRamMb} MB free / ${metrics.totalRamMb} MB total (low=${metrics.lowMemory})")
        sb.appendLine("Startup: total=${metrics.firstFrameTotalMs}ms • appOnCreate=${metrics.appOnCreateMs}ms • activity=${metrics.activityCreateToFirstFrameMs}ms")
        sb.appendLine("CarFastMode: ${metrics.isCarFastModeActive} • Tracks=$trackCount • Trim=${metrics.lastTrimLevel}")
        if (extraHeader.isNotBlank()) {
            sb.appendLine(extraHeader)
        }
        sb.appendLine("Logs (${_entries.value.size}):")
        if (_entries.value.isEmpty()) {
            sb.appendLine("  (No events recorded)")
        } else {
            _entries.value.forEach { e ->
                sb.appendLine("[${e.formattedTime()}] [${e.category.badge}]${if (e.isError) " [ERR]" else ""} ${e.title}")
                if (e.details.isNotBlank()) {
                    e.details.lineSequence().take(10).forEach { line ->
                        sb.appendLine("    $line")
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun loadEntriesInternal(): List<DiagnosticLogEntry> {
        val raw = prefs.getString(KEY_LOG_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = ArrayList<DiagnosticLogEntry>(arr.length().coerceAtMost(MAX_ENTRIES))
            for (i in 0 until arr.length().coerceAtMost(MAX_ENTRIES)) {
                val obj = arr.optJSONObject(i) ?: continue
                val cat = runCatching {
                    DiagnosticLogCategory.valueOf(obj.optString("category", DiagnosticLogCategory.AERODASH.name))
                }.getOrDefault(DiagnosticLogCategory.AERODASH)
                result.add(
                    DiagnosticLogEntry(
                        id = obj.optLong("id", System.currentTimeMillis() - i),
                        timestampMs = obj.optLong("ts", System.currentTimeMillis()),
                        category = cat,
                        title = obj.optString("title", ""),
                        details = obj.optString("details", ""),
                        isError = obj.optBoolean("err", false)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun saveEntriesInternal(entries: List<DiagnosticLogEntry>, commitSync: Boolean) {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { e ->
            val obj = JSONObject()
                .put("id", e.id)
                .put("ts", e.timestampMs)
                .put("category", e.category.name)
                .put("title", e.title)
                .put("details", e.details)
                .put("err", e.isError)
            arr.put(obj)
        }
        val editor = prefs.edit().putString(KEY_LOG_JSON, arr.toString())
        if (commitSync) editor.commit() else editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "dashbeat_diag_logs"
        private const val KEY_LOG_JSON = "entries_json"
        private const val MAX_ENTRIES = 40
        private const val MAX_DETAILS_CHARS = 1800
    }
}
