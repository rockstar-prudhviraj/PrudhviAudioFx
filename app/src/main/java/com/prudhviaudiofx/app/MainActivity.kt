package com.prudhviaudiofx.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.prudhviaudiofx.app.safety.CrashWatchdog
import com.prudhviaudiofx.app.service.OmniFxService
import com.prudhviaudiofx.app.ui.StudioScreen
import com.prudhviaudiofx.app.ui.theme.PrudhviAudioFxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            )
        }
        super.onCreate(savedInstanceState)

        OmniFxService.ensureRunning(applicationContext)
        handleIncomingAudioEffectPanelIntent(intent)

        val appVersion = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0),
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionName
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.3.3"

        setContent {
            val state by OmniFxService.stateFlow.collectAsState()
            val attachedSessions by OmniFxService.sessionsFlow.collectAsState()
            val knownApps by OmniFxService.knownAppsFlow.collectAsState()
            val globalMixFailed by OmniFxService.globalMixFailedFlow.collectAsState()
            val systemCaptureActive by OmniFxService.captureActiveFlow.collectAsState()
            val captureBlocked by OmniFxService.captureBlockedFlow.collectAsState()
            val captureError by OmniFxService.captureErrorFlow.collectAsState()
            val sleepRemainingSeconds by OmniFxService.sleepRemainingSecondsFlow.collectAsState()
            val liveAiStatus by OmniFxService.liveAiStatusFlow.collectAsState()
            val playerState by OmniFxService.playerStateFlow.collectAsState()

            var safeModeRecovered by remember {
                mutableStateOf(CrashWatchdog.lastLaunchState.safeModeActivated)
            }
            var hasCrashLog by remember {
                mutableStateOf(CrashWatchdog.hasCrashLog(applicationContext))
            }

            val audioPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                uri?.let { OmniFxService.loadAudioUri(applicationContext, it) }
            }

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
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    OmniFxService.reportCaptureError("System Capture requires Android 10 (API 29) or higher.")
                    return
                }
                val mgr = ContextCompat.getSystemService(
                    this@MainActivity,
                    MediaProjectionManager::class.java,
                )
                val captureIntent = runCatching { mgr?.createScreenCaptureIntent() }.getOrNull()
                if (captureIntent == null) {
                    OmniFxService.reportCaptureError("Screen capture is not available on this device.")
                    return
                }
                runCatching {
                    projectionLauncher.launch(captureIntent)
                }.onFailure { error ->
                    Log.w(TAG, "Unable to launch screen capture prompt: ${error.message}")
                    OmniFxService.reportCaptureError("System denied opening the audio capture prompt.")
                }
            }

            val recordAudioPermission = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    launchScreenCapturePrompt()
                } else {
                    OmniFxService.reportCaptureError("Microphone permission is required for System Capture.")
                }
            }

            LaunchedEffect(Unit) {
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
                    (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    runCatching { notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
            }

            PrudhviAudioFxTheme(appTheme = state.theme) {
                StudioScreen(
                    state = state,
                    attachedSessions = attachedSessions,
                    knownApps = knownApps,
                    globalMixFailed = globalMixFailed,
                    systemCaptureActive = systemCaptureActive,
                    captureBlocked = captureBlocked,
                    captureError = captureError,
                    sleepRemainingSeconds = sleepRemainingSeconds,
                    onUpdate = { OmniFxService.updateState(applicationContext, it) },
                    onToggleSystemCapture = { enableCapture ->
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@StudioScreen
                        if (enableCapture) {
                            OmniFxService.ensureRunning(applicationContext)
                            val hasRecordPermission = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasRecordPermission) {
                                launchScreenCapturePrompt()
                            } else {
                                runCatching {
                                    recordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }.onFailure {
                                    OmniFxService.reportCaptureError("Unable to request audio permission.")
                                }
                            }
                        } else {
                            OmniFxService.stopMediaProjectionCapture(applicationContext)
                        }
                    },
                    onStartSleepTimer = { minutes ->
                        OmniFxService.setSleepTimer(applicationContext, minutes)
                    },
                    onCancelSleepTimer = {
                        OmniFxService.setSleepTimer(applicationContext, 0)
                    },
                    appVersion = appVersion,
                    playerState = playerState,
                    liveAiStatus = liveAiStatus,
                    safeModeRecovered = safeModeRecovered,
                    hasCrashLog = hasCrashLog,
                    onOpenAudioFile = {
                        runCatching { audioPickerLauncher.launch(arrayOf("audio/*")) }
                            .onFailure { Log.w(TAG, "Unable to launch audio file picker: ${it.message}") }
                    },
                    onLoadDemoSynth = { OmniFxService.loadDemoSynth(applicationContext) },
                    onTogglePlayerPlayPause = { OmniFxService.togglePlayerPlayPause() },
                    onStopPlayer = { OmniFxService.stopPlayer() },
                    onSeekPlayer = { sec -> OmniFxService.seekPlayer(sec) },
                    onSeparateStems = { OmniFxService.separatePlayerStems() },
                    onCancelAi = { OmniFxService.cancelPlayerAi() },
                    onExportWav = { OmniFxService.exportPlayerWav() },
                    onDismissSafeMode = {
                        CrashWatchdog.clearSafeModeBanner()
                        safeModeRecovered = false
                    },
                    onMinimizeApp = {
                        runCatching { moveTaskToBack(true) }
                            .onFailure { Log.w(TAG, "Unable to minimize task: ${it.message}") }
                    },
                    onExitApp = {
                        OmniFxService.stopAndExit(applicationContext)
                        runCatching { finishAndRemoveTask() }
                            .onFailure { finish() }
                    },
                ) {
                    CrashWatchdog.clearCrashLog(applicationContext)
                    hasCrashLog = false
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        OmniFxService.ensureRunning(applicationContext)
        OmniFxService.refreshPlayerModelStatus()
    }

    override fun onStop() {
        OmniFxService.flushPendingSave(applicationContext)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAudioEffectPanelIntent(intent)
    }

    private fun handleIncomingAudioEffectPanelIntent(intent: Intent?) {
        val action = runCatching { intent?.action }.getOrNull() ?: return
        if (action != AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL) return
        val sessionId = runCatching {
            intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) ?: -1
        }.getOrDefault(-1)
        val pkg = runCatching {
            intent?.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "unknown"

        if ((sessionId > 0) && (pkg != packageName)) {
            OmniFxService.notifySessionOpened(
                context = applicationContext,
                sessionId = sessionId,
                packageName = pkg,
            )
        }
        runCatching { setResult(RESULT_OK) }
    }

    companion object {
        private const val TAG = "PrudhviAudioFx"
    }
}
