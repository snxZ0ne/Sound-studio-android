package com.soundstudio.android.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import com.soundstudio.android.model.DspParams

/**
 * Hardware/System AudioEffect chain attached to Spotify's audio session ID (or global mix = 0).
 * Works reliably on Spotify streaming in the background without DRM capture issues.
 */
object SystemAudioEffects {
    private var attachedSessionId: Int = -1
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null
    private var loudness: LoudnessEnhancer? = null

    var activeSessionLabel: String = "Global Mix (All Apps)"
        private set

    var lastParams: DspParams = DspParams()
        private set

    fun attach(sessionId: Int, label: String = if (sessionId == 0) "Global Mix (All Apps)" else "Spotify Session #$sessionId") {
        if (attachedSessionId == sessionId && equalizer != null) {
            apply(lastParams)
            return
        }
        release()
        attachedSessionId = sessionId
        activeSessionLabel = label

        try {
            equalizer = Equalizer(100, sessionId).apply { enabled = lastParams.enabled }
        } catch (_: Throwable) { equalizer = null }

        try {
            bassBoost = BassBoost(100, sessionId).apply { enabled = lastParams.enabled }
        } catch (_: Throwable) { bassBoost = null }

        try {
            virtualizer = Virtualizer(100, sessionId).apply { enabled = lastParams.enabled }
        } catch (_: Throwable) { virtualizer = null }

        try {
            presetReverb = PresetReverb(100, sessionId).apply { enabled = lastParams.enabled && lastParams.reverbPreset > 0 }
        } catch (_: Throwable) { presetReverb = null }

        try {
            loudness = LoudnessEnhancer(sessionId).apply { enabled = lastParams.enabled }
        } catch (_: Throwable) { loudness = null }

        apply(lastParams)
    }

    fun apply(params: DspParams) {
        lastParams = params
        if (equalizer == null && bassBoost == null && virtualizer == null) {
            return
        }
        try {
            equalizer?.let { eq ->
                eq.enabled = params.enabled
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0].toFloat()
                val maxLevel = range[1].toFloat()
                val midLevel = (minLevel + maxLevel) * 0.5f
                val halfSpan = (maxLevel - minLevel) * 0.5f
                for (i in 0 until bands) {
                    val norm = params.eqBands.getOrElse(i) { 0f }.coerceIn(-1f, 1f)
                    val target = (midLevel + norm * halfSpan).toInt().toShort()
                    eq.setBandLevel(i.toShort(), target)
                }
            }
        } catch (_: Throwable) {}

        try {
            bassBoost?.let { bb ->
                bb.enabled = params.enabled && params.bassBoost > 0.01f
                if (bb.strengthSupported) {
                    bb.setStrength((params.bassBoost.coerceIn(0f, 1f) * 1000f).toInt().toShort())
                }
            }
        } catch (_: Throwable) {}

        try {
            virtualizer?.let { v ->
                v.enabled = params.enabled && params.virtualizer3D > 0.01f
                if (v.strengthSupported) {
                    v.setStrength((params.virtualizer3D.coerceIn(0f, 1f) * 1000f).toInt().toShort())
                }
            }
        } catch (_: Throwable) {}

        try {
            presetReverb?.let { rev ->
                val p = params.reverbPreset.coerceIn(0, 6)
                rev.enabled = params.enabled && p > 0
                rev.preset = p.toShort()
            }
        } catch (_: Throwable) {}

        try {
            loudness?.let { l ->
                val boost = if (params.nightMode) maxOf(params.loudnessGainMb, 500f) else params.loudnessGainMb
                l.enabled = params.enabled && boost > 5f
                l.setTargetGain(boost.coerceIn(0f, 1200f).toInt())
            }
        } catch (_: Throwable) {}
    }

    fun getBandLabels(): List<String> {
        return try {
            val eq = equalizer ?: return listOf("60Hz", "230", "910", "3.6K", "14K")
            (0 until eq.numberOfBands.toInt()).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                if (hz >= 1000) "${hz / 1000}K" else "${hz}Hz"
            }
        } catch (_: Throwable) {
            listOf("60Hz", "230", "910", "3.6K", "14K")
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        try { virtualizer?.release() } catch (_: Throwable) {}
        try { presetReverb?.release() } catch (_: Throwable) {}
        try { loudness?.release() } catch (_: Throwable) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        presetReverb = null
        loudness = null
        attachedSessionId = -1
    }
}
