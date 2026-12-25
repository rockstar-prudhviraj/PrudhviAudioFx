package com.prudhviaudiofx.app.model

enum class AppTheme(val label: String) {
    PURPLE("Purple"),
    BLUE("Blue"),
    GREEN("Green"),
    SUNSET("Sunset"),
    SLATE("Slate")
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
        description = "Attaches both Session 0 and app sessions for ROMs that bypass Session 0"
    )
}

data class ConnectedSession(
    val sessionId: Int,
    val packageName: String
)

data class OmniPreset(
    val name: String,
    val bassDb: Float,
    val midDb: Float,
    val trebleDb: Float,
    val surround3d: Int,
    val eightD: Boolean,
    val eightDRate: Float,
    val loudnessBoostMb: Int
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
    val theme: AppTheme = AppTheme.PURPLE,
    val routingMode: FxRoutingMode = FxRoutingMode.GLOBAL_MIX
)

val OmniPresets = listOf(
    OmniPreset("Flat", 0f, 0f, 0f, 0, eightD = false, eightDRate = 0.25f, loudnessBoostMb = 0),
    OmniPreset("Bass Boost", 10f, -1f, 2f, 200, eightD = false, eightDRate = 0.25f, loudnessBoostMb = 400),
    OmniPreset("8D Orbit", 4f, 1f, 3f, 700, eightD = true, eightDRate = 0.35f, loudnessBoostMb = 250),
    OmniPreset("3D Theater", 5f, 2f, 4f, 900, eightD = false, eightDRate = 0.25f, loudnessBoostMb = 300),
    OmniPreset("Vocal", -2f, 6f, 4f, 150, eightD = false, eightDRate = 0.25f, loudnessBoostMb = 200),
    OmniPreset("Loud Club", 12f, 2f, 6f, 500, eightD = false, eightDRate = 0.25f, loudnessBoostMb = 900),
)
