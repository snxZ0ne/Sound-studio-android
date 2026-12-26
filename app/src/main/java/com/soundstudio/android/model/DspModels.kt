package com.soundstudio.android.model

data class DspParams(
    val enabled: Boolean = true,
    // System Audio / Spotify (AudioEffect API)
    val bassBoost: Float = 0.55f,          // 0..1 -> 0..1000 strength
    val virtualizer3D: Float = 0.65f,      // 0..1 -> 0..1000 strength
    val loudnessGainMb: Float = 350f,      // 0..1200 mB
    val reverbPreset: Int = 3,             // 0=None, 1=SmallRoom, 2=MedRoom, 3=LargeRoom, 4=MedHall, 5=LargeHall, 6=Plate
    val eqBands: List<Float> = listOf(0.45f, 0.25f, -0.1f, 0.2f, 0.4f), // -1..+1 (5 bands)

    // Full Custom DSP (Test Beat & Local Song Studio Mode)
    val echoEnabled: Boolean = true,
    val echoTimeMs: Float = 280f,          // 60..1200 ms
    val echoFeedback: Float = 0.40f,       // 0..0.88
    val echoMix: Float = 0.26f,            // 0..1
    val echoPingPong: Boolean = true,

    val eightDEnabled: Boolean = false,
    val eightDSpeedHz: Float = 0.14f,      // 0.05..0.50 Hz
    val eightDDepth: Float = 0.90f,        // 0..1
    val eightDHeadShadow: Float = 0.68f,   // 0..1
    val eightDPattern: Int = 0,            // 0=CW, 1=CCW, 2=Pendulum

    val exciterAmount: Float = 0.30f,      // 0..1
    val vocalCutAmount: Float = 0.0f,      // 0..1
    val nightMode: Boolean = false,
    val monoBass: Boolean = true,
    val masterGain: Float = 1.0f           // 0.2..1.8
)

data class DspPreset(
    val id: String,
    val name: String,
    val accentHex: Long,
    val params: DspParams
) {
    companion object {
        val builtIn = listOf(
            DspPreset(
                id = "liquid_lime",
                name = "Liquid Lime",
                accentHex = 0xFFA3FF1F,
                params = DspParams(
                    bassBoost = 0.68f, virtualizer3D = 0.72f, loudnessGainMb = 420f, reverbPreset = 3,
                    eqBands = listOf(0.55f, 0.3f, -0.1f, 0.35f, 0.55f),
                    echoEnabled = true, echoTimeMs = 220f, echoFeedback = 0.30f, echoMix = 0.20f,
                    exciterAmount = 0.45f, monoBass = true
                )
            ),
            DspPreset(
                id = "boat_bass",
                name = "Bass Extreme",
                accentHex = 0xFF3DF5C7,
                params = DspParams(
                    bassBoost = 0.95f, virtualizer3D = 0.65f, loudnessGainMb = 620f, reverbPreset = 2,
                    eqBands = listOf(0.88f, 0.52f, -0.18f, 0.22f, 0.45f),
                    echoEnabled = true, echoTimeMs = 150f, echoFeedback = 0.24f, echoMix = 0.14f,
                    exciterAmount = 0.32f, monoBass = true
                )
            ),
            DspPreset(
                id = "concert_echo",
                name = "Concert Echo",
                accentHex = 0xFF4CE0FF,
                params = DspParams(
                    bassBoost = 0.50f, virtualizer3D = 0.85f, loudnessGainMb = 300f, reverbPreset = 5,
                    eqBands = listOf(0.38f, 0.18f, -0.12f, 0.30f, 0.50f),
                    echoEnabled = true, echoTimeMs = 420f, echoFeedback = 0.54f, echoMix = 0.40f,
                    echoPingPong = true, exciterAmount = 0.28f
                )
            ),
            DspPreset(
                id = "eight_d_orbit",
                name = "8D Audio Orbit",
                accentHex = 0xFFEC4899,
                params = DspParams(
                    bassBoost = 0.62f, virtualizer3D = 0.95f, loudnessGainMb = 350f, reverbPreset = 4,
                    eqBands = listOf(0.48f, 0.22f, -0.1f, 0.32f, 0.55f),
                    echoEnabled = true, echoTimeMs = 310f, echoFeedback = 0.38f, echoMix = 0.24f,
                    eightDEnabled = true, eightDSpeedHz = 0.14f, eightDDepth = 0.92f, eightDHeadShadow = 0.72f
                )
            ),
            DspPreset(
                id = "karaoke",
                name = "Karaoke Mode",
                accentHex = 0xFF34F5C5,
                params = DspParams(
                    bassBoost = 0.55f, virtualizer3D = 0.75f, loudnessGainMb = 380f, reverbPreset = 4,
                    eqBands = listOf(0.40f, 0.15f, -0.35f, 0.20f, 0.35f),
                    echoEnabled = true, echoTimeMs = 300f, echoFeedback = 0.36f, echoMix = 0.24f,
                    vocalCutAmount = 0.92f
                )
            ),
            DspPreset(
                id = "night_mode",
                name = "Night Vibe",
                accentHex = 0xFFB87AFF,
                params = DspParams(
                    bassBoost = 0.65f, virtualizer3D = 0.55f, loudnessGainMb = 260f, reverbPreset = 5,
                    eqBands = listOf(0.50f, 0.28f, 0.05f, -0.25f, -0.45f),
                    echoEnabled = true, echoTimeMs = 540f, echoFeedback = 0.56f, echoMix = 0.42f,
                    nightMode = true, exciterAmount = 0.08f
                )
            ),
            DspPreset(
                id = "vocal_crystal",
                name = "Vocal Crystal",
                accentHex = 0xFFFFB833,
                params = DspParams(
                    bassBoost = 0.25f, virtualizer3D = 0.50f, loudnessGainMb = 320f, reverbPreset = 1,
                    eqBands = listOf(0.05f, -0.05f, 0.42f, 0.62f, 0.40f),
                    echoEnabled = false, echoMix = 0.0f, exciterAmount = 0.42f
                )
            ),
            DspPreset(
                id = "flat",
                name = "Flat / Pure",
                accentHex = 0xFF94A3B8,
                params = DspParams(
                    bassBoost = 0f, virtualizer3D = 0f, loudnessGainMb = 0f, reverbPreset = 0,
                    eqBands = listOf(0f, 0f, 0f, 0f, 0f),
                    echoEnabled = false, echoMix = 0f, eightDEnabled = false,
                    exciterAmount = 0f, vocalCutAmount = 0f, nightMode = false, monoBass = false
                )
            )
        )
    }
}

data class BtSpeakerInfo(
    val name: String,
    val address: String,
    val isBoat: Boolean,
    val isAudio: Boolean
)

enum class ReverbOption(val preset: Int, val label: String) {
    NONE(0, "Off"),
    SMALL(1, "Room"),
    MEDIUM(2, "Club"),
    LARGE(3, "Studio"),
    HALL(4, "Hall"),
    ARENA(5, "Arena"),
    PLATE(6, "Plate")
}
