package com.omninewaudiofx.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.omninewaudiofx.app.dsp.UniversalDspManager
import com.omninewaudiofx.app.model.AppTheme
import com.omninewaudiofx.app.model.ConnectedSession
import com.omninewaudiofx.app.model.FxRoutingMode
import com.omninewaudiofx.app.model.OmniFxState
import com.omninewaudiofx.app.model.OmniPresets
import com.omninewaudiofx.app.service.OmniFxService
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        OmniFxService.ensureRunning(applicationContext)
        handleIncomingAudioEffectPanelIntent(intent)

        setContent {
            val state by OmniFxService.stateFlow.collectAsState()
            val attachedSessions by OmniFxService.sessionsFlow.collectAsState()
            val knownApps by OmniFxService.knownAppsFlow.collectAsState()
            val globalMixFailed by OmniFxService.globalMixFailedFlow.collectAsState()
            val systemCaptureActive by OmniFxService.captureActiveFlow.collectAsState()
            val captureBlocked by OmniFxService.captureBlockedFlow.collectAsState()
            val captureError by OmniFxService.captureErrorFlow.collectAsState()
            val sleepRemainingSeconds by OmniFxService.sleepRemainingSecondsFlow.collectAsState()

            val notifPermission = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { }

            val projectionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                val resultData = result.data
                if ((result.resultCode == RESULT_OK) && (resultData != null)) {
                    OmniFxService.startMediaProjectionCapture(
                        context = applicationContext,
                        resultCode = result.resultCode,
                        dataIntent = resultData,
                    )
                }
            }

            fun launchScreenCapturePrompt() {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
                val mgr = ContextCompat.getSystemService(
                    this@MainActivity,
                    MediaProjectionManager::class.java,
                )
                mgr?.createScreenCaptureIntent()?.let { projectionLauncher.launch(it) }
            }

            val recordAudioPermission = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    launchScreenCapturePrompt()
                }
            }

            LaunchedEffect(Unit) {
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
                    (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val primaryColor = when (state.theme) {
                AppTheme.PURPLE -> Color(0xFF6D28D9)
                AppTheme.BLUE -> Color(0xFF0284C7)
                AppTheme.GREEN -> Color(0xFF059669)
                AppTheme.SUNSET -> Color(0xFFEA580C)
                AppTheme.SLATE -> Color(0xFF475569)
            }

            fun update(newState: OmniFxState) {
                OmniFxService.updateState(applicationContext, newState)
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = primaryColor,
                    background = Color(0xFF0A0A14),
                    surface = Color(0xFF14142A),
                ),
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    PrudhviAudioFxContent(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding),
                        state = state,
                        attachedSessions = attachedSessions,
                        knownApps = knownApps,
                        globalMixFailed = globalMixFailed,
                        systemCaptureActive = systemCaptureActive,
                        captureBlocked = captureBlocked,
                        captureError = captureError,
                        sleepRemainingSeconds = sleepRemainingSeconds,
                        onUpdate = ::update,
                        onToggleSystemCapture = { enableCapture ->
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@PrudhviAudioFxContent
                            if (enableCapture) {
                                OmniFxService.ensureRunning(applicationContext)
                                val hasRecordPermission = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasRecordPermission) {
                                    launchScreenCapturePrompt()
                                } else {
                                    recordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                OmniFxService.stopMediaProjectionCapture(applicationContext)
                            }
                        },
                        onStartSleepTimer = { minutes ->
                            OmniFxService.setSleepTimer(applicationContext, minutes)
                        },
                    ) {
                        OmniFxService.setSleepTimer(applicationContext, 0)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAudioEffectPanelIntent(intent)
    }

    private fun handleIncomingAudioEffectPanelIntent(intent: Intent?) {
        if (intent?.action != AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL) return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "unknown"
        if ((sessionId > 0) && (pkg != packageName)) {
            OmniFxService.notifySessionOpened(
                context = applicationContext,
                sessionId = sessionId,
                packageName = pkg,
            )
        }
        setResult(RESULT_OK)
    }
}

@Composable
private fun PrudhviAudioFxContent(
    modifier: Modifier = Modifier,
    state: OmniFxState,
    attachedSessions: List<Int>,
    knownApps: List<ConnectedSession>,
    globalMixFailed: Boolean,
    systemCaptureActive: Boolean,
    captureBlocked: Boolean,
    captureError: String?,
    sleepRemainingSeconds: Int,
    onUpdate: (OmniFxState) -> Unit,
    onToggleSystemCapture: (Boolean) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
) {
    val context = LocalContext.current
    var sleepMinutes by remember { mutableIntStateOf(15) }
    val globalMixAttached = attachedSessions.contains(UniversalDspManager.GLOBAL_SESSION_ID)
    val systemCaptureSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val appNames = remember(knownApps) {
        knownApps.map { (sessionId, packageName) ->
            val label = runCatching {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(packageName)
            "$label (#$sessionId)"
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Active DSP Sessions: ${
                        if (attachedSessions.isEmpty()) "None"
                        else attachedSessions.joinToString { if (it == 0) "0 (Global)" else it.toString() }
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = when {
                        !state.enabled -> "Status: Bypassed (OFF)"
                        globalMixAttached && knownApps.isNotEmpty() ->
                            "All Apps Ready • Detected: ${appNames.joinToString()}"
                        globalMixAttached ->
                            "All Apps Active (Global Mix Session 0)"
                        knownApps.isNotEmpty() ->
                            "Connected Apps: ${appNames.joinToString()}"
                        else ->
                            "Waiting for audio playback or session"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        !state.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        attachedSessions.isNotEmpty() -> Color(0xFF22C55E)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    },
                )
            }
            Switch(
                checked = state.enabled,
                onCheckedChange = { onUpdate(state.copy(enabled = it)) },
            )
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = "App Compatibility Mode", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FxRoutingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.routingMode == mode,
                            onClick = { onUpdate(state.copy(routingMode = mode)) },
                            label = { Text(text = mode.label) },
                        )
                    }
                }
                Text(
                    text = state.routingMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
                if (globalMixFailed) {
                    Text(
                        text = "This device blocked Session 0 (Global Mix). " +
                            "Auto-fallback hooks every app that broadcasts an audio session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF59E0B),
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.SurroundSound,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = "8D Sound & 3D Surround (All Apps)", fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = "3D Surround Width: ${state.surround3d / 10}%",
                )
                Slider(
                    value = state.surround3d.toFloat(),
                    onValueChange = {
                        onUpdate(state.copy(surround3d = it.roundToInt(), selectedPreset = "Custom"))
                    },
                    valueRange = 0f..1000f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "8D Spatial Orbit")
                    Switch(
                        checked = state.eightD,
                        onCheckedChange = { onUpdate(state.copy(eightD = it, selectedPreset = "Custom")) },
                    )
                }
                if (state.eightD) {
                    Text(
                        text = "8D Orbit Speed: ${String.format(Locale.US, "%.2f", state.eightDRate)} Hz",
                    )
                    Slider(
                        value = state.eightDRate,
                        onValueChange = { onUpdate(state.copy(eightDRate = it, selectedPreset = "Custom")) },
                        valueRange = 0.1f..1.5f,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "System Capture (Experimental 8D / 3D)")
                        Text(
                            text = if (systemCaptureSupported) {
                                "Copies playback for 8D orbiting; plays alongside original audio. " +
                                    "Blocked by DRM/protected apps."
                            } else {
                                "Requires Android 10 (API 29) or higher. " +
                                    "EQ, Bass, Loudness & 3D Surround still work on all apps."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        )
                    }
                    Switch(
                        checked = systemCaptureActive,
                        enabled = systemCaptureSupported,
                        onCheckedChange = onToggleSystemCapture,
                    )
                }
                if (captureBlocked) {
                    Text(
                        text = "The playing app blocked playback capture (silent frames detected).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF59E0B),
                    )
                }
                if (!captureError.isNullOrBlank()) {
                    Text(
                        text = captureError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFEF4444),
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = "Presets (${OmniPresets.size})", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OmniPresets.forEach { (name, bassDb, midDb, trebleDb, surround3d, eightD, eightDRate, loudnessBoostMb) ->
                        FilterChip(
                            selected = state.selectedPreset == name,
                            onClick = {
                                onUpdate(
                                    state.copy(
                                        selectedPreset = name,
                                        bassDb = bassDb,
                                        midDb = midDb,
                                        trebleDb = trebleDb,
                                        surround3d = surround3d,
                                        eightD = eightD,
                                        eightDRate = eightDRate,
                                        loudnessBoostMb = loudnessBoostMb,
                                    ),
                                )
                            },
                            label = { Text(text = name) },
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = "Equalizer, Bass & Loudness", fontWeight = FontWeight.SemiBold)
                Text(text = "Bass: ${state.bassDb.roundToInt()} dB")
                Slider(
                    value = state.bassDb,
                    onValueChange = { onUpdate(state.copy(bassDb = it, selectedPreset = "Custom")) },
                    valueRange = -12f..15f,
                )
                Text(text = "Mid: ${state.midDb.roundToInt()} dB")
                Slider(
                    value = state.midDb,
                    onValueChange = { onUpdate(state.copy(midDb = it, selectedPreset = "Custom")) },
                    valueRange = -12f..12f,
                )
                Text(text = "Treble: ${state.trebleDb.roundToInt()} dB")
                Slider(
                    value = state.trebleDb,
                    onValueChange = { onUpdate(state.copy(trebleDb = it, selectedPreset = "Custom")) },
                    valueRange = -12f..12f,
                )
                Text(text = "Loudness Boost: ${state.loudnessBoostMb} mB")
                Slider(
                    value = state.loudnessBoostMb.toFloat(),
                    onValueChange = {
                        onUpdate(state.copy(loudnessBoostMb = it.roundToInt(), selectedPreset = "Custom"))
                    },
                    valueRange = 0f..1500f,
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = "Theme", fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = state.theme == theme,
                            onClick = { onUpdate(state.copy(theme = theme)) },
                            label = { Text(text = theme.label) },
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = "Sleep Timer: $sleepMinutes min", fontWeight = FontWeight.SemiBold)
                }
                if (sleepRemainingSeconds > 0) {
                    val mins = sleepRemainingSeconds / 60
                    val secs = sleepRemainingSeconds % 60
                    Text(
                        text = String.format(Locale.US, "Active: %02d:%02d remaining", mins, secs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = sleepMinutes.toFloat(),
                    onValueChange = { sleepMinutes = it.roundToInt() },
                    valueRange = 1f..120f,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onStartSleepTimer(sleepMinutes) }) {
                        Text(text = "Start Timer")
                    }
                    OutlinedButton(onClick = onCancelSleepTimer) {
                        Text(text = "Cancel")
                    }
                }
            }
        }
    }
}
