package com.soundstudio.android.audio

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import com.soundstudio.android.model.BtSpeakerInfo

object BluetoothHelper {
    private val boatKeywords = listOf(
        "boat", "stone", "rockerz", "airdopes", "partypal", "aavante", "immortal", "nirvana", "blitz"
    )
    private val audioKeywords = listOf(
        "speaker", "audio", "headphone", "earbud", "buds", "pod", "soundbar", "bar", "jbl", "sony", "bose", "marshall", "tws"
    )

    @SuppressLint("MissingPermission")
    fun getPairedSpeakers(context: Context): List<BtSpeakerInfo> {
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()
            adapter.bondedDevices.orEmpty().map { dev ->
                val name = dev.name ?: "Bluetooth Device"
                val lower = name.lowercase()
                val isBoat = boatKeywords.any { lower.contains(it) }
                val isAudio = isBoat || audioKeywords.any { lower.contains(it) }
                BtSpeakerInfo(name = name, address = dev.address ?: "", isBoat = isBoat, isAudio = isAudio)
            }.sortedWith(compareByDescending<BtSpeakerInfo> { it.isBoat }.thenByDescending { it.isAudio }.thenBy { it.name })
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun getMediaVolume(context: Context): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.7f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
    }

    fun setMediaVolume(context: Context, normalized: Float) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (normalized.coerceIn(0f, 1f) * max).toInt()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    fun sendMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun openBluetoothSettings(context: Context) {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun needsBluetoothPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
