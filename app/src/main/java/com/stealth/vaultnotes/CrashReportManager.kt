package com.stealth.vaultnotes

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.system.exitProcess

private val DIAGNOSTIC_CONTENT_URI_REGEX = Regex("""content://\S+""")
private val DIAGNOSTIC_FILE_URI_REGEX = Regex("""file://\S+""")
private val DIAGNOSTIC_APP_STORAGE_REGEX = Regex("""/data/(?:data|user/\d+)/\S+""")
private val DIAGNOSTIC_EXTERNAL_STORAGE_REGEX = Regex("""/(?:storage|sdcard|mnt)/\S+""")

internal fun redactDiagnosticText(value: String, cachePath: String? = null, filesPath: String? = null): String {
    var redacted = value
    if (!cachePath.isNullOrBlank()) redacted = redacted.replace(cachePath, "[app-cache]")
    if (!filesPath.isNullOrBlank()) redacted = redacted.replace(filesPath, "[app-private]")
    return redacted
        .replace(DIAGNOSTIC_CONTENT_URI_REGEX, "[content-uri]")
        .replace(DIAGNOSTIC_FILE_URI_REGEX, "[file-uri]")
        .replace(DIAGNOSTIC_APP_STORAGE_REGEX, "[app-storage]")
        .replace(DIAGNOSTIC_EXTERNAL_STORAGE_REGEX, "[external-storage]")
}

/**
 * Local-only crash diagnostics.
 *
 * Uncaught Java/Kotlin exceptions are written synchronously to app-private storage.
 */
object CrashReportManager {
    private const val PREFS_NAME = "crash_report_diagnostics"
    private const val KEY_BREADCRUMBS = "breadcrumbs"
    private const val KEY_VIEWER_ACTIVE = "viewer_active"
    private const val KEY_VIEWER_STATE = "viewer_state"
    private const val KEY_PENDING_NOTICE = "pending_report_notice"
    private const val MAX_BREADCRUMBS = 45

    private val installed = AtomicBoolean(false)
    private val stateLock = ReentrantLock()
    private val fileLock = ReentrantLock()
    private val breadcrumbs = ArrayDeque<String>(MAX_BREADCRUMBS)
    private var breadcrumbsSeeded = false

    @Volatile
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return

        val applicationContext = context.applicationContext
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeUncaughtExceptionReport(applicationContext, thread, throwable)
            } catch (_: Throwable) {
                // Never let diagnostics prevent Android's normal crash handling.
            }

            try {
                previousHandler?.uncaughtException(thread, throwable)
            } catch (_: Throwable) {
                // Fall through to process termination if a custom handler returns/fails.
            }

            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(10)
        }
    }

    fun beginSession(context: Context) {
        val prefs = preferences(context)
        stateLock.lock()
        try {
            breadcrumbs.clear()
            breadcrumbsSeeded = true
            appendBreadcrumbLocked(timestamp() + " | Application process started")
            prefs.edit()
                .putBoolean(KEY_VIEWER_ACTIVE, false)
                .putString(KEY_VIEWER_STATE, "")
                .putString(KEY_BREADCRUMBS, breadcrumbs.joinToString("\n"))
                .apply()
        } finally {
            stateLock.unlock()
        }
    }

    fun recordEvent(context: Context, event: String, error: Throwable? = null) {
        try {
            val prefs = preferences(context)
            val safeEvent = singleLine(redact(context, event)).take(1200)
            val errorSummary = if (error == null) {
                ""
            } else {
                val safeMessage = singleLine(redact(context, error.message.orEmpty())).take(300)
                val topFrame = error.stackTrace.firstOrNull()?.let {
                    singleLine(redact(context, it.toString())).take(300)
                }.orEmpty()
                " | ${error.javaClass.simpleName}: $safeMessage" +
                    if (topFrame.isNotBlank()) " @ $topFrame" else ""
            }
            val line = "${timestamp()} | $safeEvent$errorSummary"

            stateLock.lock()
            try {
                seedBreadcrumbsLocked(prefs)
                appendBreadcrumbLocked(line)
                prefs.edit()
                    .putString(KEY_BREADCRUMBS, breadcrumbs.joinToString("\n"))
                    .apply()
            } finally {
                stateLock.unlock()
            }
        } catch (_: Throwable) {
            // Diagnostics must never interrupt the app.
        }
    }

    fun setViewerState(
        context: Context,
        page: Int,
        mediaType: String,
        itemId: String
    ) {
        val state = "active=true page=$page mediaType=$mediaType item=${itemId.take(8)}"
        val prefs = preferences(context)
        stateLock.lock()
        try {
            seedBreadcrumbsLocked(prefs)
            appendBreadcrumbLocked("${timestamp()} | Viewer page selected: ${singleLine(state)}")
            prefs.edit()
                .putBoolean(KEY_VIEWER_ACTIVE, true)
                .putString(KEY_VIEWER_STATE, state)
                .putString(KEY_BREADCRUMBS, breadcrumbs.joinToString("\n"))
                .apply()
        } finally {
            stateLock.unlock()
        }
    }

    fun clearViewerState(context: Context, persistSynchronously: Boolean = false) {
        val locked = if (persistSynchronously) {
            try {
                stateLock.tryLock(150, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        } else {
            stateLock.lock()
            true
        }
        if (!locked) return
        try {
            val editor = preferences(context).edit()
                .putBoolean(KEY_VIEWER_ACTIVE, false)
                .putString(KEY_VIEWER_STATE, "")
            if (persistSynchronously) editor.commit() else editor.apply()
        } finally {
            stateLock.unlock()
        }
    }

    fun markAppBackgrounded(context: Context) {
        clearViewerState(context)
        recordEvent(context, "App moved to background")
    }

    /**
     * A native codec crash or OS process kill may bypass the Java uncaught handler.
     * If the previous process disappeared while the media viewer was active, preserve
     * that as a possible unexpected exit, without claiming a confirmed Java crash.
     */
    fun recoverPreviousUnexpectedExit(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(KEY_VIEWER_ACTIVE, false)) return

        val viewerState = prefs.getString(KEY_VIEWER_STATE, "unknown viewer state").orEmpty()
        val recentBreadcrumbs = readBreadcrumbsSnapshot(prefs)
        val report = buildString {
            appendLine("NOTES APP - POSSIBLE UNEXPECTED PROCESS EXIT")
            appendLine("This is not a confirmed Java crash. Android may have terminated the process, or a native component may have failed.")
            appendLine("Time detected: ${timestamp()}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android API: ${Build.VERSION.SDK_INT}")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine(heapSummary())
            appendLine("Last viewer state: $viewerState")
            appendLine()
            appendLine("Recent diagnostic events:")
            appendLine(recentBreadcrumbs.ifBlank { "No diagnostic events were recorded." })
        }
        writeReportFile(context, "possible-exit", report)
        clearViewerState(context, persistSynchronously = true)
    }

    fun consumePendingReportNotice(context: Context): Boolean {
        val prefs = preferences(context)
        val pending = prefs.getBoolean(KEY_PENDING_NOTICE, false)
        if (pending) prefs.edit().putBoolean(KEY_PENDING_NOTICE, false).apply()
        return pending
    }

    fun getLatestReportText(context: Context): String {
        fileLock.lock()
        try {
            val latest = latestReportFile(context) ?: return ""
            return try {
                latest.readText(Charsets.UTF_8)
            } catch (_: Exception) {
                ""
            }
        } finally {
            fileLock.unlock()
        }
    }

    fun getLatestReportFileName(context: Context): String {
        fileLock.lock()
        try {
            return latestReportFile(context)?.name ?: "notes-diagnostic-report.txt"
        } finally {
            fileLock.unlock()
        }
    }

    fun getStorageLocationDescription(): String =
        "App-private storage: filesDir/crash_reports"

    private fun latestReportFile(context: Context): File? {
        return reportDirectory(context).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            ?.firstOrNull()
    }

    private fun writeUncaughtExceptionReport(
        context: Context,
        thread: Thread,
        throwable: Throwable
    ) {
        val stackWriter = StringWriter()
        throwable.printStackTrace(PrintWriter(stackWriter))

        val prefs = preferences(context)
        val viewerState = prefs.getString(KEY_VIEWER_STATE, "not in viewer").orEmpty()
        val breadcrumbsSnapshot = try {
            if (stateLock.tryLock(150, TimeUnit.MILLISECONDS)) {
                try {
                    seedBreadcrumbsLocked(prefs)
                    breadcrumbs.joinToString("\n")
                } finally {
                    stateLock.unlock()
                }
            } else {
                prefs.getString(KEY_BREADCRUMBS, "").orEmpty()
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            prefs.getString(KEY_BREADCRUMBS, "").orEmpty()
        }

        val report = buildString {
            appendLine("NOTES APP - UNCAUGHT EXCEPTION")
            appendLine("Time: ${timestamp()}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android API: ${Build.VERSION.SDK_INT}")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine(heapSummary())
            appendLine("Last viewer state: $viewerState")
            appendLine()
            appendLine("Exception:")
            appendLine(redact(context, stackWriter.toString()))
            appendLine()
            appendLine("Recent diagnostic events:")
            appendLine(breadcrumbsSnapshot.ifBlank { "No diagnostic events were recorded." })
        }

        writeReportFile(context, "crash", report)
        clearViewerState(context, persistSynchronously = true)
    }

    private fun writeReportFile(context: Context, prefix: String, content: String) {
        val crashHandlerCall = prefix == "crash"
        val locked = if (crashHandlerCall) {
            try {
                fileLock.tryLock(250, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        } else {
            fileLock.lock()
            true
        }
        if (!locked) return

        try {
            val directory = reportDirectory(context)
            if (!directory.exists() && !directory.mkdirs()) return

            val file = File(directory, "$prefix-${fileTimestamp()}.txt")
            FileOutputStream(file).use { output ->
                output.write(redact(context, content).toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            preferences(context).edit().putBoolean(KEY_PENDING_NOTICE, true).commit()

            directory.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".txt") }
                ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
                ?.drop(10)
                ?.forEach { it.delete() }
        } finally {
            fileLock.unlock()
        }
    }

    private fun seedBreadcrumbsLocked(prefs: android.content.SharedPreferences) {
        if (breadcrumbsSeeded) return
        if (breadcrumbs.isEmpty()) {
            prefs.getString(KEY_BREADCRUMBS, "").orEmpty()
                .lineSequence()
                .filter { it.isNotBlank() }
                .toList()
                .takeLast(MAX_BREADCRUMBS)
                .forEach { breadcrumbs.addLast(singleLine(it)) }
        }
        breadcrumbsSeeded = true
    }

    private fun appendBreadcrumbLocked(entry: String) {
        if (breadcrumbs.size >= MAX_BREADCRUMBS) breadcrumbs.removeFirst()
        breadcrumbs.addLast(singleLine(entry))
    }

    private fun readBreadcrumbsSnapshot(prefs: android.content.SharedPreferences): String {
        return try {
            if (stateLock.tryLock(150, TimeUnit.MILLISECONDS)) {
                try {
                    seedBreadcrumbsLocked(prefs)
                    breadcrumbs.joinToString("\n")
                } finally {
                    stateLock.unlock()
                }
            } else {
                prefs.getString(KEY_BREADCRUMBS, "").orEmpty()
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            prefs.getString(KEY_BREADCRUMBS, "").orEmpty()
        }
    }

    private fun singleLine(value: String): String =
        value.replace('\r', ' ').replace('\n', ' ')

    private fun reportDirectory(context: Context): File =
        File(context.filesDir, "crash_reports")

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun heapSummary(): String {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        return "Java heap: used=${used / 1_048_576}MB total=${runtime.totalMemory() / 1_048_576}MB max=${runtime.maxMemory() / 1_048_576}MB"
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private fun fileTimestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())

    private fun redact(context: Context, value: String): String =
        redactDiagnosticText(value, context.cacheDir.absolutePath, context.filesDir.absolutePath)

    fun clearReports(context: Context): Boolean {
        fileLock.lock()
        try {
            val directory = reportDirectory(context)
            if (directory.exists()) {
                directory.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".txt") }
                    ?.forEach { it.delete() }
            }
            preferences(context).edit().putBoolean(KEY_PENDING_NOTICE, false).apply()
            return !directory.exists() || directory.listFiles()
                ?.none { it.isFile && it.name.endsWith(".txt") } == true
        } finally {
            fileLock.unlock()
        }
    }
}
