package com.prudhviaudiofx.app.safety

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

data class WatchdogLaunchState(
    val uncleanPreviousExit: Boolean = false,
    val safeModeActivated: Boolean = false,
    val crashStreak: Int = 0,
    val previousStartMs: Long = 0L,
)

/**
 * Anti-Crash Watchdog & Safe Mode Recovery for PrudhviAudioFx Android v1.3.
 *
 * - Writes an active-session marker on startup (`crash_state.json`) and clears it on clean shutdown.
 * - Detects rapid crash loops (unclean restart within [SAFE_MODE_WINDOW_MS] = 15s) and triggers
 *   Safe Mode recovery so broken heavy DSP/AI states never trap the user in a crash loop.
 * - Installs a guarded global uncaught exception handler that runs cleanup hooks and logs a bounded
 *   crash trace to `crash.log` (max 256 KB) before chaining to the platform handler.
 */
object CrashWatchdog {
    private const val TAG = "PrudhviWatchdog"
    private const val STATE_FILENAME = "crash_state.json"
    private const val LOG_FILENAME = "crash.log"
    private const val MAX_LOG_BYTES = 256L * 1024L
    const val SAFE_MODE_WINDOW_MS = 15_000L

    private val installed = AtomicBoolean(false)
    private val handlingCrash = AtomicBoolean(false)
    private val cleanupHooks = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var lastLaunchState: WatchdogLaunchState = WatchdogLaunchState()
        private set

    fun install(context: Context): WatchdogLaunchState {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val state = checkAndMarkSession(stateFile(ctx), System.currentTimeMillis())
        lastLaunchState = state

        if (installed.compareAndSet(false, true)) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                if (handlingCrash.compareAndSet(false, true)) {
                    runCatching {
                        recordCrash(ctx, thread.name, throwable)
                        runCleanupHooksSafely()
                    }
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
        return state
    }

    fun registerCleanupHook(hook: () -> Unit) {
        cleanupHooks.add(hook)
    }

    fun unregisterCleanupHook(hook: () -> Unit) {
        cleanupHooks.remove(hook)
    }

    fun clearSessionMarker(context: Context? = appContext) {
        val ctx = context ?: return
        clearSessionMarker(stateFile(ctx))
    }

    fun hasCrashLog(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        val f = logFile(ctx)
        return f.isFile && f.length() > 0L
    }

    fun crashLogSizeBytes(context: Context? = appContext): Long {
        val ctx = context ?: return 0L
        val f = logFile(ctx)
        return if (f.isFile) f.length() else 0L
    }

    fun readCrashLogTail(context: Context? = appContext, maxChars: Int = 2000): String {
        val ctx = context ?: return ""
        val f = logFile(ctx)
        if (!f.isFile) return ""
        return runCatching {
            val text = f.readText()
            if (text.length <= maxChars) text else text.takeLast(maxChars)
        }.getOrDefault("")
    }

    fun clearCrashLog(context: Context? = appContext) {
        val ctx = context ?: return
        runCatching {
            val f = logFile(ctx)
            if (f.exists()) f.delete()
        }
    }

    fun clearSafeModeBanner() {
        lastLaunchState = lastLaunchState.copy(safeModeActivated = false)
    }

    /**
     * Pure-JVM testable session marker check and update.
     */
    fun checkAndMarkSession(file: File, nowMs: Long): WatchdogLaunchState {
        var unclean = false
        var prevStreak = 0
        var prevStart = 0L
        var safeMode = false

        runCatching {
            if (file.isFile) {
                val map = file.readLines()
                    .mapNotNull { line ->
                        val eq = line.indexOf('=')
                        if (eq > 0) line.substring(0, eq).trim() to line.substring(eq + 1).trim() else null
                    }
                    .toMap()
                val active = map["active"] == "true"
                prevStart = map["start_ms"]?.toLongOrNull() ?: 0L
                prevStreak = (map["crash_streak"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
                if (active && prevStart > 0L) {
                    unclean = true
                    val elapsed = (nowMs - prevStart).coerceAtLeast(0L)
                    if (elapsed <= SAFE_MODE_WINDOW_MS) {
                        prevStreak += 1
                        safeMode = true
                    } else {
                        prevStreak = 1
                    }
                } else {
                    prevStreak = 0
                }
            }
        }

        val newStreak = if (unclean) prevStreak else 0
        runCatching {
            file.parentFile?.mkdirs()
            val serialized = "active=true\nstart_ms=$nowMs\ncrash_streak=$newStreak\n"
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(serialized)
            if (!tmp.renameTo(file)) {
                file.writeText(serialized)
                tmp.delete()
            }
        }

        return WatchdogLaunchState(
            uncleanPreviousExit = unclean,
            safeModeActivated = safeMode,
            crashStreak = newStreak,
            previousStartMs = prevStart,
        )
    }

    /**
     * Pure-JVM testable clean exit marker clear.
     */
    fun clearSessionMarker(file: File) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText("active=false\nstart_ms=0\ncrash_streak=0\n")
        }
    }

    private fun runCleanupHooksSafely() {
        for (hook in cleanupHooks) {
            runCatching { hook() }
        }
    }

    private fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
        runCatching {
            val f = logFile(context)
            f.parentFile?.mkdirs()
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val entry = buildString {
                append("=== CRASH ").append(ts).append(" [thread=").append(threadName).append("] ===\n")
                append(sw.toString())
                append('\n')
            }

            if (f.isFile && (f.length() + entry.length) > MAX_LOG_BYTES) {
                val keepBytes = (MAX_LOG_BYTES / 2).toInt()
                val tail = runCatching {
                    java.io.RandomAccessFile(f, "r").use { raf ->
                        val start = (raf.length() - keepBytes).coerceAtLeast(0L)
                        raf.seek(start)
                        val buf = ByteArray((raf.length() - start).toInt())
                        raf.readFully(buf)
                        String(buf, Charsets.UTF_8)
                    }
                }.getOrDefault("")
                f.writeText("[...truncated older entries...]\n$tail$entry")
            } else {
                f.appendText(entry)
            }
            Log.e(TAG, "Recorded crash in ${f.name} on thread=$threadName", throwable)
        }
    }

    private fun stateFile(context: Context): File = File(context.filesDir, STATE_FILENAME)
    private fun logFile(context: Context): File = File(context.filesDir, LOG_FILENAME)
}
