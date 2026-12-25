package com.omninewaudiofx.app.service

import android.content.Context
import androidx.core.content.edit
import com.omninewaudiofx.app.model.AppTheme
import com.omninewaudiofx.app.model.FxRoutingMode
import com.omninewaudiofx.app.model.OmniFxState

object FxPreferences {
    private const val PREFS_NAME = "prudhviaudiofx_prefs"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_PRESET = "selected_preset"
    private const val KEY_BASS = "bass_db"
    private const val KEY_MID = "mid_db"
    private const val KEY_TREBLE = "treble_db"
    private const val KEY_SURROUND = "surround_3d"
    private const val KEY_EIGHT_D = "eight_d"
    private const val KEY_EIGHT_D_RATE = "eight_d_rate"
    private const val KEY_LOUDNESS = "loudness_mb"
    private const val KEY_THEME = "theme"
    private const val KEY_ROUTING_MODE = "routing_mode"

    fun load(context: Context): OmniFxState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val themeName = prefs.getString(KEY_THEME, AppTheme.PURPLE.name)
        val routingName = prefs.getString(KEY_ROUTING_MODE, FxRoutingMode.GLOBAL_MIX.name)

        return OmniFxState(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            selectedPreset = prefs.getString(KEY_PRESET, "Flat") ?: "Flat",
            bassDb = prefs.getFloat(KEY_BASS, 0f).coerceIn(-12f, 15f),
            midDb = prefs.getFloat(KEY_MID, 0f).coerceIn(-12f, 12f),
            trebleDb = prefs.getFloat(KEY_TREBLE, 0f).coerceIn(-12f, 12f),
            surround3d = prefs.getInt(KEY_SURROUND, 0).coerceIn(0, 1000),
            eightD = prefs.getBoolean(KEY_EIGHT_D, false),
            eightDRate = prefs.getFloat(KEY_EIGHT_D_RATE, 0.25f).coerceIn(0.1f, 1.5f),
            loudnessBoostMb = prefs.getInt(KEY_LOUDNESS, 0).coerceIn(0, 1500),
            theme = AppTheme.entries.firstOrNull { it.name == themeName } ?: AppTheme.PURPLE,
            routingMode = FxRoutingMode.entries.firstOrNull { it.name == routingName }
                ?: FxRoutingMode.GLOBAL_MIX,
        )
    }

    fun save(context: Context, state: OmniFxState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, state.enabled)
            putString(KEY_PRESET, state.selectedPreset)
            putFloat(KEY_BASS, state.bassDb)
            putFloat(KEY_MID, state.midDb)
            putFloat(KEY_TREBLE, state.trebleDb)
            putInt(KEY_SURROUND, state.surround3d)
            putBoolean(KEY_EIGHT_D, state.eightD)
            putFloat(KEY_EIGHT_D_RATE, state.eightDRate)
            putInt(KEY_LOUDNESS, state.loudnessBoostMb)
            putString(KEY_THEME, state.theme.name)
            putString(KEY_ROUTING_MODE, state.routingMode.name)
        }
    }
}
