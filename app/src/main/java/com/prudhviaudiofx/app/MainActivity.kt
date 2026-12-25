package com.prudhviaudiofx.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.prudhviaudiofx.app.service.OmniFxService
import com.prudhviaudiofx.app.ui.StudioScreen
import com.prudhviaudiofx.app.ui.theme.PrudhviAudioFxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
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
                                recordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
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
                )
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
