package com.prudhviaudiofx.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.prudhviaudiofx.app.MainActivity
import com.prudhviaudiofx.app.R
import com.prudhviaudiofx.app.ai.AiStemSeparator
import com.prudhviaudiofx.app.ai.LiveAiSeparator
import com.prudhviaudiofx.app.dsp.UniversalDspManager
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.ConnectedSession
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.player.StudioAudioPlayer
import com.prudhviaudiofx.app.player.StudioPlayerUiState
import com.prudhviaudiofx.app.safety.CrashWatchdog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class OmniFxService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Caught unhandled service coroutine exception safely", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private var localDspManager: UniversalDspManager? = null
    private var localLiveAiSeparator: LiveAiSeparator? = null
    private var localStudioPlayer: StudioAudioPlayer? = null
    private var projectionPromoted = false
    private var audioManager: AudioManager? = null
    private val crashCleanupHook: () -> Unit = {
        runCatching { localStudioPlayer?.release() }
        runCatching { localLiveAiSeparator?.shutdown() }
        runCatching { localDspManager?.releaseAll() }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices.orEmpty().any { it.isSink }) {
                Log.d(TAG, "Audio output device added; reconciling DSP attachments")
                localDspManager?.reconcileAttachments()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (removedDevices.orEmpty().any { it.isSink }) {
                Log.d(TAG, "Audio output device removed; reconciling DSP attachments")
                localDspManager?.reconcileAttachments()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        _stateFlow.value = FxPreferences.load(applicationContext)
        createNotificationChannel()
        if (!startForegroundCompat(includeMediaProjection = false)) {
            Log.e(TAG, "Initial startForeground failed; stopping service gracefully")
            stopSelf()
            return
        }

        val liveAi = LiveAiSeparator(
            contextProvider = { applicationContext },
            statusCallback = { _, message ->
                _liveAiStatusFlow.value = message
            },
        )
        val player = StudioAudioPlayer(
            context = applicationContext,
            scope = serviceScope,
            stateProvider = { _stateFlow.value },
        )
        localLiveAiSeparator = liveAi
        localStudioPlayer = player
        _playerStateFlow.value = player.uiState.value
        serviceScope.launch {
            player.uiState.collect { ui ->
                _playerStateFlow.value = ui
            }
        }
        CrashWatchdog.registerCleanupHook(crashCleanupHook)

        val manager = UniversalDspManager(
            scope = serviceScope,
            onSleepFinished = {
                updateState(
                    applicationContext,
                    _stateFlow.value.copy(enabled = false, eightD = false),
                    immediateSave = true,
                )
            },
            onSessionsChanged = { attachedIds, knownApps, globalMixFailed ->
                _sessionsFlow.value = attachedIds
                _knownAppsFlow.value = knownApps
                _globalMixFailedFlow.value = globalMixFailed
                postNotificationUpdate()
            },
            onCaptureStatusChanged = { active, blocked, error ->
                _captureActiveFlow.value = active
                _captureBlockedFlow.value = blocked
                _captureErrorFlow.value = error
                if (!active && projectionPromoted) {
                    mainHandler.post {
                        if (!_captureActiveFlow.value && projectionPromoted) {
                            startForegroundCompat(includeMediaProjection = false)
                        }
                    }
                }
                postNotificationUpdate()
            },
            onSleepRemainingChanged = { seconds ->
                _sleepRemainingSecondsFlow.value = seconds
            },
            liveAiSeparator = liveAi,
        )

        localDspManager = manager
        dspManager = manager
        activeService = this
        manager.applyState(_stateFlow.value)

        // Execute any Studio Player action queued while the service was starting
        pendingPlayerAction?.let { pending ->
            pendingPlayerAction = null
            pending(player)
        }

        pendingAppSessions.entries.toList().forEach { (sessionId, pkg) ->
            manager.registerAppSession(sessionId, pkg)
        }
        pendingAppSessions.clear()

        manager.reconcileAttachments()
        refreshSessions()

        runCatching {
            audioManager = ContextCompat.getSystemService(this, AudioManager::class.java)
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }.onFailure { error ->
            Log.w(TAG, "Unable to register AudioDeviceCallback: ${error.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (localDspManager == null) {
            if (!startForegroundCompat(includeMediaProjection = false)) {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val action = runCatching { intent?.action }.getOrNull()
        when (action) {
            ACTION_START_MEDIA_PROJECTION -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    _captureErrorFlow.value = "System Capture requires Android 10 (API 29) or higher."
                    startForegroundCompat(includeMediaProjection = false)
                } else {
                    val resultCode = runCatching {
                        intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
                    }.getOrDefault(0)
                    val dataIntent = runCatching {
                        intent?.let {
                            IntentCompat.getParcelableExtra(it, EXTRA_DATA_INTENT, Intent::class.java)
                        }
                    }.getOrNull()

                    if ((resultCode == Activity.RESULT_OK) && (dataIntent != null)) {
                        val promoted = startForegroundCompat(includeMediaProjection = true)
                        if (promoted) {
                            val mgr = ContextCompat.getSystemService(
                                this,
                                MediaProjectionManager::class.java,
                            )
                            val projection = runCatching {
                                mgr?.getMediaProjection(resultCode, dataIntent)
                            }.onFailure {
                                Log.e(TAG, "getMediaProjection failed", it)
                            }.getOrNull()
                            if (projection != null) {
                                val started = localDspManager?.startSystemCapture(projection) ?: false
                                if (!started) {
                                    startForegroundCompat(includeMediaProjection = false)
                                }
                            } else {
                                _captureErrorFlow.value = "Could not start playback capture token."
                                startForegroundCompat(includeMediaProjection = false)
                            }
                        } else {
                            _captureErrorFlow.value = "System denied media projection foreground service."
                            startForegroundCompat(includeMediaProjection = false)
                        }
                    } else {
                        startForegroundCompat(includeMediaProjection = projectionPromoted)
                    }
                }
            }

            ACTION_STOP_MEDIA_PROJECTION -> {
                localDspManager?.stopSystemCapture()
                startForegroundCompat(includeMediaProjection = false)
            }

            ACTION_ATTACH_SESSION -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                val sessionId = runCatching { intent?.getIntExtra(EXTRA_SESSION_ID, 0) ?: 0 }.getOrDefault(0)
                val pkg = runCatching { intent?.getStringExtra(EXTRA_PACKAGE_NAME) }.getOrNull() ?: "unknown"
                if ((sessionId > 0) && (pkg != packageName)) {
                    localDspManager?.registerAppSession(sessionId, pkg)
                    refreshSessions()
                }
            }

            ACTION_DETACH_SESSION -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                val sessionId = runCatching { intent?.getIntExtra(EXTRA_SESSION_ID, 0) ?: 0 }.getOrDefault(0)
                if (sessionId > 0) {
                    localDspManager?.unregisterAppSession(sessionId)
                    refreshSessions()
                }
            }

            ACTION_APPLY_STATE -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                localDspManager?.applyState(_stateFlow.value)
                postNotificationUpdate()
            }

            ACTION_TOGGLE_ENABLED -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                val toggled = _stateFlow.value.copy(enabled = !_stateFlow.value.enabled)
                updateState(applicationContext, toggled, immediateSave = true)
            }

            ACTION_SET_SLEEP_TIMER -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                val minutes = runCatching { intent?.getIntExtra(EXTRA_SLEEP_MINUTES, 0) ?: 0 }.getOrDefault(0)
                localDspManager?.startSleepTimer(minutes)
            }

            ACTION_STOP_SERVICE -> {
                flushPendingSave(applicationContext)
                CrashWatchdog.clearSessionMarker(applicationContext)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                startForegroundCompat(includeMediaProjection = projectionPromoted)
                localDspManager?.reconcileAttachments()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        flushPendingSave(applicationContext)
        CrashWatchdog.unregisterCleanupHook(crashCleanupHook)
        CrashWatchdog.clearSessionMarker(applicationContext)
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        audioManager = null
        runCatching { localStudioPlayer?.release() }
        localStudioPlayer = null
        runCatching { localLiveAiSeparator?.shutdown() }
        localLiveAiSeparator = null
        runCatching { AiStemSeparator.releaseSession() }
        localDspManager?.releaseAll()
        if (activeService === this) {
            activeService = null
        }
        if (dspManager === localDspManager) {
            dspManager = null
        }
        localDspManager = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun refreshSessions() {
        _sessionsFlow.value = localDspManager?.activeSessionIds().orEmpty()
        _knownAppsFlow.value = localDspManager?.knownSessions().orEmpty()
        _globalMixFailedFlow.value = localDspManager?.isGlobalMixFailed() ?: false
        postNotificationUpdate()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appName = getString(R.string.app_name)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "$appName Audio Engine",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Applies equalizer, bass, loudness, reverb, and spatial effects across all apps"
        }
        val nm = ContextCompat.getSystemService(this, NotificationManager::class.java)
        nm?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val appName = getString(R.string.app_name)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, OmniFxService::class.java).apply {
            action = ACTION_TOGGLE_ENABLED
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, OmniFxService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val state = _stateFlow.value
        val enabled = state.enabled
        val presetLabel = state.selectedPreset
        val focusSuffix = if (state.focusMode != AudioFocus.FULL) " • ${state.focusMode.shortLabel}" else ""
        val sessions = _sessionsFlow.value
        val statusText = when {
            !enabled -> "Effects bypassed (OFF)"
            _captureActiveFlow.value -> "$presetLabel$focusSuffix • Capture DSP active"
            sessions.contains(UniversalDspManager.GLOBAL_SESSION_ID) && (sessions.size > 1) ->
                "$presetLabel$focusSuffix • Global + ${sessions.size - 1} app(s)"
            sessions.contains(UniversalDspManager.GLOBAL_SESSION_ID) ->
                "$presetLabel$focusSuffix • Global Mix (All Apps)"
            sessions.isNotEmpty() ->
                "$presetLabel$focusSuffix • ${sessions.size} app session(s)"
            else ->
                "Waiting for audio session"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(appName)
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_stat_audiofx)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, if (enabled) "Bypass" else "Enable", togglePendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    internal fun postNotificationUpdate() {
        mainHandler.post {
            updateNotificationInternal()
        }
    }

    private fun updateNotificationInternal() {
        runCatching {
            val nm = ContextCompat.getSystemService(this, NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        }.onFailure { error ->
            Log.w(TAG, "Unable to update notification: ${error.message}")
        }
    }

    private fun startForegroundCompat(includeMediaProjection: Boolean): Boolean {
        val notification = buildNotification()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                if (includeMediaProjection) {
                    fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
                startForeground(NOTIFICATION_ID, notification, fgType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            projectionPromoted = includeMediaProjection
        }.onFailure { error ->
            Log.e(TAG, "startForeground failed (mediaProjection=$includeMediaProjection)", error)
            if (includeMediaProjection) {
                projectionPromoted = false
            }
        }.isSuccess
    }

    companion object {
        private const val TAG = "PrudhviAudioFx"
        private const val CHANNEL_ID = "PrudhviAudioFx_engine_channel"
        private const val NOTIFICATION_ID = 1001
        private const val MAX_PENDING_SESSIONS = 32
        private const val SAVE_DEBOUNCE_MS = 250L

        const val ACTION_ATTACH_SESSION = "com.prudhviaudiofx.app.action.ATTACH_SESSION"
        const val ACTION_DETACH_SESSION = "com.prudhviaudiofx.app.action.DETACH_SESSION"
        const val ACTION_APPLY_STATE = "com.prudhviaudiofx.app.action.APPLY_STATE"
        const val ACTION_TOGGLE_ENABLED = "com.prudhviaudiofx.app.action.TOGGLE_ENABLED"
        const val ACTION_START_MEDIA_PROJECTION = "com.prudhviaudiofx.app.action.START_MEDIA_PROJECTION"
        const val ACTION_STOP_MEDIA_PROJECTION = "com.prudhviaudiofx.app.action.STOP_MEDIA_PROJECTION"
        const val ACTION_SET_SLEEP_TIMER = "com.prudhviaudiofx.app.action.SET_SLEEP_TIMER"
        const val ACTION_STOP_SERVICE = "com.prudhviaudiofx.app.action.STOP_SERVICE"

        const val EXTRA_SESSION_ID = "com.prudhviaudiofx.app.extra.SESSION_ID"
        const val EXTRA_PACKAGE_NAME = "com.prudhviaudiofx.app.extra.PACKAGE_NAME"
        const val EXTRA_RESULT_CODE = "com.prudhviaudiofx.app.extra.RESULT_CODE"
        const val EXTRA_DATA_INTENT = "com.prudhviaudiofx.app.extra.DATA_INTENT"
        const val EXTRA_SLEEP_MINUTES = "com.prudhviaudiofx.app.extra.SLEEP_MINUTES"

        private val pendingAppSessions = ConcurrentHashMap<Int, String>()
        private val saveHandler = Handler(Looper.getMainLooper())
        @Volatile
        private var pendingSaveRunnable: Runnable? = null

        private val _stateFlow = MutableStateFlow(OmniFxState())
        val stateFlow: StateFlow<OmniFxState> = _stateFlow.asStateFlow()

        private val _sessionsFlow = MutableStateFlow<List<Int>>(emptyList())
        val sessionsFlow: StateFlow<List<Int>> = _sessionsFlow.asStateFlow()

        private val _knownAppsFlow = MutableStateFlow<List<ConnectedSession>>(emptyList())
        val knownAppsFlow: StateFlow<List<ConnectedSession>> = _knownAppsFlow.asStateFlow()

        private val _globalMixFailedFlow = MutableStateFlow(value = false)
        val globalMixFailedFlow: StateFlow<Boolean> = _globalMixFailedFlow.asStateFlow()

        private val _captureActiveFlow = MutableStateFlow(value = false)
        val captureActiveFlow: StateFlow<Boolean> = _captureActiveFlow.asStateFlow()

        private val _captureBlockedFlow = MutableStateFlow(value = false)
        val captureBlockedFlow: StateFlow<Boolean> = _captureBlockedFlow.asStateFlow()

        private val _captureErrorFlow = MutableStateFlow<String?>(null)
        val captureErrorFlow: StateFlow<String?> = _captureErrorFlow.asStateFlow()

        private val _sleepRemainingSecondsFlow = MutableStateFlow(0)
        val sleepRemainingSecondsFlow: StateFlow<Int> = _sleepRemainingSecondsFlow.asStateFlow()

        private val _liveAiStatusFlow = MutableStateFlow("")
        val liveAiStatusFlow: StateFlow<String> = _liveAiStatusFlow.asStateFlow()

        private val _playerStateFlow = MutableStateFlow(StudioPlayerUiState())
        val playerStateFlow: StateFlow<StudioPlayerUiState> = _playerStateFlow.asStateFlow()

        @Volatile
        private var pendingPlayerAction: ((StudioAudioPlayer) -> Unit)? = null

        @Volatile
        private var activeService: OmniFxService? = null

        @Volatile
        var dspManager: UniversalDspManager? = null
            private set

        private fun safeStartForegroundService(context: Context, intent: Intent) {
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { error ->
                Log.w(TAG, "Unable to start foreground service: ${error.message}")
            }
        }

        fun ensureRunning(context: Context) {
            if (activeService != null) {
                dspManager?.reconcileAttachments()
                return
            }
            val intent = Intent(context, OmniFxService::class.java)
            safeStartForegroundService(context, intent)
        }

        fun reportCaptureError(message: String) {
            _captureErrorFlow.value = message
        }

        fun startMediaProjectionCapture(context: Context, resultCode: Int, dataIntent: Intent) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                _captureErrorFlow.value = "System Capture requires Android 10 (API 29) or higher."
                return
            }
            val intent = Intent(context, OmniFxService::class.java).apply {
                action = ACTION_START_MEDIA_PROJECTION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, dataIntent)
            }
            safeStartForegroundService(context, intent)
        }

        fun stopMediaProjectionCapture(context: Context) {
            dspManager?.stopSystemCapture()
            if (activeService == null) return
            val intent = Intent(context, OmniFxService::class.java).apply {
                action = ACTION_STOP_MEDIA_PROJECTION
            }
            safeStartForegroundService(context, intent)
        }

        fun flushPendingSave(context: Context) {
            pendingSaveRunnable?.let { saveHandler.removeCallbacks(it) }
            pendingSaveRunnable = null
            FxPreferences.save(context.applicationContext ?: context, _stateFlow.value)
        }

        private fun scheduleSave(context: Context, immediate: Boolean) {
            val appCtx = context.applicationContext ?: context
            pendingSaveRunnable?.let { saveHandler.removeCallbacks(it) }
            if (immediate) {
                pendingSaveRunnable = null
                FxPreferences.save(appCtx, _stateFlow.value)
            } else {
                val runnable = Runnable {
                    pendingSaveRunnable = null
                    FxPreferences.save(appCtx, _stateFlow.value)
                }
                pendingSaveRunnable = runnable
                saveHandler.postDelayed(runnable, SAVE_DEBOUNCE_MS)
            }
        }

        fun updateState(
            context: Context,
            newState: OmniFxState,
            immediateSave: Boolean = false,
        ) {
            val previous = _stateFlow.value
            val safe = newState.sanitized()
            _stateFlow.value = safe

            val structuralChange = (previous.enabled != safe.enabled) ||
                (previous.routingMode != safe.routingMode) ||
                (previous.selectedPreset != safe.selectedPreset) ||
                (previous.theme != safe.theme) ||
                (previous.focusMode != safe.focusMode) ||
                (previous.liveAiEnabled != safe.liveAiEnabled)

            scheduleSave(context, immediate = immediateSave || structuralChange)

            val manager = dspManager
            if (manager != null) {
                manager.applyState(safe)
                if (structuralChange) {
                    activeService?.postNotificationUpdate()
                }
            } else {
                val intent = Intent(context, OmniFxService::class.java).apply {
                    action = ACTION_APPLY_STATE
                }
                safeStartForegroundService(context, intent)
            }
        }

        private fun withPlayer(context: Context, action: (StudioAudioPlayer) -> Unit) {
            val player = activeService?.localStudioPlayer
            if (player != null) {
                action(player)
            } else {
                pendingPlayerAction = action
                ensureRunning(context)
            }
        }

        fun loadDemoSynth(context: Context) = withPlayer(context) { it.loadDemoSynth() }
        fun loadAudioUri(context: Context, uri: Uri) = withPlayer(context) { it.loadUri(uri) }
        fun togglePlayerPlayPause() { activeService?.localStudioPlayer?.togglePlayPause() }
        fun stopPlayer() { activeService?.localStudioPlayer?.stop() }
        fun seekPlayer(seconds: Float) { activeService?.localStudioPlayer?.seekTo(seconds) }
        fun separatePlayerStems() { activeService?.localStudioPlayer?.separateWithAi() }
        fun cancelPlayerAi() { activeService?.localStudioPlayer?.cancelAiSeparation() }
        fun exportPlayerWav() { activeService?.localStudioPlayer?.exportWav() }
        fun refreshPlayerModelStatus() { activeService?.localStudioPlayer?.refreshModelStatus() }

        fun setSleepTimer(context: Context, minutes: Int) {
            val manager = dspManager
            if (manager != null) {
                manager.startSleepTimer(minutes)
                return
            }
            // Do not spin up a foreground service just to cancel a nonexistent timer.
            if (minutes <= 0) {
                _sleepRemainingSecondsFlow.value = 0
                return
            }
            val intent = Intent(context, OmniFxService::class.java).apply {
                action = ACTION_SET_SLEEP_TIMER
                putExtra(EXTRA_SLEEP_MINUTES, minutes)
            }
            safeStartForegroundService(context, intent)
        }

        fun notifySessionOpened(context: Context, sessionId: Int, packageName: String) {
            if ((sessionId <= 0) || (packageName == context.packageName)) return
            val manager = dspManager
            if (manager != null) {
                manager.registerAppSession(sessionId, packageName)
                return
            }
            if (pendingAppSessions.size < MAX_PENDING_SESSIONS) {
                pendingAppSessions[sessionId] = packageName.ifBlank { "unknown" }
            }
            val intent = Intent(context, OmniFxService::class.java).apply {
                action = ACTION_ATTACH_SESSION
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_PACKAGE_NAME, packageName)
            }
            safeStartForegroundService(context, intent)
        }

        fun notifySessionClosed(context: Context, sessionId: Int) {
            if (sessionId <= 0) return
            pendingAppSessions.remove(sessionId)
            val manager = dspManager
            if (manager != null) {
                manager.unregisterAppSession(sessionId)
                return
            }
            // Do not wake up or start a foreground service from background just to detach an unattached session.
            if (activeService == null) return
            val intent = Intent(context, OmniFxService::class.java).apply {
                action = ACTION_DETACH_SESSION
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            safeStartForegroundService(context, intent)
        }

        fun releaseHeavyCaches(critical: Boolean) {
            val svc = activeService ?: return
            if (!_captureActiveFlow.value) {
                runCatching { svc.localLiveAiSeparator?.reset(deactivate = true) }
            }
            if (critical) {
                runCatching { svc.localStudioPlayer?.releaseStemsIfIdle() }
            }
        }

        fun stopAndExit(context: Context) {
            val appCtx = context.applicationContext ?: context
            flushPendingSave(appCtx)
            CrashWatchdog.clearSessionMarker(appCtx)
            runCatching { dspManager?.stopSystemCapture() }
            runCatching { activeService?.localStudioPlayer?.stop() }
            _captureActiveFlow.value = false
            _sleepRemainingSecondsFlow.value = 0
            runCatching {
                val nm = ContextCompat.getSystemService(appCtx, NotificationManager::class.java)
                nm?.cancel(NOTIFICATION_ID)
            }
            runCatching {
                appCtx.stopService(Intent(appCtx, OmniFxService::class.java))
            }.onFailure { error ->
                Log.w(TAG, "Unable to stop service cleanly: ${error.message}")
            }
        }
    }
}
