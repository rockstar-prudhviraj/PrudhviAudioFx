package com.prudhviaudiofx.app.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prudhviaudiofx.app.R
import com.prudhviaudiofx.app.dsp.UniversalDspManager
import com.prudhviaudiofx.app.model.AppTheme
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.ConnectedSession
import com.prudhviaudiofx.app.model.FxRoutingMode
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.model.OmniPreset
import com.prudhviaudiofx.app.model.OmniPresets
import com.prudhviaudiofx.app.model.PresetCategory
import com.prudhviaudiofx.app.model.ReverbMode
import com.prudhviaudiofx.app.model.WindowScale
import com.prudhviaudiofx.app.player.StudioPlayerUiState
import com.prudhviaudiofx.app.ui.theme.LocalAccentPalette
import com.prudhviaudiofx.app.ui.theme.PrudhviAudioFxTheme
import com.prudhviaudiofx.app.ui.theme.StatusError
import com.prudhviaudiofx.app.ui.theme.StatusLive
import com.prudhviaudiofx.app.ui.theme.StatusWarn
import com.prudhviaudiofx.app.ui.theme.StudioBg
import com.prudhviaudiofx.app.ui.theme.StudioBgDeep
import com.prudhviaudiofx.app.ui.theme.StudioBorder
import com.prudhviaudiofx.app.ui.theme.StudioBorderStrong
import com.prudhviaudiofx.app.ui.theme.StudioSurface
import com.prudhviaudiofx.app.ui.theme.StudioSurfaceElevated
import com.prudhviaudiofx.app.ui.theme.StudioTextPrimary
import com.prudhviaudiofx.app.ui.theme.StudioTextSecondary
import com.prudhviaudiofx.app.ui.theme.accentPaletteFor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class StudioTab(val label: String, val icon: ImageVector) {
    MODES("Modes", Icons.Rounded.AutoAwesome),
    MIXER("Mixer", Icons.Rounded.Tune),
    STUDIO("Studio", Icons.Rounded.LibraryMusic),
    SPATIAL("Spatial", Icons.Rounded.SurroundSound),
    SYSTEM("System", Icons.Rounded.Hub),
}

@Composable
fun StudioScreen(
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
    initialTab: Int = 0,
    systemCaptureSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
    appVersion: String = "1.3.2",
    playerState: StudioPlayerUiState = StudioPlayerUiState(),
    liveAiStatus: String = "",
    safeModeRecovered: Boolean = false,
    hasCrashLog: Boolean = false,
    onOpenAudioFile: () -> Unit = {},
    onLoadDemoSynth: () -> Unit = {},
    onTogglePlayerPlayPause: () -> Unit = {},
    onStopPlayer: () -> Unit = {},
    onSeekPlayer: (Float) -> Unit = {},
    onSeparateStems: () -> Unit = {},
    onCancelAi: () -> Unit = {},
    onExportWav: () -> Unit = {},
    onDismissSafeMode: () -> Unit = {},
    onMinimizeApp: () -> Unit = {},
    onExitApp: () -> Unit = {},
    onClearCrashLog: () -> Unit = {},
) {
    val accent = LocalAccentPalette.current
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(initialTab) }
    val selectedTab = StudioTab.entries.getOrElse(selectedTabIndex) { StudioTab.MODES }
    val globalMixAttached = attachedSessions.contains(UniversalDspManager.GLOBAL_SESSION_ID)

    val ambientGlow by animateColorAsState(
        targetValue = if (state.enabled) accent.primary.copy(alpha = 0.22f) else Color(0xFF1F2438).copy(alpha = 0.12f),
        animationSpec = tween(450),
        label = "ambientGlow",
    )

    val nextWindowScale: () -> Unit = {
        val entries = WindowScale.entries
        val next = entries[(state.windowScale.ordinal + 1) % entries.size]
        onUpdate(state.copy(windowScale = next))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .background(
                Brush.radialGradient(
                    colors = listOf(ambientGlow, StudioBgDeep, StudioBg),
                    center = Offset(300f, 160f),
                    radius = 1200f,
                ),
            ),
    ) {
        val isWideWindow = maxWidth >= 600.dp
        val contentPaddingH = when (state.windowScale) {
            WindowScale.COMPACT -> if (isWideWindow) 18.dp else 10.dp
            WindowScale.STANDARD -> if (isWideWindow) 24.dp else 16.dp
            WindowScale.EXPANDED -> if (isWideWindow) 32.dp else 20.dp
        }
        val sectionGap = when (state.windowScale) {
            WindowScale.COMPACT -> 10.dp
            WindowScale.STANDARD -> 14.dp
            WindowScale.EXPANDED -> 18.dp
        }
        val maxContentWidth = when (state.windowScale) {
            WindowScale.COMPACT -> 760.dp
            WindowScale.STANDARD -> 920.dp
            WindowScale.EXPANDED -> 1120.dp
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            bottomBar = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    StudioBottomBar(
                        selectedTab = selectedTab,
                        onSelectTab = { tab -> selectedTabIndex = tab.ordinal },
                        modifier = Modifier.widthIn(max = maxContentWidth),
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = maxContentWidth),
                ) {
                    StudioHeader(
                        state = state,
                        globalMixAttached = globalMixAttached,
                        attachedCount = attachedSessions.size,
                        systemCaptureActive = systemCaptureActive,
                        onToggleEnabled = { onUpdate(state.copy(enabled = !state.enabled)) },
                        onMinimize = onMinimizeApp,
                        onCycleResize = nextWindowScale,
                        onCloseExit = onExitApp,
                    )

                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                        },
                        label = "tabContent",
                        modifier = Modifier.weight(1f),
                    ) { tab ->
                        val scrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = contentPaddingH, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(sectionGap),
                        ) {
                        when (tab) {
                            StudioTab.MODES -> ModesTab(
                                state = state,
                                systemCaptureActive = systemCaptureActive,
                                systemCaptureSupported = systemCaptureSupported,
                                liveAiStatus = liveAiStatus,
                                onUpdate = onUpdate,
                                onToggleSystemCapture = onToggleSystemCapture,
                            )

                            StudioTab.MIXER -> MixerTab(
                                state = state,
                                systemCaptureActive = systemCaptureActive,
                                systemCaptureSupported = systemCaptureSupported,
                                liveAiStatus = liveAiStatus,
                                onUpdate = onUpdate,
                                onToggleSystemCapture = onToggleSystemCapture,
                            )

                            StudioTab.STUDIO -> StudioPlayerTab(
                                state = state,
                                playerState = playerState,
                                onUpdate = onUpdate,
                                onOpenAudioFile = onOpenAudioFile,
                                onLoadDemoSynth = onLoadDemoSynth,
                                onTogglePlayPause = onTogglePlayerPlayPause,
                                onStop = onStopPlayer,
                                onSeek = onSeekPlayer,
                                onSeparateStems = onSeparateStems,
                                onCancelAi = onCancelAi,
                                onExportWav = onExportWav,
                            )

                            StudioTab.SPATIAL -> SpatialTab(
                                state = state,
                                systemCaptureActive = systemCaptureActive,
                                systemCaptureSupported = systemCaptureSupported,
                                captureBlocked = captureBlocked,
                                captureError = captureError,
                                onUpdate = onUpdate,
                                onToggleSystemCapture = onToggleSystemCapture,
                            )

                            StudioTab.SYSTEM -> SystemTab(
                                state = state,
                                knownApps = knownApps,
                                globalMixFailed = globalMixFailed,
                                sleepRemainingSeconds = sleepRemainingSeconds,
                                appVersion = appVersion,
                                liveAiStatus = liveAiStatus,
                                safeModeRecovered = safeModeRecovered,
                                hasCrashLog = hasCrashLog,
                                onUpdate = onUpdate,
                                onStartSleepTimer = onStartSleepTimer,
                                onCancelSleepTimer = onCancelSleepTimer,
                                onDismissSafeMode = onDismissSafeMode,
                                onMinimizeApp = onMinimizeApp,
                                onExitApp = onExitApp,
                                onClearCrashLog = onClearCrashLog,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun StudioHeader(
    state: OmniFxState,
    globalMixAttached: Boolean,
    attachedCount: Int,
    systemCaptureActive: Boolean,
    onToggleEnabled: () -> Unit,
    onMinimize: () -> Unit,
    onCycleResize: () -> Unit,
    onCloseExit: () -> Unit,
) {
    val accent = LocalAccentPalette.current
    val statusColor = when {
        !state.enabled -> StudioTextSecondary
        systemCaptureActive -> accent.onDarkText
        attachedCount > 0 -> StatusLive
        else -> StatusWarn
    }
    val statusLabel = when {
        !state.enabled -> "BYPASSED"
        systemCaptureActive -> "CAPTURE LIVE • ALL APPS"
        globalMixAttached -> "ALL APPS • GLOBAL MIX"
        attachedCount > 0 -> "$attachedCount APP SESSION(S)"
        else -> "WAITING FOR AUDIO"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.primary, accent.secondary),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Text(
                    text = statusLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Compact Window Controls: Minimize, Resize Layout, Close/Exit
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WindowHeaderIconButton(
                icon = Icons.Rounded.Remove,
                description = "Minimize app to background",
                tint = StudioTextSecondary,
                onClick = onMinimize,
            )
            WindowHeaderIconButton(
                icon = Icons.Rounded.AspectRatio,
                description = "Resize layout (${state.windowScale.label})",
                tint = accent.onDarkText,
                onClick = onCycleResize,
            )
            WindowHeaderIconButton(
                icon = Icons.Rounded.Close,
                description = "Stop audio engine and close app",
                tint = StatusError,
                onClick = onCloseExit,
            )
            val powerBg = if (state.enabled) {
                Brush.linearGradient(listOf(accent.primary, accent.secondary))
            } else {
                Brush.linearGradient(listOf(StudioSurfaceElevated, StudioSurfaceElevated))
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(powerBg)
                    .border(
                        width = 1.dp,
                        color = if (state.enabled) Color.White.copy(alpha = 0.35f) else StudioBorderStrong,
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleEnabled),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = if (state.enabled) "Disable Audio FX" else "Enable Audio FX",
                    tint = if (state.enabled) Color.White else StudioTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun WindowHeaderIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(StudioSurfaceElevated.copy(alpha = 0.9f))
            .border(1.dp, StudioBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun StudioBottomBar(
    selectedTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentPalette.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(24.dp),
        color = StudioSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, StudioBorder),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val bgModifier = if (selected) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.primary.copy(alpha = 0.25f),
                                accent.secondary.copy(alpha = 0.20f),
                            ),
                        ),
                        RoundedCornerShape(18.dp),
                    )
                } else {
                    Modifier
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .then(bgModifier)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) accent.primary else StudioTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = tab.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) StudioTextPrimary else StudioTextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModesTab(
    state: OmniFxState,
    systemCaptureActive: Boolean,
    systemCaptureSupported: Boolean,
    liveAiStatus: String,
    onUpdate: (OmniFxState) -> Unit,
    onToggleSystemCapture: (Boolean) -> Unit,
) {
    val accent = LocalAccentPalette.current
    var selectedCategory by rememberSaveable { mutableStateOf(PresetCategory.ALL) }
    val activePresetObj = remember(state.selectedPreset) {
        OmniPresets.firstOrNull { it.name == state.selectedPreset }
    }
    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == PresetCategory.ALL) OmniPresets
        else OmniPresets.filter { it.category == selectedCategory }
    }

    // Hero Now-Playing DSP Card with animated waveform bars
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = StudioSurface,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    if (state.enabled) accent.primary.copy(alpha = 0.55f) else StudioBorder,
                    if (state.enabled) accent.secondary.copy(alpha = 0.35f) else StudioBorder,
                ),
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.container.copy(alpha = if (state.enabled) 0.72f else 0.25f),
                            StudioSurface,
                        ),
                    ),
                )
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (state.enabled) "ACTIVE SOUND MODE" else "ENGINE BYPASSED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = if (state.enabled) accent.onDarkText else StudioTextSecondary,
                        )
                        Text(
                            text = state.selectedPreset,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = StudioTextPrimary,
                        )
                        Text(
                            text = activePresetObj?.tagline ?: "Custom studio tuning",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary,
                        )
                    }

                    LiveSpectrumMiniCanvas(
                        enabled = state.enabled,
                        state = state,
                        modifier = Modifier
                            .width(96.dp)
                            .height(48.dp),
                    )
                }

                // Compact live metrics strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricPill(
                        label = "BASS",
                        value = formatDb(state.bassDb),
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "REVERB",
                        value = if (state.reverbMode == ReverbMode.OFF) "Off"
                        else "${(state.reverbAmount * 100).roundToInt()}%",
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "SPEED",
                        value = String.format(Locale.US, "%.2fx", state.playbackSpeed),
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "3D",
                        value = "${state.surround3d / 10}%",
                        modifier = Modifier.weight(1f),
                    )
                }

                // Smart 1-tap prompt when Slowed/Nightcore/8D is selected without Capture
                if (state.enabled && state.needsCaptureForFullEffect && !systemCaptureActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.primary.copy(alpha = 0.14f))
                            .border(
                                width = 1.dp,
                                color = accent.primary.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable(enabled = systemCaptureSupported) {
                                onToggleSystemCapture(true)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Waves,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (systemCaptureSupported) {
                                    "Tap to enable Capture for true Slowed, Pitch & 8D audio"
                                } else {
                                    "Slowed/Pitch/8D capture requires Android 10+; EQ & Reverb active"
                                },
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = StudioTextPrimary,
                            )
                        }
                        if (systemCaptureSupported) {
                            Text(
                                text = "START",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent.onDarkText,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    AudioFocusSelectorCard(
        state = state,
        systemCaptureActive = systemCaptureActive,
        systemCaptureSupported = systemCaptureSupported,
        liveAiStatus = liveAiStatus,
        aiReady = false,
        showCapturePrompt = true,
        onUpdate = onUpdate,
        onToggleSystemCapture = onToggleSystemCapture,
    )

    // Category filter pills
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PresetCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) accent.primary else StudioSurface,
                border = BorderStroke(
                    1.dp,
                    if (selected) Color.White.copy(alpha = 0.25f) else StudioBorder,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { selectedCategory = category },
            ) {
                Text(
                    text = category.label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    // 2-column preset cards grid (avoid nested scrolling inside verticalScroll)
    val rows = remember(filteredPresets) { filteredPresets.chunked(2) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { preset ->
                    PresetModeCard(
                        preset = preset,
                        selected = state.selectedPreset == preset.name,
                        onClick = { onUpdate(state.applyPreset(preset)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PresetModeCard(
    preset: OmniPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentPalette.current
    val icon = presetIcon(preset)
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(accent.primary, accent.secondary))
    } else {
        Brush.linearGradient(listOf(StudioBorder, StudioBorder))
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) accent.container else StudioSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderBrush),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (selected) {
                                Brush.linearGradient(listOf(accent.primary, accent.secondary))
                            } else {
                                Brush.linearGradient(listOf(StudioSurfaceElevated, StudioSurfaceElevated))
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else accent.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(StatusLive),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = preset.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = preset.tagline,
                    fontSize = 11.sp,
                    color = if (selected) StudioTextPrimary.copy(alpha = 0.78f) else StudioTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MixerTab(
    state: OmniFxState,
    systemCaptureActive: Boolean,
    systemCaptureSupported: Boolean,
    liveAiStatus: String,
    onUpdate: (OmniFxState) -> Unit,
    onToggleSystemCapture: (Boolean) -> Unit,
) {
    val accent = LocalAccentPalette.current

    AudioFocusSelectorCard(
        state = state,
        systemCaptureActive = systemCaptureActive,
        systemCaptureSupported = systemCaptureSupported,
        liveAiStatus = liveAiStatus,
        aiReady = false,
        showCapturePrompt = true,
        onUpdate = onUpdate,
        onToggleSystemCapture = onToggleSystemCapture,
    )

    // Live Frequency Response Curve Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.Equalizer, title = "Frequency Response")
            Surface(
                shape = RoundedCornerShape(50),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        onUpdate(
                            state.copy(
                                selectedPreset = "Flat",
                                bassDb = 0f,
                                midDb = 0f,
                                trebleDb = 0f,
                                loudnessBoostMb = 0,
                                reverbMode = ReverbMode.OFF,
                                reverbAmount = 0f,
                                playbackSpeed = 1.0f,
                            ),
                        )
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Reset",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioTextSecondary,
                    )
                }
            }
        }

        EqCurveCanvas(
            bassDb = state.bassDb,
            midDb = state.midDb,
            trebleDb = state.trebleDb,
            enabled = state.enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("31 Hz", "125 Hz", "500 Hz", "2 kHz", "8 kHz", "16 kHz").forEach { freq ->
                Text(text = freq, fontSize = 10.sp, color = StudioTextSecondary)
            }
        }
    }

    // Equalizer & Loudness Sliders Card
    StudioCard {
        SectionTitle(icon = Icons.Rounded.Tune, title = "EQ & Loudness")
        LabeledSlider(
            label = "Bass",
            valueText = formatDb(state.bassDb),
            value = state.bassDb,
            range = -12f..15f,
            onValueChange = { onUpdate(state.copy(bassDb = it, selectedPreset = "Custom")) },
        )
        LabeledSlider(
            label = "Mid",
            valueText = formatDb(state.midDb),
            value = state.midDb,
            range = -12f..12f,
            onValueChange = { onUpdate(state.copy(midDb = it, selectedPreset = "Custom")) },
        )
        LabeledSlider(
            label = "Treble",
            valueText = formatDb(state.trebleDb),
            value = state.trebleDb,
            range = -12f..12f,
            onValueChange = { onUpdate(state.copy(trebleDb = it, selectedPreset = "Custom")) },
        )
        LabeledSlider(
            label = "Loudness Boost",
            valueText = "${state.loudnessBoostMb} mB",
            value = state.loudnessBoostMb.toFloat(),
            range = 0f..1500f,
            onValueChange = {
                onUpdate(state.copy(loudnessBoostMb = it.roundToInt(), selectedPreset = "Custom"))
            },
        )
    }

    // Atmosphere: Reverb & Slowed/Speed Card
    StudioCard {
        SectionTitle(icon = Icons.Rounded.SlowMotionVideo, title = "Reverb & Slowed / Speed")

        Text(
            text = "Reverb Room",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = StudioTextSecondary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReverbMode.entries.forEach { mode ->
                val selected = state.reverbMode == mode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accent.primary else StudioSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (selected) Color.White.copy(alpha = 0.25f) else StudioBorder,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val nextAmount = when {
                                mode == ReverbMode.OFF -> 0f
                                state.reverbAmount < 0.05f -> 0.50f
                                else -> state.reverbAmount
                            }
                            onUpdate(
                                state.copy(
                                    reverbMode = mode,
                                    reverbAmount = nextAmount,
                                    selectedPreset = "Custom",
                                ),
                            )
                        },
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else StudioTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        LabeledSlider(
            label = "Reverb Mix",
            valueText = "${(state.reverbAmount * 100).roundToInt()}%",
            value = state.reverbAmount,
            range = 0f..1f,
            onValueChange = { amount ->
                val nextMode = if (amount > 0.02f && state.reverbMode == ReverbMode.OFF) {
                    ReverbMode.MEDIUM_HALL
                } else {
                    state.reverbMode
                }
                onUpdate(
                    state.copy(
                        reverbMode = nextMode,
                        reverbAmount = amount,
                        selectedPreset = "Custom",
                    ),
                )
            },
        )

        LabeledSlider(
            label = "Speed / Pitch",
            valueText = String.format(Locale.US, "%.2fx", state.playbackSpeed),
            value = state.playbackSpeed,
            range = 0.65f..1.35f,
            onValueChange = {
                onUpdate(state.copy(playbackSpeed = it, selectedPreset = "Custom"))
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0.75f to "0.75x", 0.85f to "0.85x", 1.0f to "1.0x", 1.15f to "1.15x", 1.25f to "1.25x").forEach { (speed, label) ->
                val selected = abs(state.playbackSpeed - speed) < 0.02f
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.container else StudioSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (selected) accent.primary else StudioBorder,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onUpdate(state.copy(playbackSpeed = speed, selectedPreset = "Custom"))
                        },
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent.onDarkText else StudioTextSecondary,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Text(
            text = if (systemCaptureActive) {
                "System Capture is active — real-time Slowed/Pitch shift & studio comb reverb are live."
            } else {
                "Native EQ, Bass, Loudness & PresetReverb apply across all apps. Enable System Capture (Android 10+) for real-time Slowed/Pitch shift & lush Reverb mix."
            },
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = StudioTextSecondary,
        )

        if (!systemCaptureActive && systemCaptureSupported) {
            OutlinedButton(
                onClick = { onToggleSystemCapture(true) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.6f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Waves,
                    contentDescription = null,
                    tint = accent.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Enable System Capture",
                    color = accent.onDarkText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SpatialTab(
    state: OmniFxState,
    systemCaptureActive: Boolean,
    systemCaptureSupported: Boolean,
    captureBlocked: Boolean,
    captureError: String?,
    onUpdate: (OmniFxState) -> Unit,
    onToggleSystemCapture: (Boolean) -> Unit,
) {
    val accent = LocalAccentPalette.current

    // 8D Orbit Radar Visualizer Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.SurroundSound, title = "3D & 8D Soundstage")
            Text(
                text = if (state.eightD && state.enabled) "ORBITING" else "${state.surround3d / 10}% WIDE",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = accent.onDarkText,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            contentAlignment = Alignment.Center,
        ) {
            OrbitRadarCanvas(
                enabled = state.enabled,
                surround3d = state.surround3d,
                eightD = state.eightD,
                eightDRate = state.eightDRate,
                modifier = Modifier.size(180.dp),
            )
        }

        LabeledSlider(
            label = "3D Surround Width",
            valueText = "${state.surround3d / 10}%",
            value = state.surround3d.toFloat(),
            range = 0f..1000f,
            onValueChange = {
                onUpdate(state.copy(surround3d = it.roundToInt(), selectedPreset = "Custom"))
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "8D Spatial Orbit",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioTextPrimary,
                )
                Text(
                    text = "Smoothly rotates audio around your head",
                    fontSize = 11.sp,
                    color = StudioTextSecondary,
                )
            }
            Switch(
                checked = state.eightD,
                onCheckedChange = { onUpdate(state.copy(eightD = it, selectedPreset = "Custom")) },
                modifier = Modifier.semantics { contentDescription = "8D Spatial Orbit" },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent.primary,
                ),
            )
        }

        if (state.eightD) {
            LabeledSlider(
                label = "Orbit Speed",
                valueText = String.format(Locale.US, "%.2f Hz", state.eightDRate),
                value = state.eightDRate,
                range = 0.1f..1.5f,
                onValueChange = {
                    onUpdate(state.copy(eightDRate = it, selectedPreset = "Custom"))
                },
            )
        }
    }

    // System Capture Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.Waves, title = "System Capture Engine")
            Surface(
                shape = RoundedCornerShape(50),
                color = if (systemCaptureActive) StatusLive.copy(alpha = 0.18f) else StudioSurfaceElevated,
            ) {
                Text(
                    text = if (systemCaptureActive) "LIVE" else "OFF",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (systemCaptureActive) StatusLive else StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = "Experimental 8D, Slowed & Studio Reverb",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioTextPrimary,
                )
                Text(
                    text = if (systemCaptureSupported) {
                        "Copies playback alongside original audio for real-time pitch shifting, lush reverb & 8D orbiting. Blocked by DRM apps."
                    } else {
                        "Requires Android 10 (API 29)+. Native EQ, Bass, Loudness, 3D Surround & PresetReverb still run on all apps."
                    },
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = StudioTextSecondary,
                )
            }
            Switch(
                checked = systemCaptureActive,
                enabled = systemCaptureSupported,
                onCheckedChange = onToggleSystemCapture,
                modifier = Modifier.semantics { contentDescription = "System Capture Engine" },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent.secondary,
                ),
            )
        }

        if (captureBlocked) {
            BannerMessage(
                text = "The playing app blocked playback capture (silent frames detected).",
                color = StatusWarn,
            )
        }
        if (!captureError.isNullOrBlank()) {
            BannerMessage(
                text = captureError,
                color = StatusError,
            )
        }
    }
}

@Composable
private fun SystemTab(
    state: OmniFxState,
    knownApps: List<ConnectedSession>,
    globalMixFailed: Boolean,
    sleepRemainingSeconds: Int,
    appVersion: String,
    liveAiStatus: String,
    safeModeRecovered: Boolean,
    hasCrashLog: Boolean,
    onUpdate: (OmniFxState) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onDismissSafeMode: () -> Unit,
    onMinimizeApp: () -> Unit,
    onExitApp: () -> Unit,
    onClearCrashLog: () -> Unit,
) {
    val context = LocalContext.current
    val accent = LocalAccentPalette.current
    var sleepMinutes by rememberSaveable { mutableIntStateOf(15) }

    if (safeModeRecovered) {
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(icon = Icons.Rounded.Shield, title = "Safe Mode Recovered")
                Surface(
                    shape = RoundedCornerShape(50),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onDismissSafeMode() },
                ) {
                    Text(
                        text = "Dismiss",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioTextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(
                text = "A rapid crash loop was detected on the last launch. Heavy DSP flags (Audio Focus, Live AI, 8D, Speed) were reset to safe defaults so the app stays stable.",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = StatusWarn,
            )
        }
    }

    val appNames = remember(knownApps) {
        knownApps.map { (sessionId, packageName) ->
            val label = runCatching {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(packageName)
            "$label (#$sessionId)"
        }
    }

    // Routing Mode Card
    StudioCard {
        SectionTitle(icon = Icons.Rounded.Hub, title = "App Compatibility Mode")
        FxRoutingMode.entries.forEach { mode ->
            val selected = state.routingMode == mode
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) accent.container else StudioSurfaceElevated,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent.primary else StudioBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onUpdate(state.copy(routingMode = mode)) },
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioTextPrimary,
                        )
                        Text(
                            text = mode.description,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = StudioTextSecondary,
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accent.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        if (appNames.isNotEmpty()) {
            Text(
                text = "Detected apps: ${appNames.joinToString()}",
                fontSize = 11.sp,
                color = StatusLive,
            )
        }
        if (globalMixFailed) {
            BannerMessage(
                text = "This device blocked Session 0 (Global Mix). Auto-fallback hooks every app that broadcasts an audio session.",
                color = StatusWarn,
            )
        }
    }

    // Gradient Accent Theme Swatches
    StudioCard {
        SectionTitle(icon = Icons.Rounded.Palette, title = "Studio Accent Theme")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AppTheme.entries.forEach { theme ->
                val palette = accentPaletteFor(theme)
                val selected = state.theme == theme
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onUpdate(state.copy(theme = theme)) }
                        .padding(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(palette.primary, palette.secondary)))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else StudioBorder,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = theme.label,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = theme.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) StudioTextPrimary else StudioTextSecondary,
                    )
                }
            }
        }
    }

    // Sleep Timer Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.Bedtime, title = "Sleep Timer")
            Text(
                text = if (sleepRemainingSeconds > 0) {
                    String.format(Locale.US, "%02d:%02d", sleepRemainingSeconds / 60, sleepRemainingSeconds % 60)
                } else {
                    "$sleepMinutes min"
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (sleepRemainingSeconds > 0) StatusLive else accent.onDarkText,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(15, 30, 45, 60).forEach { mins ->
                val selected = sleepMinutes == mins
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.container else StudioSurfaceElevated,
                    border = BorderStroke(1.dp, if (selected) accent.primary else StudioBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { sleepMinutes = mins },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                        Text(
                            text = "${mins}m",
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent.onDarkText else StudioTextSecondary,
                        )
                    }
                }
            }
        }

        Slider(
            value = sleepMinutes.toFloat(),
            onValueChange = { sleepMinutes = it.roundToInt() },
            valueRange = 1f..120f,
            colors = SliderDefaults.colors(
                thumbColor = accent.primary,
                activeTrackColor = accent.primary,
                inactiveTrackColor = StudioSurfaceElevated,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { onStartSleepTimer(sleepMinutes) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent.primary),
            ) {
                Text(text = "Start Timer", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onCancelSleepTimer,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorderStrong),
            ) {
                Text(text = "Cancel", color = StudioTextPrimary)
            }
        }
    }

    // Live AI Separation (Experimental) Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SectionTitle(icon = Icons.Rounded.Psychology, title = "Live AI Stems (Experimental)")
                Text(
                    text = "Uses UVR-MDX-NET for live System Capture (~11 s studio buffer & higher battery use). Off = instant low-latency STFT focus.",
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = StudioTextSecondary,
                )
            }
            Switch(
                checked = state.liveAiEnabled,
                onCheckedChange = { onUpdate(state.copy(liveAiEnabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent.primary,
                    uncheckedThumbColor = StudioTextSecondary,
                    uncheckedTrackColor = StudioSurfaceElevated,
                ),
            )
        }
        if (liveAiStatus.isNotBlank()) {
            BannerMessage(
                text = "Live AI: $liveAiStatus",
                color = if (state.liveAiEnabled) StatusLive else StudioTextSecondary,
            )
        }
    }

    // Window Controls & Resize Card
    StudioCard {
        SectionTitle(icon = Icons.Rounded.AspectRatio, title = "Window & Layout Controls")
        Text(
            text = "Split-screen & freeform resizing supported. Choose layout density or minimize/close cleanly.",
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = StudioTextSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WindowScale.entries.forEach { ws ->
                val selected = state.windowScale == ws
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.container else StudioSurfaceElevated,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent.primary else StudioBorder,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onUpdate(state.copy(windowScale = ws)) },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = "${ws.label} (${ws.shortLabel})",
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent.onDarkText else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onMinimizeApp,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorderStrong),
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Minimize", color = StudioTextPrimary, fontSize = 12.sp, maxLines = 1)
            }
            Button(
                onClick = onExitApp,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusError.copy(alpha = 0.85f)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Stop & Close", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }
    }

    // Anti-Crash Watchdog Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SectionTitle(icon = Icons.Rounded.Shield, title = "Anti-Crash Watchdog")
                Text(
                    text = if (hasCrashLog) {
                        "Protected • Previous crash report saved"
                    } else {
                        "Protected • Safe Mode recovery active"
                    },
                    fontSize = 11.sp,
                    color = if (hasCrashLog) StatusWarn else StatusLive,
                )
            }
            if (hasCrashLog) {
                OutlinedButton(
                    onClick = onClearCrashLog,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorderStrong),
                ) {
                    Text(text = "Clear Log", fontSize = 11.sp, color = StudioTextPrimary)
                }
            }
        }
    }

    Text(
        text = "PrudhviAudioFx v$appVersion • Universal Audio Engine • Android 7.0+ (API 24)",
        fontSize = 11.sp,
        color = StudioTextSecondary.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
    )
}

@Composable
private fun AudioFocusSelectorCard(
    state: OmniFxState,
    systemCaptureActive: Boolean,
    systemCaptureSupported: Boolean,
    liveAiStatus: String,
    aiReady: Boolean,
    showCapturePrompt: Boolean,
    onUpdate: (OmniFxState) -> Unit,
    onToggleSystemCapture: (Boolean) -> Unit,
) {
    val accent = LocalAccentPalette.current
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.GraphicEq, title = "Audio Focus")
            Text(
                text = when {
                    aiReady -> "AI Stems Ready"
                    state.focusMode != AudioFocus.FULL && state.liveAiEnabled -> "Live AI"
                    state.focusMode != AudioFocus.FULL -> "Studio STFT"
                    else -> "Bypass"
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (aiReady || state.focusMode != AudioFocus.FULL) StatusLive else StudioTextSecondary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioFocus.entries.forEach { focus ->
                val selected = state.focusMode == focus
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accent.container else StudioSurfaceElevated,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent.primary else StudioBorder,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onUpdate(state.copy(focusMode = focus)) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                    ) {
                        Text(
                            text = focus.shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent.onDarkText else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Text(
            text = state.focusMode.tagline,
            fontSize = 11.sp,
            color = StudioTextSecondary,
        )

        if (showCapturePrompt && state.focusMode != AudioFocus.FULL && !systemCaptureActive && systemCaptureSupported) {
            OutlinedButton(
                onClick = { onToggleSystemCapture(true) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.primary),
            ) {
                Text(
                    text = "Enable System Capture for Other Apps",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.onDarkText,
                )
            }
        }
        if (showCapturePrompt && state.focusMode != AudioFocus.FULL && state.liveAiEnabled && liveAiStatus.isNotBlank()) {
            Text(
                text = liveAiStatus,
                fontSize = 11.sp,
                color = StatusLive,
            )
        }
    }
}

@Composable
private fun StudioPlayerTab(
    state: OmniFxState,
    playerState: StudioPlayerUiState,
    onUpdate: (OmniFxState) -> Unit,
    onOpenAudioFile: () -> Unit,
    onLoadDemoSynth: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeparateStems: () -> Unit,
    onCancelAi: () -> Unit,
    onExportWav: () -> Unit,
) {
    val accent = LocalAccentPalette.current

    // Track Source & Transport Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.LibraryMusic, title = "Studio Player")
            Text(
                text = if (playerState.hasTrack) {
                    "${playerState.sampleRate / 1000} kHz"
                } else {
                    "Zero-echo"
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (playerState.hasTrack) StatusLive else StudioTextSecondary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onOpenAudioFile,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent.primary),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Open File", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onLoadDemoSynth,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorderStrong),
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Demo Loop", color = StudioTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        if (playerState.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
                color = accent.primary,
                trackColor = StudioSurfaceElevated,
            )
        }

        if (playerState.hasTrack) {
            Text(
                text = playerState.trackTitle.ifBlank { "Loaded track" },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val dur = playerState.durationSec.coerceAtLeast(0.1f)
            Slider(
                value = playerState.positionSec.coerceIn(0f, dur),
                onValueChange = onSeek,
                valueRange = 0f..dur,
                colors = SliderDefaults.colors(
                    thumbColor = accent.primary,
                    activeTrackColor = accent.primary,
                    inactiveTrackColor = StudioSurfaceElevated,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatClock(playerState.positionSec),
                    fontSize = 11.sp,
                    color = StudioTextSecondary,
                )
                Text(
                    text = formatClock(playerState.durationSec),
                    fontSize = 11.sp,
                    color = StudioTextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary),
                ) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (playerState.isPlaying) "Pause" else "Play",
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorderStrong),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = StudioTextPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Stop", color = StudioTextPrimary)
                }
            }
        } else if (!playerState.isLoading) {
            Text(
                text = "Load any MP3, WAV, FLAC, M4A, or OGG file—or tap Demo Loop to audition Audio Focus, Slowed + Reverb, 8D, AI stems, and WAV export with zero echo.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = StudioTextSecondary,
            )
        }

        playerState.statusMessage?.let { msg ->
            BannerMessage(
                text = msg,
                color = if (msg.startsWith("Saved") || msg.contains("ready", ignoreCase = true)) {
                    StatusLive
                } else if (msg.contains("failed", ignoreCase = true) || msg.contains("Could not", ignoreCase = true)) {
                    StatusError
                } else {
                    accent.onDarkText
                },
            )
        }
    }

    // Audio Focus selector (switches stems at 0 ms once AI stems are ready!)
    AudioFocusSelectorCard(
        state = state,
        systemCaptureActive = true,
        systemCaptureSupported = true,
        liveAiStatus = "",
        aiReady = playerState.aiReady,
        showCapturePrompt = false,
        onUpdate = onUpdate,
        onToggleSystemCapture = {},
    )

    // AI Stem Separation Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.AutoFixHigh, title = "On-Device AI Stems")
            Surface(
                shape = RoundedCornerShape(50),
                color = if (playerState.aiReady || playerState.modelDownloaded) {
                    StatusLive.copy(alpha = 0.16f)
                } else {
                    StudioSurfaceElevated
                },
                border = BorderStroke(
                    1.dp,
                    if (playerState.aiReady || playerState.modelDownloaded) StatusLive else StudioBorder,
                ),
            ) {
                Text(
                    text = when {
                        playerState.aiReady -> "Stems Ready"
                        playerState.modelDownloaded -> "Model Ready"
                        else -> "66 MB 1x DL"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (playerState.aiReady || playerState.modelDownloaded) StatusLive else StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        Text(
            text = "Separates your track offline with UVR-MDX-NET so Music / Instruments / Voice switch instantaneously at 0 ms with studio clarity.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = StudioTextSecondary,
        )

        if (playerState.aiRunning) {
            LinearProgressIndicator(
                progress = { (playerState.aiProgress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
                color = accent.primary,
                trackColor = StudioSurfaceElevated,
            )
            Text(
                text = "${playerState.aiProgress}% • ${playerState.aiStatus.ifBlank { "Separating..." }}",
                fontSize = 11.sp,
                color = accent.onDarkText,
            )
            OutlinedButton(
                onClick = onCancelAi,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StatusError),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Cancel AI Separation", color = StatusError)
            }
        } else {
            Button(
                onClick = onSeparateStems,
                enabled = playerState.hasTrack && !playerState.isExporting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent.primary),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (playerState.aiReady) "Re-run AI Separation" else "AI Separate Track",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    // Export Processed WAV Card
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(icon = Icons.Rounded.Download, title = "Export Processed WAV")
            if (playerState.isExporting) {
                Text(
                    text = "${playerState.exportProgress}%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent.onDarkText,
                )
            }
        }

        Text(
            text = "Renders the active FX chain (Audio Focus / AI stem, Slowed / Nightcore, Reverb, 8D) atomically to Music/PrudhviAudioFx as 16-bit PCM WAV.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = StudioTextSecondary,
        )

        if (playerState.isExporting) {
            LinearProgressIndicator(
                progress = { (playerState.exportProgress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
                color = StatusLive,
                trackColor = StudioSurfaceElevated,
            )
        }

        OutlinedButton(
            onClick = onExportWav,
            enabled = playerState.hasTrack && !playerState.isExporting && !playerState.aiRunning,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (playerState.hasTrack) accent.primary else StudioBorder),
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (playerState.isExporting) "Exporting..." else "Export WAV",
                color = StudioTextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun formatClock(seconds: Float): String {
    if (!seconds.isFinite() || seconds < 0f) return "0:00"
    val total = seconds.toInt()
    val m = total / 60
    val s = total % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}

@Composable
private fun StudioCard(
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    val accent = LocalAccentPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = StudioTextPrimary,
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioBgDeep.copy(alpha = 0.85f))
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = StudioTextSecondary,
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = StudioTextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val accent = LocalAccentPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = StudioTextPrimary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.container)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = valueText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent.onDarkText,
                )
            }
        }
        Slider(
            value = OmniFxState.finiteOrDefault(value, range.start).coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent.primary,
                inactiveTrackColor = StudioSurfaceElevated,
            ),
        )
    }
}

@Composable
private fun BannerMessage(text: String, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text = text, fontSize = 11.sp, lineHeight = 15.sp, color = color)
    }
}

@Composable
private fun LiveSpectrumMiniCanvas(
    enabled: Boolean,
    state: OmniFxState,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentPalette.current
    val transition = rememberInfiniteTransition(label = "spectrum")
    val animDuration = (1100f / state.playbackSpeed.coerceIn(0.65f, 1.35f)).roundToInt()
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = animDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spectrumPhase",
    )

    Canvas(modifier = modifier) {
        val barCount = 9
        val gap = size.width * 0.045f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val bassBoostFactor = ((state.bassDb + 12f) / 27f).coerceIn(0.2f, 1f)
        val midFactor = ((state.midDb + 12f) / 24f).coerceIn(0.2f, 1f)
        val trebleFactor = ((state.trebleDb + 12f) / 24f).coerceIn(0.2f, 1f)

        for (i in 0 until barCount) {
            val weight = when {
                i < 3 -> bassBoostFactor
                i < 6 -> midFactor
                else -> trebleFactor
            }
            val wave = if (enabled) {
                0.35f + 0.65f * ((sin(phase + i * 0.85f) + 1f) * 0.5f)
            } else {
                0.15f
            }
            val barHeight = (size.height * weight * wave).coerceIn(size.height * 0.14f, size.height)
            val x = i * (barWidth + gap)
            val y = (size.height - barHeight) * 0.5f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = if (enabled) listOf(accent.secondary, accent.primary)
                    else listOf(StudioTextSecondary.copy(alpha = 0.4f), StudioSurfaceElevated),
                ),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun EqCurveCanvas(
    bassDb: Float,
    midDb: Float,
    trebleDb: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentPalette.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        // Subtle horizontal grid lines
        for (line in 0..4) {
            val y = h * (line / 4f)
            drawLine(
                color = if (line == 2) StudioBorderStrong else StudioBorder,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (line == 2) 1.5f else 1f,
            )
        }

        fun dbToY(db: Float): Float {
            val norm = (db / 15f).coerceIn(-1f, 1f)
            return midY - norm * (h * 0.40f)
        }

        val p0 = Offset(0f, dbToY(bassDb * 0.9f))
        val p1 = Offset(w * 0.18f, dbToY(bassDb))
        val p2 = Offset(w * 0.50f, dbToY(midDb))
        val p3 = Offset(w * 0.82f, dbToY(trebleDb))
        val p4 = Offset(w, dbToY(trebleDb * 0.9f))

        val linePath = Path().apply {
            moveTo(p0.x, p0.y)
            cubicTo(w * 0.08f, p0.y, w * 0.10f, p1.y, p1.x, p1.y)
            cubicTo(w * 0.30f, p1.y, w * 0.38f, p2.y, p2.x, p2.y)
            cubicTo(w * 0.62f, p2.y, w * 0.70f, p3.y, p3.x, p3.y)
            cubicTo(w * 0.90f, p3.y, w * 0.94f, p4.y, p4.x, p4.y)
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = if (enabled) {
                    listOf(accent.primary.copy(alpha = 0.40f), Color.Transparent)
                } else {
                    listOf(StudioTextSecondary.copy(alpha = 0.14f), Color.Transparent)
                },
            ),
        )

        drawPath(
            path = linePath,
            brush = if (enabled) {
                Brush.horizontalGradient(listOf(accent.primary, accent.secondary))
            } else {
                Brush.horizontalGradient(listOf(StudioTextSecondary, StudioTextSecondary))
            },
            style = Stroke(width = 5f, cap = StrokeCap.Round),
        )

        listOf(p1, p2, p3).forEach { pt ->
            drawCircle(
                color = if (enabled) accent.primary.copy(alpha = 0.32f) else Color.Transparent,
                radius = 16f,
                center = pt,
            )
            drawCircle(
                color = if (enabled) Color.White else StudioTextSecondary,
                radius = 7f,
                center = pt,
            )
        }
    }
}

@Composable
private fun OrbitRadarCanvas(
    enabled: Boolean,
    surround3d: Int,
    eightD: Boolean,
    eightDRate: Float,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentPalette.current
    val transition = rememberInfiniteTransition(label = "orbit")
    val periodMs = (1000f / eightDRate.coerceIn(0.1f, 1.5f)).roundToInt().coerceIn(500, 10000)
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitAngle",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension * 0.46f
        val widthNorm = (surround3d / 1000f).coerceIn(0f, 1f)

        // Concentric radar rings
        listOf(1f, 0.72f, 0.44f).forEach { scale ->
            drawCircle(
                color = StudioBorderStrong,
                radius = maxR * scale,
                center = center,
                style = Stroke(width = 1.5f),
            )
        }

        // Crosshairs
        drawLine(StudioBorder, Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), 1f)
        drawLine(StudioBorder, Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), 1f)

        // 3D stereo width halo
        if (enabled && widthNorm > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.primary.copy(alpha = 0.25f * widthNorm), Color.Transparent),
                    center = center,
                    radius = maxR * (0.35f + 0.65f * widthNorm),
                ),
                radius = maxR * (0.35f + 0.65f * widthNorm),
                center = center,
            )
        }

        // Center listener node
        drawCircle(
            color = StudioSurfaceElevated,
            radius = maxR * 0.20f,
            center = center,
        )
        drawCircle(
            color = if (enabled) accent.primary else StudioTextSecondary,
            radius = maxR * 0.11f,
            center = center,
        )

        // Orbiting 8D sound source node
        if (eightD && enabled) {
            val orbitR = maxR * (0.58f + 0.30f * widthNorm)
            val nodePos = Offset(
                x = center.x + cos(orbitAngle) * orbitR,
                y = center.y + sin(orbitAngle) * orbitR,
            )
            drawCircle(
                color = accent.secondary.copy(alpha = 0.32f),
                radius = 28f,
                center = nodePos,
            )
            drawCircle(
                brush = Brush.linearGradient(listOf(accent.primary, accent.secondary)),
                radius = 13f,
                center = nodePos,
            )
            drawCircle(
                color = Color.White,
                radius = 5f,
                center = nodePos,
            )
        } else if (enabled && widthNorm > 0.05f) {
            val spread = maxR * (0.45f + 0.45f * widthNorm)
            listOf(-1f, 1f).forEach { side ->
                val speakerPos = Offset(center.x + side * spread, center.y)
                drawCircle(color = accent.primary.copy(alpha = 0.3f), radius = 20f, center = speakerPos)
                drawCircle(color = accent.primary, radius = 9f, center = speakerPos)
            }
        }
    }
}

private fun presetIcon(preset: OmniPreset): ImageVector = when (preset.name) {
    "Slowed + Reverb" -> Icons.Rounded.SlowMotionVideo
    "Ultra Slowed" -> Icons.Rounded.Nightlight
    "Nightcore" -> Icons.Rounded.Bolt
    "Lo-Fi Chill" -> Icons.Rounded.Headphones
    "Late Night" -> Icons.Rounded.Bedtime
    "Deep Reverb" -> Icons.Rounded.Waves
    "8D Orbit" -> Icons.Rounded.SurroundSound
    "3D Theater" -> Icons.Rounded.Speaker
    "Bass Boost" -> Icons.Rounded.GraphicEq
    "Club Bass" -> Icons.Rounded.MusicNote
    "Electronic" -> Icons.Rounded.Speed
    "Acoustic" -> Icons.Rounded.Equalizer
    "Vocal Clear" -> Icons.Rounded.RecordVoiceOver
    else -> Icons.Rounded.AutoAwesome
}

private fun formatDb(db: Float): String {
    if (!db.isFinite()) return "0 dB"
    val rounded = db.roundToInt()
    return if (rounded > 0) "+$rounded dB" else "$rounded dB"
}

@Preview(name = "Modes — Slowed + Reverb", widthDp = 412, heightDp = 915)
@Composable
private fun StudioModesPreview() {
    val sample = OmniFxState().applyPreset(OmniPresets.first { it.name == "Slowed + Reverb" })
    PrudhviAudioFxTheme(appTheme = sample.theme) {
        StudioScreen(
            state = sample,
            attachedSessions = listOf(0),
            knownApps = emptyList(),
            globalMixFailed = false,
            systemCaptureActive = false,
            captureBlocked = false,
            captureError = null,
            sleepRemainingSeconds = 0,
            onUpdate = {},
            onToggleSystemCapture = {},
            onStartSleepTimer = {},
            onCancelSleepTimer = {},
            initialTab = 0,
            systemCaptureSupported = true,
        )
    }
}

@Preview(name = "Mixer — EQ Curve & Reverb", widthDp = 412, heightDp = 915)
@Composable
private fun StudioMixerPreview() {
    val sample = OmniFxState(theme = AppTheme.BLUE).applyPreset(OmniPresets.first { it.name == "Slowed + Reverb" })
    PrudhviAudioFxTheme(appTheme = sample.theme) {
        StudioScreen(
            state = sample,
            attachedSessions = listOf(0),
            knownApps = emptyList(),
            globalMixFailed = false,
            systemCaptureActive = true,
            captureBlocked = false,
            captureError = null,
            sleepRemainingSeconds = 0,
            onUpdate = {},
            onToggleSystemCapture = {},
            onStartSleepTimer = {},
            onCancelSleepTimer = {},
            initialTab = 1,
            systemCaptureSupported = true,
        )
    }
}

@Preview(name = "Studio Player & AI Stems", widthDp = 412, heightDp = 915)
@Composable
private fun StudioPlayerPreview() {
    val sample = OmniFxState(
        theme = AppTheme.PURPLE,
        focusMode = AudioFocus.INSTRUMENTS_ONLY,
    ).applyPreset(OmniPresets.first { it.name == "Slowed + Reverb" })
    PrudhviAudioFxTheme(appTheme = sample.theme) {
        StudioScreen(
            state = sample,
            attachedSessions = listOf(0),
            knownApps = emptyList(),
            globalMixFailed = false,
            systemCaptureActive = true,
            captureBlocked = false,
            captureError = null,
            sleepRemainingSeconds = 0,
            onUpdate = {},
            onToggleSystemCapture = {},
            onStartSleepTimer = {},
            onCancelSleepTimer = {},
            initialTab = 2,
            systemCaptureSupported = true,
            playerState = StudioPlayerUiState(
                trackTitle = "PrudhviAudioFx Demo Synth",
                hasTrack = true,
                isPlaying = true,
                positionSec = 6.2f,
                durationSec = 16.0f,
                sampleRate = 44100,
                modelDownloaded = true,
                aiReady = true,
            ),
        )
    }
}

@Preview(name = "Spatial — 8D Radar", widthDp = 412, heightDp = 915)
@Composable
private fun StudioSpatialPreview() {
    val sample = OmniFxState(theme = AppTheme.GREEN).applyPreset(OmniPresets.first { it.name == "8D Orbit" })
    PrudhviAudioFxTheme(appTheme = sample.theme) {
        StudioScreen(
            state = sample,
            attachedSessions = listOf(0),
            knownApps = emptyList(),
            globalMixFailed = false,
            systemCaptureActive = true,
            captureBlocked = false,
            captureError = null,
            sleepRemainingSeconds = 0,
            onUpdate = {},
            onToggleSystemCapture = {},
            onStartSleepTimer = {},
            onCancelSleepTimer = {},
            initialTab = 3,
            systemCaptureSupported = true,
        )
    }
}

@Preview(name = "System — Watchdog & Live AI", widthDp = 412, heightDp = 915)
@Composable
private fun StudioSystemPreview() {
    val sample = OmniFxState(theme = AppTheme.SUNSET, liveAiEnabled = false)
    PrudhviAudioFxTheme(appTheme = sample.theme) {
        StudioScreen(
            state = sample,
            attachedSessions = listOf(0),
            knownApps = emptyList(),
            globalMixFailed = false,
            systemCaptureActive = false,
            captureBlocked = false,
            captureError = null,
            sleepRemainingSeconds = 0,
            onUpdate = {},
            onToggleSystemCapture = {},
            onStartSleepTimer = {},
            onCancelSleepTimer = {},
            initialTab = 4,
            systemCaptureSupported = true,
            safeModeRecovered = true,
            hasCrashLog = true,
        )
    }
}
