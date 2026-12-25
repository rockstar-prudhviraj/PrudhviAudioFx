package com.omninewaudiofx.app.dsp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.util.Log
import com.omninewaudiofx.app.service.OmniFxService

class ExternalSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "unknown"
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
        Log.d(TAG, "Broadcast $action pkg=$pkg session=$sessionId")

        // Never hook our own AudioTrack session or invalid session IDs.
        if ((sessionId <= 0) || (pkg == context.packageName)) return

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                OmniFxService.notifySessionOpened(
                    context = context.applicationContext,
                    sessionId = sessionId,
                    packageName = pkg,
                )
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                OmniFxService.notifySessionClosed(
                    context = context.applicationContext,
                    sessionId = sessionId,
                )
            }
        }
    }

    companion object {
        private const val TAG = "prudhviaudiofx"
    }
}
