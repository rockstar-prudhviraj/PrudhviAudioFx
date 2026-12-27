package com.prudhviaudiofx.app

import android.app.Application
import android.util.Log
import com.prudhviaudiofx.app.ai.AiStemSeparator
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.safety.CrashWatchdog
import com.prudhviaudiofx.app.service.FxPreferences

/**
 * Application entry point that initializes the Anti-Crash Watchdog before any Service or Activity.
 *
 * If a rapid crash loop is detected (previous unclean exit within 15 s), Safe Mode automatically
 * resets heavy/experimental DSP flags (`focusMode = FULL`, `liveAiEnabled = false`, `eightD = false`)
 * so the user can always reopen the app cleanly. Also releases cached native ONNX memory under
 * Android memory pressure to avoid Low Memory Kills (LMK).
 */
class OmniApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val launch = CrashWatchdog.install(this)
        if (launch.safeModeActivated) {
            Log.w(
                TAG,
                "Safe Mode activated after rapid crash loop (streak=${launch.crashStreak}); resetting heavy DSP flags",
            )
            runCatching {
                val saved = FxPreferences.load(this)
                val safe = saved.copy(
                    focusMode = AudioFocus.FULL,
                    liveAiEnabled = false,
                    eightD = false,
                    playbackSpeed = 1.0f,
                ).sanitized()
                FxPreferences.save(this, safe)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            Log.i(TAG, "Memory trim (level=$level); releasing cached ONNX session and idle buffers")
            runCatching { AiStemSeparator.releaseSession() }
            runCatching { com.prudhviaudiofx.app.service.OmniFxService.releaseHeavyCaches(critical = false) }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Log.w(TAG, "System low memory; releasing cached ONNX session and idle buffers")
        runCatching { AiStemSeparator.releaseSession() }
        runCatching { com.prudhviaudiofx.app.service.OmniFxService.releaseHeavyCaches(critical = true) }
    }

    companion object {
        private const val TAG = "PrudhviAudioFx"
    }
}
