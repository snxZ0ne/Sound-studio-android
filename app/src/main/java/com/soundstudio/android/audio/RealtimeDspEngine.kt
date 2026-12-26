package com.soundstudio.android.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.soundstudio.android.model.DspParams
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time pure Kotlin stereo DSP engine powering:
 *  - Ping-Pong Stereo Echo / Delay (60–1200 ms)
 *  - 8D Spatial Orbiting Audio (Equal-Power + Haas ITD + Front/Back Head Shadow)
 *  - Air / Harmonic Exciter (>3.2 kHz sparkle)
 *  - Karaoke Vocal Cut (mid suppression >175 Hz)
 *  - Sub-Bass Mono Maker (<120 Hz)
 *  - XBass Low-Shelf Boost + Soft-Clip Limiter
 *  - Built-in Test Beat Groove OR Local Audio File (MP3/WAV/M4A/FLAC)
 */
class RealtimeDspEngine {
    @Volatile var params: DspParams = DspParams()
    @Volatile var isPlaying: Boolean = false
        private set
    @Volatile var orbitAngleRad: Float = 0f
        private set
    @Volatile var peakLevel: Float = 0f
        private set
    @Volatile var currentSourceName: String = "Idle"
        private set

    private var workerThread: Thread? = null
    private var stopFlag = false

    fun startTestBeat() {
        stop()
        stopFlag = false
        isPlaying = true
        currentSourceName = "Test Beat Groove"
        workerThread = Thread({
            runLoop(sampleRate = 44100, context = null, uri = null)
        }, "SoundStudio-DemoBeat").also { it.start() }
    }

    fun startLocalFile(context: Context, uri: Uri, displayName: String) {
        stop()
        stopFlag = false
        isPlaying = true
        currentSourceName = displayName
        workerThread = Thread({
            runLoop(sampleRate = 44100, context = context.applicationContext, uri = uri)
        }, "SoundStudio-LocalPlayer").also { it.start() }
    }

    fun stop() {
        stopFlag = true
        isPlaying = false
        try {
            workerThread?.join(350)
        } catch (_: InterruptedException) {}
        workerThread = null
        currentSourceName = "Idle"
        peakLevel = 0f
    }

    private fun fastTanh(x: Float): Float {
        val c = x.coerceIn(-4f, 4f)
        val x2 = c * c
        return c * (27f + x2) / (27f + 9f * x2)
    }

    private fun runLoop(sampleRate: Int, context: Context?, uri: Uri?) {
        var sr = sampleRate
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var fileChannels = 2

        if (context != null && uri != null) {
            try {
                val ex = MediaExtractor()
                ex.setDataSource(context, uri, null)
                var trackIdx = -1
                for (i in 0 until ex.trackCount) {
                    val fmt = ex.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        trackIdx = i
                        break
                    }
                }
                if (trackIdx >= 0) {
                    ex.selectTrack(trackIdx)
                    val fmt = ex.getTrackFormat(trackIdx)
                    val mime = fmt.getString(MediaFormat.KEY_MIME)!!
                    sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    fileChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val mc = MediaCodec.createDecoderByType(mime)
                    mc.configure(fmt, null, null, 0)
                    mc.start()
                    extractor = ex
                    codec = mc
                } else {
                    ex.release()
                }
            } catch (_: Throwable) {
                extractor?.release(); extractor = null
                codec?.release(); codec = null
            }
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        // DSP State
        val maxDelay = (sr * 1.4).toInt()
        val delL = FloatArray(maxDelay)
        val delR = FloatArray(maxDelay)
        var delIdx = 0
        var echoLpL = 0f
        var echoLpR = 0f

        val itdBufL = FloatArray(128)
        val itdBufR = FloatArray(128)
        var itdIdx = 0
        var eightDPhase = 0.0
        var headLpL = 0f
        var headLpR = 0f

        var bassLpL = 0f
        var bassLpR = 0f
        var monoBassLpL = 0f
        var monoBassLpR = 0f
        var vocalLp = 0f
        var exciterLpL = 0f
        var exciterLpR = 0f
        var nightLpL = 0f
        var nightLpR = 0f

        // Demo Synth state
        var sampleCounter = 0L
        var kickPhase = 0.0; var kickEnv = 0f
        var snareEnv = 0f; var hatEnv = 0f
        var bassPhase = 0.0; var bassEnv = 0f
        var cP1 = 0.0; var cP2 = 0.0; var cP3 = 0.0; var chordEnv = 0f
        var seed = 0x12345678

        val coeffBassShelf = (1.0 - exp(-2.0 * PI * 95.0 / sr)).toFloat()
        val coeffMonoBass = (1.0 - exp(-2.0 * PI * 120.0 / sr)).toFloat()
        val coeffVocal = (1.0 - exp(-2.0 * PI * 175.0 / sr)).toFloat()
        val coeffExciter = (1.0 - exp(-2.0 * PI * 3200.0 / sr)).toFloat()
        val coeffNight = (1.0 - exp(-2.0 * PI * 9000.0 / sr)).toFloat()
        val coeffEchoLp = (1.0 - exp(-2.0 * PI * 4200.0 / sr)).toFloat()

        fun nextNoise(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8).toFloat() / 8388608f) - 1f
        }

        fun processSample(rawL: Float, rawR: Float, p: DspParams): Pair<Float, Float> {
            var sL = rawL
            var sR = rawR
            if (p.enabled) {
                // XBass low-shelf boost
                bassLpL += (sL - bassLpL) * coeffBassShelf
                bassLpR += (sR - bassLpR) * coeffBassShelf
                val bassGain = p.bassBoost * 1.45f
                sL += bassLpL * bassGain
                sR += bassLpR * bassGain

                // Air Exciter
                if (p.exciterAmount > 0.01f) {
                    exciterLpL += (sL - exciterLpL) * coeffExciter
                    exciterLpR += (sR - exciterLpR) * coeffExciter
                    sL += fastTanh((sL - exciterLpL) * 2.4f) * p.exciterAmount * 0.42f
                    sR += fastTanh((sR - exciterLpR) * 2.4f) * p.exciterAmount * 0.42f
                }

                // Karaoke Vocal Cut (>175 Hz mid cancellation)
                if (p.vocalCutAmount > 0.01f) {
                    val mid = 0.5f * (sL + sR)
                    val side = 0.5f * (sL - sR)
                    vocalLp += (mid - vocalLp) * coeffVocal
                    val newMid = vocalLp + (mid - vocalLp) * (1f - p.vocalCutAmount * 0.94f)
                    val sb = 1f + p.vocalCutAmount * 0.25f
                    sL = newMid + side * sb
                    sR = newMid - side * sb
                }

                // Ping-Pong Stereo Echo / Delay
                val dSamples = (p.echoTimeMs.coerceIn(60f, 1200f) / 1000f * sr).coerceIn(100f, (maxDelay - 4).toFloat())
                var rPos = delIdx - dSamples
                if (rPos < 0f) rPos += maxDelay
                val i0 = rPos.toInt() % maxDelay
                val i1 = (i0 + 1) % maxDelay
                val frac = rPos - floor(rPos)
                val dL = delL[i0] * (1f - frac) + delL[i1] * frac
                val dR = delR[i0] * (1f - frac) + delR[i1] * frac
                echoLpL += (dL - echoLpL) * coeffEchoLp
                echoLpR += (dR - echoLpR) * coeffEchoLp
                val fb = p.echoFeedback.coerceIn(0f, 0.88f)
                if (p.echoPingPong) {
                    val m = 0.5f * (sL + sR)
                    delL[delIdx] = (m + echoLpR * fb).coerceIn(-2f, 2f)
                    delR[delIdx] = (echoLpL * fb).coerceIn(-2f, 2f)
                } else {
                    delL[delIdx] = (sL + echoLpL * fb).coerceIn(-2f, 2f)
                    delR[delIdx] = (sR + echoLpR * fb).coerceIn(-2f, 2f)
                }
                delIdx++; if (delIdx >= maxDelay) delIdx = 0
                if (p.echoEnabled && p.echoMix > 0.005f) {
                    sL = sL * (1f - p.echoMix * 0.3f) + echoLpL * p.echoMix
                    sR = sR * (1f - p.echoMix * 0.3f) + echoLpR * p.echoMix
                }

                // Stereo Widener (via virtualizer3D slider in Studio Mode)
                val width = 0.9f + p.virtualizer3D * 0.9f
                val mid = 0.5f * (sL + sR)
                val side = 0.5f * (sL - sR) * width
                sL = mid + side
                sR = mid - side

                // Sub-Bass Mono Maker (<120 Hz)
                if (p.monoBass) {
                    monoBassLpL += (sL - monoBassLpL) * coeffMonoBass
                    monoBassLpR += (sR - monoBassLpR) * coeffMonoBass
                    val lowM = 0.5f * (monoBassLpL + monoBassLpR)
                    sL = lowM + (sL - monoBassLpL)
                    sR = lowM + (sR - monoBassLpR)
                }

                // 8D Spatial Orbiting Engine (Equal-Power + Haas ITD + Front/Back Head Shadow)
                if (p.eightDEnabled && p.eightDDepth > 0.01f) {
                    val spd = p.eightDSpeedHz.coerceIn(0.05f, 0.5f).toDouble()
                    eightDPhase += 2.0 * PI * spd / sr
                    if (eightDPhase >= 2.0 * PI) eightDPhase -= 2.0 * PI

                    val depth = p.eightDDepth.coerceIn(0f, 1f)
                    val angle: Double
                    val pan: Float
                    val frontness: Float
                    when (p.eightDPattern) {
                        1 -> {
                            angle = -eightDPhase
                            pan = sin(angle).toFloat() * depth
                            frontness = (0.5 * (cos(angle) + 1.0)).toFloat()
                        }
                        2 -> {
                            pan = sin(eightDPhase).toFloat() * depth
                            angle = pan * (PI * 0.5)
                            frontness = 0.72f + 0.28f * cos(eightDPhase * 2.0).toFloat()
                        }
                        else -> {
                            angle = eightDPhase
                            pan = sin(angle).toFloat() * depth
                            frontness = (0.5 * (cos(angle) + 1.0)).toFloat()
                        }
                    }
                    orbitAngleRad = angle.toFloat()

                    itdBufL[itdIdx] = sL
                    itdBufR[itdIdx] = sR
                    val maxItd = min(40f, 0.00055f * sr)
                    val dlPos = ((itdIdx - max(0f, pan) * maxItd) + 128f) % 128f
                    val drPos = ((itdIdx - max(0f, -pan) * maxItd) + 128f) % 128f
                    val l0 = dlPos.toInt() and 127; val lf = dlPos - floor(dlPos)
                    val r0 = drPos.toInt() and 127; val rf = drPos - floor(drPos)
                    val dItdL = itdBufL[l0] * (1f - lf) + itdBufL[(l0 + 1) and 127] * lf
                    val dItdR = itdBufR[r0] * (1f - rf) + itdBufR[(r0 + 1) and 127] * rf
                    itdIdx = (itdIdx + 1) and 127

                    val backFactor = (1f - frontness) * p.eightDHeadShadow.coerceIn(0f, 1f) * depth
                    val cutoff = 18000.0 * Math.pow(0.115, backFactor.toDouble())
                    val hc = (1.0 - exp(-2.0 * PI * min(cutoff, sr * 0.44) / sr)).toFloat()
                    headLpL += (dItdL - headLpL) * hc
                    headLpR += (dItdR - headLpR) * hc

                    val rearGain = 1f - backFactor * 0.22f
                    val panA = (pan + 1f) * (PI.toFloat() * 0.25f)
                    val gL = cos(panA) * 1.24f
                    val gR = sin(panA) * 1.24f
                    val mm = 0.5f * (headLpL + headLpR)
                    val oL = (headLpL * 0.42f + mm * 0.58f) * gL * rearGain
                    val oR = (headLpR * 0.42f + mm * 0.58f) * gR * rearGain
                    sL = sL * (1f - depth) + oL * depth
                    sR = sR * (1f - depth) + oR * depth
                }

                // Night Mode gentle top-end softening
                if (p.nightMode) {
                    nightLpL += (sL - nightLpL) * coeffNight
                    nightLpR += (sR - nightLpR) * coeffNight
                    sL = (sL * 0.55f + nightLpL * 0.45f) * 0.92f
                    sR = (sR * 0.55f + nightLpR * 0.45f) * 0.92f
                }
            }

            sL = fastTanh(sL * p.masterGain) * 0.96f
            sR = fastTanh(sR * p.masterGain) * 0.96f
            return Pair(sL, sR)
        }

        track.play()
        try {
            if (codec != null && extractor != null) {
                val info = MediaCodec.BufferInfo()
                var eos = false
                while (!stopFlag && isPlaying) {
                    if (!eos) {
                        val inIdx = codec.dequeueInputBuffer(8000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val sz = extractor.readSampleData(buf, 0)
                            if (sz < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 8000)
                    if (outIdx >= 0) {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        val bytes = ByteArray(info.size)
                        buf.position(info.offset)
                        buf.get(bytes, 0, info.size)
                        codec.releaseOutputBuffer(outIdx, false)

                        val frames = info.size / (2 * fileChannels)
                        val outShort = ShortArray(frames * 2)
                        val p = params
                        var blkPeak = 0f
                        for (i in 0 until frames) {
                            val base = i * 2 * fileChannels
                            val rawL = ((bytes[base].toInt() and 0xFF) or (bytes[base + 1].toInt() shl 8)).toShort() / 32768f
                            val rawR = if (fileChannels >= 2) {
                                ((bytes[base + 2].toInt() and 0xFF) or (bytes[base + 3].toInt() shl 8)).toShort() / 32768f
                            } else rawL
                            val (oL, oR) = processSample(rawL, rawR, p)
                            val pk = max(abs(oL), abs(oR))
                            if (pk > blkPeak) blkPeak = pk
                            outShort[i * 2] = (oL * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                            outShort[i * 2 + 1] = (oR * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                        }
                        peakLevel = max(blkPeak, peakLevel * 0.85f)
                        track.write(outShort, 0, outShort.size)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            codec.flush()
                            eos = false
                        }
                    }
                }
            } else {
                // Built-in Test Beat Groove Generator
                val block = 512
                val outShort = ShortArray(block * 2)
                val samplesPerStep = ((60.0 / 112.0 / 4.0) * sr).toLong().coerceAtLeast(1)
                while (!stopFlag && isPlaying) {
                    val p = params
                    var blkPeak = 0f
                    for (i in 0 until block) {
                        val stepPos = sampleCounter % samplesPerStep
                        val step = ((sampleCounter / samplesPerStep) % 16).toInt()
                        if (stepPos == 0L) {
                            if (step == 0 || step == 6 || step == 8 || step == 14) { kickEnv = 1f; kickPhase = 0.0 }
                            if (step == 4 || step == 12) snareEnv = 0.82f
                            if (step % 2 == 0 || step == 15) hatEnv = if (step % 4 == 2) 0.5f else 0.24f
                            if (step == 0 || step == 3 || step == 8 || step == 11) bassEnv = 0.88f
                            if (step == 0 || step == 8) chordEnv = 0.62f
                        }
                        val kFreq = 46.0 + 115.0 * (kickEnv * kickEnv)
                        kickPhase += 2.0 * PI * kFreq / sr
                        val kick = sin(kickPhase).toFloat() * kickEnv * 0.68f
                        kickEnv *= exp(-14.0 / sr).toFloat()

                        val snare = nextNoise() * snareEnv * 0.24f
                        snareEnv *= exp(-26.0 / sr).toFloat()

                        val hat = nextNoise() * hatEnv * 0.08f
                        hatEnv *= exp(-75.0 / sr).toFloat()

                        val bNotes = doubleArrayOf(55.0, 55.0, 43.65, 49.0)
                        val bFreq = bNotes[(step / 4) % 4]
                        bassPhase += 2.0 * PI * bFreq / sr
                        val bass = (sin(bassPhase) + 0.35 * sin(bassPhase * 2.0)).toFloat() * bassEnv * 0.28f
                        bassEnv *= exp(-5.0 / sr).toFloat()

                        val f1 = if (step < 8) 220.0 else 174.61
                        val f2 = if (step < 8) 261.63 else 220.0
                        val f3 = if (step < 8) 329.63 else 261.63
                        cP1 += 2.0 * PI * f1 / sr; cP2 += 2.0 * PI * f2 / sr; cP3 += 2.0 * PI * f3 / sr
                        val chL = (sin(cP1) * 0.5 + sin(cP2) * 0.35).toFloat() * chordEnv * 0.16f
                        val chR = (sin(cP2) * 0.35 + sin(cP3) * 0.5).toFloat() * chordEnv * 0.16f
                        chordEnv *= exp(-3.8 / sr).toFloat()

                        val mono = kick + snare + hat + bass
                        val (oL, oR) = processSample(mono + chL, mono + chR, p)
                        val pk = max(abs(oL), abs(oR))
                        if (pk > blkPeak) blkPeak = pk
                        outShort[i * 2] = (oL * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                        outShort[i * 2 + 1] = (oR * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                        sampleCounter++
                    }
                    peakLevel = max(blkPeak, peakLevel * 0.85f)
                    track.write(outShort, 0, outShort.size)
                }
            }
        } finally {
            try { track.stop(); track.release() } catch (_: Throwable) {}
            try { codec?.stop(); codec?.release() } catch (_: Throwable) {}
            try { extractor?.release() } catch (_: Throwable) {}
        }
    }
}
