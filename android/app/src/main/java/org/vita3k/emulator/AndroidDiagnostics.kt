package org.vita3k.emulator

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Base64
import android.util.Log
import org.vita3k.emulator.data.AppStorage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Persists Android frontend events and uncaught Java/Kotlin exceptions.
 * Native renderer diagnostics are written by Vita3K to vita3k.log.
 */
object AndroidDiagnostics {
    private const val TAG = "Vita3K-Diagnostics"
    private const val MAX_EVENT_LOG_BYTES = 512 * 1024L
    private const val MAX_EVENT_TAIL_BYTES = 48 * 1024
    private const val MAX_NATIVE_TAIL_BYTES = 180 * 1024
    private const val MAX_CRASH_TAIL_BYTES = 64 * 1024
    private const val MAX_NATIVE_TOMBSTONE_BYTES = 48 * 1024
    private const val DIAGNOSTICS_PREFS = "vita3k_diagnostics"
    private const val KEY_LAST_ACTIVE_GAME_ID = "last_active_game_id"
    private val ioLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeGameId: String = ""

    @JvmStatic
    fun install(context: Context) {
        val app = context.applicationContext
        synchronized(ioLock) {
            if (appContext != null) return
            appContext = app
            activeGameId = app.getSharedPreferences(DIAGNOSTICS_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST_ACTIVE_GAME_ID, "").orEmpty()
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                writeCrashReport(app, thread, error)
                try {
                    if (previous != null) {
                        previous.uncaughtException(thread, error)
                    } else {
                        Process.killProcess(Process.myPid())
                        exitProcess(10)
                    }
                } catch (handlerError: Throwable) {
                    Log.e(TAG, "Platform uncaught-exception handler failed after report was saved.", handlerError)
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
            }
        }
        record("PROCESS_START android=" + Build.VERSION.RELEASE +
            " api=" + Build.VERSION.SDK_INT +
            " device=" + Build.MANUFACTURER + " " + Build.MODEL)
    }

    @JvmStatic
    fun setActiveGameId(gameId: String?) {
        val normalized = gameId.orEmpty()
        activeGameId = normalized
        appContext?.getSharedPreferences(DIAGNOSTICS_PREFS, Context.MODE_PRIVATE)?.edit()?.let { preferences ->
            if (normalized.isBlank()) {
                preferences.remove(KEY_LAST_ACTIVE_GAME_ID)
            } else {
                preferences.putString(KEY_LAST_ACTIVE_GAME_ID, normalized)
            }
            preferences.apply()
        }
        record(if (normalized.isBlank()) "GAME_ID_CLEARED" else "GAME_START titleId=" + normalized)
    }

    @JvmStatic
    fun record(message: String) {
        val line = timestamp() + " | " + message
        Log.i(TAG, message)
        val app = appContext ?: return
        synchronized(ioLock) {
            runCatching {
                val directory = diagnosticsDirectory(app)
                val file = File(directory, "frontend-events.log")
                if (file.exists() && file.length() > MAX_EVENT_LOG_BYTES) {
                    val previous = File(directory, "frontend-events.previous.log")
                    previous.delete()
                    file.renameTo(previous)
                }
                file.appendText(line + "\n", Charsets.UTF_8)
            }.onFailure { Log.w(TAG, "Could not persist diagnostic event.", it) }
        }
    }

    @JvmStatic
    fun recordError(message: String, error: Throwable) {
        Log.e(TAG, message, error)
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        record(message + "\n" + writer.toString())
    }

    @JvmStatic
    fun buildReport(context: Context): String {
        val app = context.applicationContext
        val nativeLog = File(AppStorage.storageRootPath(app), "vita3k.log")
        val report = buildString {
            appendLine("Vita3K Android diagnostic report")
            appendLine("Generated: " + timestamp())
            appendLine("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
            appendLine("Device: " + Build.MANUFACTURER + " " + Build.MODEL)
            appendLine("Active / last known game: " + activeGameId.ifBlank { "none recorded" })
            appendLine("App package: " + app.packageName)
            appendLine()
            appendLine("===== Latest Java/Kotlin crash =====")
            appendLine(readTail(File(diagnosticsDirectory(app), "crash_latest.txt"), MAX_CRASH_TAIL_BYTES)
                .ifBlank { "No uncaught Java/Kotlin crash report has been recorded." })
            appendLine()
            appendLine("===== Android frontend events =====")
            appendLine(readTail(File(diagnosticsDirectory(app), "frontend-events.log"), MAX_EVENT_TAIL_BYTES)
                .ifBlank { "No frontend event log is available." })
            appendLine()
            appendLine("===== Vita3K native log (vita3k.log) =====")
            appendLine(readTail(nativeLog, MAX_NATIVE_TAIL_BYTES)
                .ifBlank { "vita3k.log is not available at: " + nativeLog.absolutePath })
            appendLine()
            appendLine("===== Android process exit history =====")
            appendLine(readHistoricalProcessExits(app))
            appendLine()
            appendLine("Note: Native tombstone protobuf is supplied by Android when available (Android 12+). The OS may return no trace or overwrite older traces.")
        }
        return report.takeLast(MAX_NATIVE_TAIL_BYTES + MAX_EVENT_TAIL_BYTES + MAX_CRASH_TAIL_BYTES + 96 * 1024)
    }

    private fun writeCrashReport(context: Context, thread: Thread, error: Throwable) {
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        val report = buildString {
            appendLine("Vita3K Android uncaught exception")
            appendLine("Timestamp: " + timestamp())
            appendLine("Thread: " + thread.name + " (id=" + thread.id + ")")
            appendLine("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
            appendLine("Device: " + Build.MANUFACTURER + " " + Build.MODEL)
            appendLine("Active game: " + activeGameId.ifBlank { "unknown" })
            appendLine()
            append(writer.toString())
        }
        synchronized(ioLock) {
            runCatching {
                val directory = diagnosticsDirectory(context)
                File(directory, "crash_latest.txt").writeText(report, Charsets.UTF_8)
                File(directory, "frontend-events.log").appendText(
                    timestamp() + " | FATAL_UNCAUGHT_EXCEPTION thread=" + thread.name +
                        " gameId=" + activeGameId + "\n",
                    Charsets.UTF_8
                )
            }.onFailure { Log.e(TAG, "Could not save the uncaught-exception report.", it) }
        }
        Log.e(TAG, "Uncaught exception report saved.", error)
    }

    private fun readHistoricalProcessExits(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "Historical process exit reasons require Android 11 (API 30) or newer."
        }

        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return "ActivityManager is unavailable."

        val exits = runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        }.getOrElse {
            return "Could not read historical process exit reasons: " + it.message.orEmpty()
        }
        if (exits.isEmpty()) {
            return "Android has no historical process exit records for this app."
        }

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
        return buildString {
            exits.forEachIndexed { index, exit ->
                appendLine("[$index] time=${dateFormat.format(Date(exit.timestamp))}")
                appendLine("  reason=${exitReasonName(exit.reason)} status=${exit.status}")
                appendLine("  process=${exit.processName} pid=${exit.pid}")
                appendLine("  pss=${exit.pss} KB rss=${exit.rss} KB")
                exit.description?.takeIf { it.isNotBlank() }?.let { appendLine("  description=$it") }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
                ) {
                    val trace = runCatching {
                        exit.traceInputStream?.use { input -> readLimitedBytes(input, MAX_NATIVE_TOMBSTONE_BYTES + 1) }
                    }.getOrNull()
                    if (trace == null || trace.isEmpty()) {
                        appendLine("  nativeTombstoneTrace=unavailable")
                    } else {
                        val truncated = trace.size > MAX_NATIVE_TOMBSTONE_BYTES
                        val payload = if (truncated) trace.copyOf(MAX_NATIVE_TOMBSTONE_BYTES) else trace
                        appendLine("  nativeTombstoneProtobufBase64Truncated=$truncated")
                        appendLine("  nativeTombstoneProtobufBase64=" + Base64.encodeToString(payload, Base64.NO_WRAP))
                    }
                }
            }
        }
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (output.size() < maxBytes) {
            val remaining = maxBytes - output.size()
            val count = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (count <= 0) break
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun exitReasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "CRASH_JAVA"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "UNKNOWN($reason)"
    }

    private fun diagnosticsDirectory(context: Context): File =
        File(context.filesDir, "diagnostics").apply { mkdirs() }

    private fun readTail(file: File, maxBytes: Int): String {
        if (!file.isFile || !file.canRead()) return ""
        return runCatching {
            FileInputStream(file).use { input ->
                val omitted = file.length() > maxBytes
                var remaining = (file.length() - maxBytes).coerceAtLeast(0L)
                while (remaining > 0L) {
                    val skipped = input.skip(remaining)
                    if (skipped <= 0L) break
                    remaining -= skipped
                }
                val content = input.readBytes().toString(Charsets.UTF_8)
                if (omitted) "[...earlier log bytes omitted...]\n" + content else content
            }
        }.getOrDefault("")
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
}
