package com.prudhviaudiofx.app.dsp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.util.Log
import com.prudhviaudiofx.app.service.OmniFxService

class ExternalSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if ((context == null) || (intent == null)) return
        val action = runCatching { intent.action }.getOrNull() ?: return
        val pkg = runCatching { intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "unknown"
        val sessionId = runCatching { intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0) }
            .getOrDefault(0)

        Log.d(TAG, "Broadcast $action pkg=$pkg session=$sessionId")

        // Never hook our own AudioTrack session or invalid session IDs.
        if ((sessionId <= 0) || (pkg == context.packageName)) return

        val appContext = context.applicationContext ?: context
        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                OmniFxService.notifySessionOpened(
                    context = appContext,
                    sessionId = sessionId,
                    packageName = pkg,
                )
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                OmniFxService.notifySessionClosed(
                    context = appContext,
                    sessionId = sessionId,
                )
            }
        }
    }

    companion object {
        private const val TAG = "PrudhviAudioFx"
    }
}
