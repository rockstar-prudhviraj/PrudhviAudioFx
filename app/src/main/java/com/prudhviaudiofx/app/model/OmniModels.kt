package com.prudhviaudiofx.app.model

import kotlin.math.abs

enum class AppTheme(val label: String) {
    PURPLE("Violet"),
    BLUE("Cyan"),
    GREEN("Emerald"),
    SUNSET("Sunset"),
    SLATE("Titanium"),
}

enum class FxRoutingMode(val label: String, val description: String) {
    GLOBAL_MIX(
        label = "All Apps (Global)",
        description = "Applies FX to all apps via Session 0 without double-processing",
    ),
    AUTO_PER_APP(
        label = "Per-App Auto",
        description = "Hooks each app's audio session; falls back to Session 0 when idle",
    ),
    DUAL(
        label = "Global + Apps",
        description = "Attaches both Session 0 and app sessions for ROMs that bypass Session 0",
    ),
}

enum class ReverbMode(
    val label: String,
    val feedback: Float,
    val damping: Float,
    val roomScale: Float,
) {
    OFF("Off", feedback = 0f, damping = 0.5f, roomScale = 0.5f),
    SMALL_ROOM("Room", feedback = 0.52f, damping = 0.45f, roomScale = 0.65f),
    MEDIUM_HALL("Hall", feedback = 0.72f, damping = 0.38f, roomScale = 0.90f),
    LARGE_HALL("Cathedral", feedback = 0.84f, damping = 0.48f, roomScale = 1.15f),
    PLATE("Plate", feedback = 0.68f, damping = 0.25f, roomScale = 0.78f),
}

enum class PresetCategory(val label: String) {
    ALL("All"),
    VIBES("Vibes"),
    SPATIAL("Spatial"),
    GENRE("Genre"),
    ESSENTIALS("Essentials"),
}

enum class AudioFocus(
    val label: String,
    val shortLabel: String,
    val tagline: String,
) {
    FULL("Full Mix", "Full", "Original stereo mix"),
    MUSIC_ONLY("Only Music", "Music", "Softens lead vocals, widens music"),
    INSTRUMENTS_ONLY("Only Instruments", "Instr.", "Removes center vocals (~-42 dB)"),
    VOICE_ONLY("Only Voice", "Voice", "Isolates center vocals, cuts bass/music"),
}

enum class WindowScale(
    val label: String,
    val shortLabel: String,
) {
    COMPACT("Compact", "Small"),
    STANDARD("Standard", "Normal"),
    EXPANDED("Expanded", "Large"),
}

data class ConnectedSession(
    val sessionId: Int,
    val packageName: String,
)

data class OmniPreset(
    val name: String,
    val tagline: String,
    val category: PresetCategory,
    val bassDb: Float,
    val midDb: Float,
    val trebleDb: Float,
    val surround3d: Int,
    val eightD: Boolean = false,
    val eightDRate: Float = 0.25f,
    val loudnessBoostMb: Int = 0,
    val reverbMode: ReverbMode = ReverbMode.OFF,
    val reverbAmount: Float = 0f,
    val playbackSpeed: Float = 1.0f,
)

data class OmniFxState(
    val enabled: Boolean = true,
    val selectedPreset: String = "Flat",
    val bassDb: Float = 0f,
    val midDb: Float = 0f,
    val trebleDb: Float = 0f,
    val surround3d: Int = 0,
    val eightD: Boolean = false,
    val eightDRate: Float = 0.25f,
    val loudnessBoostMb: Int = 0,
    val reverbMode: ReverbMode = ReverbMode.OFF,
    val reverbAmount: Float = 0f,
    val playbackSpeed: Float = 1.0f,
    val theme: AppTheme = AppTheme.PURPLE,
    val routingMode: FxRoutingMode = FxRoutingMode.GLOBAL_MIX,
    val focusMode: AudioFocus = AudioFocus.FULL,
    val liveAiEnabled: Boolean = false,
    val windowScale: WindowScale = WindowScale.STANDARD,
) {
    val needsCaptureForFullEffect: Boolean
        get() = eightD ||
            (abs(finiteOrDefault(playbackSpeed, 1.0f) - 1.0f) >= 0.01f) ||
            (focusMode != AudioFocus.FULL)

    fun applyPreset(preset: OmniPreset): OmniFxState = copy(
        selectedPreset = preset.name,
        bassDb = preset.bassDb,
        midDb = preset.midDb,
        trebleDb = preset.trebleDb,
        surround3d = preset.surround3d,
        eightD = preset.eightD,
        eightDRate = preset.eightDRate,
        loudnessBoostMb = preset.loudnessBoostMb,
        reverbMode = preset.reverbMode,
        reverbAmount = preset.reverbAmount,
        playbackSpeed = preset.playbackSpeed,
    ).sanitized()

    fun sanitized(): OmniFxState = copy(
        selectedPreset = selectedPreset.ifBlank { "Custom" },
        bassDb = finiteOrDefault(bassDb, 0f).coerceIn(-12f, 15f),
        midDb = finiteOrDefault(midDb, 0f).coerceIn(-12f, 12f),
        trebleDb = finiteOrDefault(trebleDb, 0f).coerceIn(-12f, 12f),
        surround3d = surround3d.coerceIn(0, 1000),
        eightDRate = finiteOrDefault(eightDRate, 0.25f).coerceIn(0.1f, 1.5f),
        loudnessBoostMb = loudnessBoostMb.coerceIn(0, 1500),
        reverbAmount = finiteOrDefault(reverbAmount, 0f).coerceIn(0f, 1f),
        playbackSpeed = finiteOrDefault(playbackSpeed, 1.0f).coerceIn(0.65f, 1.35f),
    )

    companion object {
        fun finiteOrDefault(value: Float, fallback: Float): Float =
            if (value.isFinite()) value else fallback

        fun finiteOrDefault(value: Double, fallback: Double): Double =
            if (value.isFinite()) value else fallback
    }
}

val OmniPresets = listOf(
    OmniPreset(
        name = "Flat",
        tagline = "Pure studio reference",
        category = PresetCategory.ESSENTIALS,
        bassDb = 0f,
        midDb = 0f,
        trebleDb = 0f,
        surround3d = 0,
    ),
    OmniPreset(
        name = "Slowed + Reverb",
        tagline = "0.84x • Cathedral wash",
        category = PresetCategory.VIBES,
        bassDb = 6f,
        midDb = 1f,
        trebleDb = -2f,
        surround3d = 650,
        loudnessBoostMb = 200,
        reverbMode = ReverbMode.LARGE_HALL,
        reverbAmount = 0.72f,
        playbackSpeed = 0.84f,
    ),
    OmniPreset(
        name = "Ultra Slowed",
        tagline = "0.74x • Deep midnight drift",
        category = PresetCategory.VIBES,
        bassDb = 9f,
        midDb = 0f,
        trebleDb = -4f,
        surround3d = 800,
        loudnessBoostMb = 250,
        reverbMode = ReverbMode.LARGE_HALL,
        reverbAmount = 0.85f,
        playbackSpeed = 0.74f,
    ),
    OmniPreset(
        name = "Nightcore",
        tagline = "1.22x • Bright sped-up pop",
        category = PresetCategory.VIBES,
        bassDb = 3f,
        midDb = 2f,
        trebleDb = 6f,
        surround3d = 350,
        loudnessBoostMb = 300,
        reverbMode = ReverbMode.SMALL_ROOM,
        reverbAmount = 0.15f,
        playbackSpeed = 1.22f,
    ),
    OmniPreset(
        name = "Lo-Fi Chill",
        tagline = "0.94x • Warm mellow room",
        category = PresetCategory.VIBES,
        bassDb = 5f,
        midDb = 1f,
        trebleDb = -6f,
        surround3d = 400,
        loudnessBoostMb = 100,
        reverbMode = ReverbMode.SMALL_ROOM,
        reverbAmount = 0.40f,
        playbackSpeed = 0.94f,
    ),
    OmniPreset(
        name = "Late Night",
        tagline = "0.98x • Soft warm comfort",
        category = PresetCategory.VIBES,
        bassDb = 4f,
        midDb = 2f,
        trebleDb = -3f,
        surround3d = 300,
        loudnessBoostMb = 150,
        reverbMode = ReverbMode.SMALL_ROOM,
        reverbAmount = 0.25f,
        playbackSpeed = 0.98f,
    ),
    OmniPreset(
        name = "Deep Reverb",
        tagline = "Wide echoing cathedral",
        category = PresetCategory.SPATIAL,
        bassDb = 3f,
        midDb = 1f,
        trebleDb = 2f,
        surround3d = 850,
        loudnessBoostMb = 200,
        reverbMode = ReverbMode.LARGE_HALL,
        reverbAmount = 0.78f,
        playbackSpeed = 1.0f,
    ),
    OmniPreset(
        name = "8D Orbit",
        tagline = "Rotating 360° soundfield",
        category = PresetCategory.SPATIAL,
        bassDb = 4f,
        midDb = 1f,
        trebleDb = 3f,
        surround3d = 750,
        eightD = true,
        eightDRate = 0.35f,
        loudnessBoostMb = 250,
        reverbMode = ReverbMode.MEDIUM_HALL,
        reverbAmount = 0.35f,
    ),
    OmniPreset(
        name = "3D Theater",
        tagline = "Cinematic wide stage",
        category = PresetCategory.SPATIAL,
        bassDb = 6f,
        midDb = 2f,
        trebleDb = 4f,
        surround3d = 950,
        loudnessBoostMb = 350,
        reverbMode = ReverbMode.MEDIUM_HALL,
        reverbAmount = 0.45f,
    ),
    OmniPreset(
        name = "Bass Boost",
        tagline = "Deep punchy sub-lows",
        category = PresetCategory.GENRE,
        bassDb = 11f,
        midDb = -1f,
        trebleDb = 2f,
        surround3d = 250,
        loudnessBoostMb = 450,
    ),
    OmniPreset(
        name = "Club Bass",
        tagline = "Heavy EDM party energy",
        category = PresetCategory.GENRE,
        bassDb = 13f,
        midDb = 1f,
        trebleDb = 6f,
        surround3d = 550,
        loudnessBoostMb = 950,
        reverbMode = ReverbMode.PLATE,
        reverbAmount = 0.30f,
    ),
    OmniPreset(
        name = "Electronic",
        tagline = "Tight synth V-curve",
        category = PresetCategory.GENRE,
        bassDb = 9f,
        midDb = -2f,
        trebleDb = 7f,
        surround3d = 600,
        loudnessBoostMb = 500,
        reverbMode = ReverbMode.PLATE,
        reverbAmount = 0.25f,
    ),
    OmniPreset(
        name = "Acoustic",
        tagline = "Natural strings & warmth",
        category = PresetCategory.GENRE,
        bassDb = 3f,
        midDb = 3f,
        trebleDb = 5f,
        surround3d = 300,
        loudnessBoostMb = 100,
        reverbMode = ReverbMode.SMALL_ROOM,
        reverbAmount = 0.22f,
    ),
    OmniPreset(
        name = "Vocal Clear",
        tagline = "Crisp voice & podcasts",
        category = PresetCategory.ESSENTIALS,
        bassDb = -3f,
        midDb = 7f,
        trebleDb = 4f,
        surround3d = 150,
        loudnessBoostMb = 250,
    ),
)
