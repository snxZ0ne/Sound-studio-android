package com.soundstudio.android.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "App"
        if (sessionId <= 0) return

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                val label = if (pkg.contains("spotify", ignoreCase = true)) {
                    "Spotify Live Session"
                } else {
                    "Audio Session (${pkg.substringAfterLast('.')})"
                }
                SystemAudioEffects.attach(sessionId, label)
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (pkg.contains("spotify", ignoreCase = true)) {
                    // Fall back smoothly to global mix
                    SystemAudioEffects.attach(0, "Global Mix (All Apps)")
                }
            }
        }
    }
}
