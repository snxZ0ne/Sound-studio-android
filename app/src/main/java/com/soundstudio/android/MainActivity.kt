package com.soundstudio.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.soundstudio.android.audio.BluetoothHelper
import com.soundstudio.android.audio.DspForegroundService
import com.soundstudio.android.audio.RealtimeDspEngine
import com.soundstudio.android.audio.SystemAudioEffects
import com.soundstudio.android.model.BtSpeakerInfo
import com.soundstudio.android.model.DspParams
import com.soundstudio.android.model.DspPreset
import com.soundstudio.android.model.ReverbOption
import com.soundstudio.android.ui.RotaryKnob
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Lime = Color(0xFFA3FF1F)
private val Mint = Color(0xFF3DF5C7)
private val Cyan = Color(0xFF4CE0FF)
private val Violet = Color(0xFFB87AFF)
private val Amber = Color(0xFFFFB833)
private val Coral = Color(0xFFFF4D6B)

class MainActivity : ComponentActivity() {
    private val studioEngine = RealtimeDspEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SystemAudioEffects.attach(0, "Global Mix (All Apps)")

        setContent {
            SoundStudioScreen(studioEngine = studioEngine)
        }
    }

    override fun onDestroy() {
        studioEngine.stop()
        super.onDestroy()
    }
}

@Composable
private fun SoundStudioScreen(studioEngine: RealtimeDspEngine) {
    val context = LocalContext.current

    var params by remember { mutableStateOf(DspPreset.builtIn.first().params) }
    var activePresetId by remember { mutableStateOf(DspPreset.builtIn.first().id) }
    var serviceRunning by remember { mutableStateOf(false) }
    var speakerVolume by remember { mutableFloatStateOf(BluetoothHelper.getMediaVolume(context)) }
    var pairedSpeakers by remember { mutableStateOf(BluetoothHelper.getPairedSpeakers(context)) }
    var sessionLabel by remember { mutableStateOf(SystemAudioEffects.activeSessionLabel) }
    var eqLabels by remember { mutableStateOf(SystemAudioEffects.getBandLabels()) }

    // Studio Mode live states
    var studioPlaying by remember { mutableStateOf(false) }
    var studioSource by remember { mutableStateOf("Idle") }
    var orbitAngle by remember { mutableFloatStateOf(0f) }
    var livePeak by remember { mutableFloatStateOf(0f) }

    fun updateParams(next: DspParams, presetId: String = "custom") {
        params = next
        activePresetId = presetId
        SystemAudioEffects.apply(next)
        studioEngine.params = next
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        pairedSpeakers = BluetoothHelper.getPairedSpeakers(context)
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var name = "Local Song"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) name = c.getString(idx) ?: name
            }
            studioEngine.params = params
            studioEngine.startLocalFile(context, uri, name)
            studioPlaying = true
            studioSource = name
        }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (BluetoothHelper.needsBluetoothPermission() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())

        SystemAudioEffects.apply(params)
        studioEngine.params = params
    }

    // Lightweight UI polling for orbit radar, peak meter & Spotify session status
    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            orbitAngle = studioEngine.orbitAngleRad
            livePeak = studioEngine.peakLevel
            studioPlaying = studioEngine.isPlaying
            studioSource = studioEngine.currentSourceName
            if (tick % 30 == 0) {
                sessionLabel = SystemAudioEffects.activeSessionLabel
                eqLabels = SystemAudioEffects.getBandLabels()
                speakerVolume = BluetoothHelper.getMediaVolume(context)
            }
            tick++
            delay(45L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060E09))
    ) {
        // Lightweight GPU-cheap Liquid Glass Lime ambient gradients
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Lime.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.05f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Mint.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.22f),
                    radius = size.width * 0.75f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF57D614).copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.75f, size.height * 0.92f),
                    radius = size.width * 0.85f
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Pill Bar
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("SOUND", color = Lime, fontSize = 19.sp, fontWeight = FontWeight.Black)
                            Text("STUDIO", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                            Text(
                                "ANDROID",
                                color = Color(0xFF071403),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier
                                    .background(Lime, RoundedCornerShape(99.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                        Text(
                            sessionLabel,
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Start/Stop Background DSP Service
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (serviceRunning) Coral else Lime)
                            .clickable {
                                val svc = Intent(context, DspForegroundService::class.java)
                                if (serviceRunning) {
                                    context.stopService(svc)
                                    serviceRunning = false
                                } else {
                                    ContextCompat.startForegroundService(context, svc)
                                    serviceRunning = true
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (serviceRunning) "STOP BG" else "START DSP",
                            color = if (serviceRunning) Color.White else Color(0xFF061302),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quick Mode Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    ModePill("8D", params.eightDEnabled, Mint, Modifier.weight(1f)) {
                        updateParams(params.copy(eightDEnabled = !params.eightDEnabled))
                    }
                    ModePill("Karaoke", params.vocalCutAmount > 0.5f, Cyan, Modifier.weight(1f)) {
                        updateParams(params.copy(vocalCutAmount = if (params.vocalCutAmount > 0.5f) 0f else 0.92f))
                    }
                    ModePill("Night", params.nightMode, Violet, Modifier.weight(1f)) {
                        updateParams(params.copy(nightMode = !params.nightMode))
                    }
                    ModePill(if (params.enabled) "DSP ON" else "BYPASS", params.enabled, if (params.enabled) Lime else Amber, Modifier.weight(1f)) {
                        updateParams(params.copy(enabled = !params.enabled))
                    }
                }
            }

            // Bluetooth Speaker & Spotify Transport Card
            GlassCard(title = "Bluetooth Speaker & Spotify", accent = Lime) {
                if (pairedSpeakers.isNotEmpty()) {
                    val primary = pairedSpeakers.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Lime.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .border(1.dp, Lime.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(primary.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (primary.isBoat) {
                                    Text(
                                        "boAt",
                                        color = Lime,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier
                                            .background(Lime.copy(alpha = 0.2f), RoundedCornerShape(99.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                if (pairedSpeakers.size > 1) "${pairedSpeakers.size} paired devices" else "Paired Bluetooth Speaker",
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            "BT Settings",
                            color = Lime,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { BluetoothHelper.openBluetoothSettings(context) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Text(
                        "Tap here to pair your boAt / Bluetooth speaker",
                        color = Mint,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { BluetoothHelper.openBluetoothSettings(context) }
                            .padding(10.dp)
                    )
                }

                // Media Volume
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("VOL", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = speakerVolume,
                        onValueChange = {
                            speakerVolume = it
                            BluetoothHelper.setMediaVolume(context, it)
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(thumbColor = Lime, activeTrackColor = Lime, inactiveTrackColor = Color.White.copy(alpha = 0.16f))
                    )
                    Text("${(speakerVolume * 100).roundToInt()}%", color = Lime, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                // Spotify / Global Media Keys
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionPill("⏮ Prev", Color.White.copy(alpha = 0.10f), Color.White, Modifier.weight(1f)) {
                        BluetoothHelper.sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                    }
                    ActionPill("⏯ Play / Pause", Lime, Color(0xFF071403), Modifier.weight(1.4f)) {
                        BluetoothHelper.sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }
                    ActionPill("Next ⏭", Color.White.copy(alpha = 0.10f), Color.White, Modifier.weight(1f)) {
                        BluetoothHelper.sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                    }
                }
            }

            // Presets Horizontal Strip
            GlassCard(title = "Presets", accent = Violet) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    DspPreset.builtIn.forEach { p ->
                        val active = activePresetId == p.id
                        val pCol = Color(p.accentHex)
                        Text(
                            p.name,
                            color = if (active) Color(0xFF061302) else Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) pCol else Color.White.copy(alpha = 0.08f))
                                .border(1.dp, if (active) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(99.dp))
                                .clickable { updateParams(p.params, p.id) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Spotify / Global AudioEffect Knobs
            GlassCard(title = "Spotify & System Audio DSP", accent = Lime) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("XBASS", params.bassBoost, 0f..1f, 0.55f, "${(params.bassBoost * 100).roundToInt()}%", Lime) {
                        updateParams(params.copy(bassBoost = it))
                    }
                    RotaryKnob("3D STAGE", params.virtualizer3D, 0f..1f, 0.65f, "${(params.virtualizer3D * 100).roundToInt()}%", Mint) {
                        updateParams(params.copy(virtualizer3D = it))
                    }
                    RotaryKnob("LOUDNESS", params.loudnessGainMb, 0f..1200f, 350f, "+${params.loudnessGainMb.roundToInt()}", Amber) {
                        updateParams(params.copy(loudnessGainMb = it))
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("REVERB / ECHO HALL (SPOTIFY)", color = Color.White.copy(alpha = 0.62f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReverbOption.entries.forEach { opt ->
                        val sel = params.reverbPreset == opt.preset
                        Text(
                            opt.label,
                            color = if (sel) Color(0xFF061302) else Color.White.copy(alpha = 0.82f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (sel) Cyan else Color.White.copy(alpha = 0.08f))
                                .clickable { updateParams(params.copy(reverbPreset = opt.preset)) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                // 5-Band EQ
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    eqLabels.take(5).forEachIndexed { idx, label ->
                        val bandVal = params.eqBands.getOrElse(idx) { 0f }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "${if (bandVal >= 0) "+" else ""}${(bandVal * 12).roundToInt()}",
                                color = if (bandVal == 0f) Color.White.copy(alpha = 0.5f) else Lime,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Slider(
                                value = bandVal,
                                onValueChange = { v ->
                                    val copy = params.eqBands.toMutableList()
                                    while (copy.size <= idx) copy.add(0f)
                                    copy[idx] = v
                                    updateParams(params.copy(eqBands = copy))
                                },
                                valueRange = -1f..1f,
                                colors = SliderDefaults.colors(thumbColor = Lime, activeTrackColor = Lime, inactiveTrackColor = Color.White.copy(alpha = 0.14f))
                            )
                            Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Full Studio Engine (Local Song / Test Beat — True Ping-Pong Echo, 8D Orbit, Exciter, Karaoke!)
            GlassCard(title = "Full 8D & Echo Studio (Local / Test Beat)", accent = Mint) {
                Text(
                    "Spotify blocks raw PCM capture on Android, so full custom Ping-Pong Echo, 8D Orbit, Exciter & Karaoke run on local MP3/WAV files or the Test Beat below.",
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 10.sp
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionPill(
                        if (studioPlaying && studioSource == "Test Beat Groove") "⏹ Stop Beat" else "▶ Test Beat",
                        if (studioPlaying && studioSource == "Test Beat Groove") Coral else Lime,
                        if (studioPlaying && studioSource == "Test Beat Groove") Color.White else Color(0xFF061302),
                        Modifier.weight(1f)
                    ) {
                        if (studioPlaying && studioSource == "Test Beat Groove") {
                            studioEngine.stop()
                            studioPlaying = false
                        } else {
                            studioEngine.params = params
                            studioEngine.startTestBeat()
                            studioPlaying = true
                        }
                    }
                    ActionPill("📂 Pick Song", Color.White.copy(alpha = 0.12f), Color.White, Modifier.weight(1f)) {
                        filePicker.launch(arrayOf("audio/*"))
                    }
                    if (studioPlaying) {
                        ActionPill("⏹", Coral.copy(alpha = 0.85f), Color.White, Modifier.width(46.dp)) {
                            studioEngine.stop()
                            studioPlaying = false
                        }
                    }
                }

                // Live Peak bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(livePeak.coerceIn(0.02f, 1f))
                            .height(6.dp)
                            .background(Brush.horizontalGradient(listOf(Lime, Mint, Cyan)))
                    )
                }

                // 8D Orbit Radar + Knobs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OrbitRadar(angleRad = orbitAngle, enabled = params.eightDEnabled, depth = params.eightDDepth)
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RotaryKnob("8D SPD", params.eightDSpeedHz, 0.05f..0.5f, 0.14f, String.format("%.2fHz", params.eightDSpeedHz), Lime, 54.dp) {
                            updateParams(params.copy(eightDSpeedHz = it, eightDEnabled = true))
                        }
                        RotaryKnob("DEPTH", params.eightDDepth, 0f..1f, 0.90f, "${(params.eightDDepth * 100).roundToInt()}%", Mint, 54.dp) {
                            updateParams(params.copy(eightDDepth = it, eightDEnabled = true))
                        }
                    }
                }

                // Echo, Exciter & Karaoke Knobs
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("ECHO MS", params.echoTimeMs, 60f..1200f, 280f, "${params.echoTimeMs.roundToInt()}", Cyan, 52.dp) {
                        updateParams(params.copy(echoTimeMs = it, echoEnabled = true))
                    }
                    RotaryKnob("FEEDBACK", params.echoFeedback, 0f..0.88f, 0.40f, "${(params.echoFeedback * 100).roundToInt()}%", Cyan, 52.dp) {
                        updateParams(params.copy(echoFeedback = it, echoEnabled = true))
                    }
                    RotaryKnob("ECHO MIX", params.echoMix, 0f..1f, 0.26f, "${(params.echoMix * 100).roundToInt()}%", Lime, 52.dp) {
                        updateParams(params.copy(echoMix = it, echoEnabled = it > 0.01f))
                    }
                    RotaryKnob("EXCITER", params.exciterAmount, 0f..1f, 0.30f, "${(params.exciterAmount * 100).roundToInt()}%", Amber, 52.dp) {
                        updateParams(params.copy(exciterAmount = it))
                    }
                }

                // Vocal Cut + Ping-Pong & Mono Bass switches
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Karaoke Vocal Cut", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = params.vocalCutAmount,
                        onValueChange = { updateParams(params.copy(vocalCutAmount = it)) },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan, inactiveTrackColor = Color.White.copy(alpha = 0.14f))
                    )
                    Text("${(params.vocalCutAmount * 100).roundToInt()}%", color = Cyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = params.echoPingPong,
                            onCheckedChange = { updateParams(params.copy(echoPingPong = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF061302), checkedTrackColor = Lime)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Ping-Pong L⇄R", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = params.monoBass,
                            onCheckedChange = { updateParams(params.copy(monoBass = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF061302), checkedTrackColor = Mint)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Mono Bass", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OrbitRadar(angleRad: Float, enabled: Boolean, depth: Float) {
    Canvas(
        modifier = Modifier
            .size(92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, if (enabled) Lime.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.36f
        drawCircle(
            color = Lime.copy(alpha = if (enabled) 0.45f else 0.16f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        )
        drawCircle(color = Color.White.copy(alpha = 0.22f), radius = 10.dp.toPx(), center = Offset(cx, cy))
        val d = if (enabled) depth.coerceAtLeast(0.25f) else 0f
        val dx = cx + sin(angleRad) * r * d
        val dy = cy - cos(angleRad) * r * d
        if (enabled) {
            drawLine(Lime.copy(alpha = 0.45f), Offset(cx, cy), Offset(dx, dy), strokeWidth = 1.4.dp.toPx())
            drawCircle(Lime.copy(alpha = 0.28f), radius = 9.dp.toPx(), center = Offset(dx, dy))
        }
        drawCircle(if (enabled) Lime else Color.Gray, radius = 4.5.dp.toPx(), center = Offset(dx, dy))
    }
}

@Composable
private fun GlassCard(
    title: String? = null,
    accent: Color = Lime,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.04f))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.36f), Lime.copy(alpha = 0.16f), Color.White.copy(alpha = 0.08f))
                ),
                RoundedCornerShape(22.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(modifier = Modifier.size(8.dp).background(accent, CircleShape))
                Text(
                    title.uppercase(),
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                )
            }
        }
        content()
    }
}

@Composable
private fun ModePill(label: String, active: Boolean, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) tint else Color.White.copy(alpha = 0.08f))
            .border(0.9.dp, if (active) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f), RoundedCornerShape(99.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) Color(0xFF061302) else Color.White.copy(alpha = 0.86f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
private fun ActionPill(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
