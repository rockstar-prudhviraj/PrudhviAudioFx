package com.prudhviaudiofx.app.service

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.prudhviaudiofx.app.model.AppTheme
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.FxRoutingMode
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.model.ReverbMode
import com.prudhviaudiofx.app.model.WindowScale

object FxPreferences {
    private const val TAG = "PrudhviAudioFx"
    private const val PREFS_NAME = "PrudhviAudioFx_prefs"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_PRESET = "selected_preset"
    private const val KEY_BASS = "bass_db"
    private const val KEY_MID = "mid_db"
    private const val KEY_TREBLE = "treble_db"
    private const val KEY_SURROUND = "surround_3d"
    private const val KEY_EIGHT_D = "eight_d"
    private const val KEY_EIGHT_D_RATE = "eight_d_rate"
    private const val KEY_LOUDNESS = "loudness_mb"
    private const val KEY_REVERB_MODE = "reverb_mode"
    private const val KEY_REVERB_AMOUNT = "reverb_amount"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val KEY_THEME = "theme"
    private const val KEY_ROUTING_MODE = "routing_mode"
    private const val KEY_FOCUS_MODE = "focus_mode"
    private const val KEY_LIVE_AI = "live_ai_enabled"
    private const val KEY_WINDOW_SCALE = "window_scale"

    fun load(context: Context): OmniFxState {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val themeName = prefs.safeString(KEY_THEME, AppTheme.PURPLE.name)
            val routingName = prefs.safeString(KEY_ROUTING_MODE, FxRoutingMode.GLOBAL_MIX.name)
            val reverbName = prefs.safeString(KEY_REVERB_MODE, ReverbMode.OFF.name)
            val focusName = prefs.safeString(KEY_FOCUS_MODE, AudioFocus.FULL.name)
            val windowScaleName = prefs.safeString(KEY_WINDOW_SCALE, WindowScale.STANDARD.name)

            OmniFxState(
                enabled = prefs.safeBoolean(KEY_ENABLED, true),
                selectedPreset = prefs.safeString(KEY_PRESET, "Flat"),
                bassDb = prefs.safeFloat(KEY_BASS, 0f),
                midDb = prefs.safeFloat(KEY_MID, 0f),
                trebleDb = prefs.safeFloat(KEY_TREBLE, 0f),
                surround3d = prefs.safeInt(KEY_SURROUND, 0),
                eightD = prefs.safeBoolean(KEY_EIGHT_D, false),
                eightDRate = prefs.safeFloat(KEY_EIGHT_D_RATE, 0.25f),
                loudnessBoostMb = prefs.safeInt(KEY_LOUDNESS, 0),
                reverbMode = ReverbMode.entries.firstOrNull { it.name == reverbName } ?: ReverbMode.OFF,
                reverbAmount = prefs.safeFloat(KEY_REVERB_AMOUNT, 0f),
                playbackSpeed = prefs.safeFloat(KEY_PLAYBACK_SPEED, 1.0f),
                theme = AppTheme.entries.firstOrNull { it.name == themeName } ?: AppTheme.PURPLE,
                routingMode = FxRoutingMode.entries.firstOrNull { it.name == routingName }
                    ?: FxRoutingMode.GLOBAL_MIX,
                focusMode = AudioFocus.entries.firstOrNull { it.name == focusName } ?: AudioFocus.FULL,
                liveAiEnabled = prefs.safeBoolean(KEY_LIVE_AI, false),
                windowScale = WindowScale.entries.firstOrNull { it.name == windowScaleName }
                    ?: WindowScale.STANDARD,
            ).sanitized()
        }.onFailure { error ->
            Log.w(TAG, "Failed to load preferences, using defaults: ${error.message}")
        }.getOrDefault(OmniFxState())
    }

    fun save(context: Context, state: OmniFxState) {
        val safe = state.sanitized()
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                putBoolean(KEY_ENABLED, safe.enabled)
                putString(KEY_PRESET, safe.selectedPreset)
                putFloat(KEY_BASS, safe.bassDb)
                putFloat(KEY_MID, safe.midDb)
                putFloat(KEY_TREBLE, safe.trebleDb)
                putInt(KEY_SURROUND, safe.surround3d)
                putBoolean(KEY_EIGHT_D, safe.eightD)
                putFloat(KEY_EIGHT_D_RATE, safe.eightDRate)
                putInt(KEY_LOUDNESS, safe.loudnessBoostMb)
                putString(KEY_REVERB_MODE, safe.reverbMode.name)
                putFloat(KEY_REVERB_AMOUNT, safe.reverbAmount)
                putFloat(KEY_PLAYBACK_SPEED, safe.playbackSpeed)
                putString(KEY_THEME, safe.theme.name)
                putString(KEY_ROUTING_MODE, safe.routingMode.name)
                putString(KEY_FOCUS_MODE, safe.focusMode.name)
                putBoolean(KEY_LIVE_AI, safe.liveAiEnabled)
                putString(KEY_WINDOW_SCALE, safe.windowScale.name)
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to save preferences: ${error.message}")
        }
    }

    private fun SharedPreferences.safeBoolean(key: String, default: Boolean): Boolean =
        runCatching { getBoolean(key, default) }.getOrDefault(default)

    private fun SharedPreferences.safeInt(key: String, default: Int): Int =
        runCatching { getInt(key, default) }.getOrDefault(default)

    private fun SharedPreferences.safeFloat(key: String, default: Float): Float =
        runCatching {
            val value = getFloat(key, default)
            if (value.isFinite()) value else default
        }.getOrDefault(default)

    private fun SharedPreferences.safeString(key: String, default: String): String =
        runCatching { getString(key, default) ?: default }.getOrDefault(default)
}
