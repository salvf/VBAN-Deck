package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.audio.AudioMath
import com.example.model.AudioStreamPreset
import com.example.model.BufferPreset
import com.example.model.CaptureSource
import com.example.model.StreamTelemetry
import com.example.ui.MainUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.VuMeterBar
import com.example.ui.theme.MonoReadoutStyle
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCrimsonSoft
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanSoft
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldSoft
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AudioStreamScreen(
    uiState: MainUiState,
    onUpdateReceiveConfig: (streamName: String, listenPort: Int, preset: BufferPreset, gain: Float) -> Unit,
    onToggleReceiveMute: () -> Unit,
    onStartReceive: () -> Unit,
    onStopReceive: () -> Unit,
    onUpdateSendConfig: (streamName: String, source: CaptureSource, preset: AudioStreamPreset, samplesPerPacket: Int, gain: Float) -> Unit,
    onToggleSendMute: () -> Unit,
    onStartSend: (resultCode: Int, data: Intent?) -> Unit,
    onStopSend: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val displayLocalIp = uiState.localDeviceIp.ifBlank { stringResource(R.string.no_wifi) }

    var rxStreamName by remember { mutableStateOf(settings.receiveStreamName) }
    var rxPortText by remember { mutableStateOf(settings.localListenPort.toString()) }
    var txStreamName by remember { mutableStateOf(settings.sendStreamName) }

    LaunchedEffect(settings.receiveStreamName, settings.localListenPort) {
        if (!uiState.receiveTelemetry.isActive) {
            rxStreamName = settings.receiveStreamName
            rxPortText = settings.localListenPort.toString()
        }
    }
    LaunchedEffect(settings.sendStreamName) {
        if (!uiState.sendTelemetry.isActive) {
            txStreamName = settings.sendStreamName
        }
    }

    val msgCancelled = stringResource(R.string.msg_internal_cancelled)
    val msgRequiresQ = stringResource(R.string.msg_internal_requires_q)
    val msgPermReq = stringResource(R.string.msg_record_perm_required)

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            onStartSend(result.resultCode, result.data)
        } else {
            onShowMessage(msgCancelled)
        }
    }

    val launchProjectionIfNeeded: () -> Unit = {
        if (settings.captureSource == CaptureSource.INTERNAL_PLAYBACK) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                onShowMessage(msgRequiresQ)
            } else {
                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projectionLauncher.launch(mpm.createScreenCaptureIntent())
            }
        } else {
            onStartSend(0, null)
        }
    }

    var pendingAction by remember { mutableStateOf<String?>(null) }
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val action = pendingAction
        pendingAction = null
        when (action) {
            "START_TX" -> {
                val audioOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (audioOk) {
                    launchProjectionIfNeeded()
                } else {
                    onShowMessage(msgPermReq)
                }
            }
            "START_RX" -> onStartReceive()
        }
    }

    val requestStartReceive: () -> Unit = {
        val port = rxPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 6980
        onUpdateReceiveConfig(rxStreamName, port, settings.bufferPreset, settings.receiveGain)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingAction = "START_RX"
            permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            onStartReceive()
        }
    }

    val requestStartSend: () -> Unit = {
        onUpdateSendConfig(
            txStreamName,
            settings.captureSource,
            settings.audioPreset,
            settings.samplesPerPacket,
            settings.sendGain
        )
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            pendingAction = "START_TX"
            permissionsLauncher.launch(missing.toTypedArray())
        } else {
            launchProjectionIfNeeded()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.audio_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.audio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            item {
                SignalFlowCard(
                    pcHost = settings.hostIp,
                    phoneIp = displayLocalIp,
                    rxTelemetry = uiState.receiveTelemetry,
                    txTelemetry = uiState.sendTelemetry
                )
            }

            // Card 1: PC -> Phone (Receive Audio)
            item {
                val rx = uiState.receiveTelemetry
                val chLabel = stringResource(if (rx.channels == 1) R.string.channel_mono else R.string.channel_stereo)
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (rx.isActive) StudioEmerald.copy(alpha = 0.5f) else StudioOutlineSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(StudioEmeraldSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = StudioEmerald
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.rx_card_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = stringResource(R.string.rx_card_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = stringResource(
                                    when {
                                        rx.isReceivingPackets -> R.string.status_live
                                        rx.isActive -> R.string.status_waiting
                                        else -> R.string.status_inactive
                                    }
                                ),
                                dotColor = when {
                                    rx.isReceivingPackets -> StudioEmerald
                                    rx.isActive -> StudioAmber
                                    else -> TextMuted
                                }
                            )
                        }

                        VuMeterBar(rmsDbfs = rx.rmsDbfs, peakDbfs = rx.peakDbfs)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TelemetryMetric(stringResource(R.string.metric_format), "${rx.sampleRate / 1000}kHz · $chLabel")
                            TelemetryMetric(stringResource(R.string.metric_pps), "${rx.packetsPerSec}")
                            TelemetryMetric(stringResource(R.string.metric_buffer), "${rx.bufferFillMs} ms")
                            TelemetryMetric(stringResource(R.string.metric_loss), "${rx.droppedPackets}")
                        }

                        if (rx.isActive && !rx.isReceivingPackets) {
                            val anyName = rxStreamName.ifBlank { stringResource(R.string.rx_any_stream) }
                            Surface(
                                color = StudioSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.rx_waiting_hint, displayLocalIp, rxPortText, anyName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        rx.errorMessage?.let { err ->
                            Surface(
                                color = StudioCrimsonSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioCrimson,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = rxStreamName,
                                onValueChange = { rxStreamName = it.take(16) },
                                label = { Text(stringResource(R.string.rx_stream_label)) },
                                singleLine = true,
                                enabled = !rx.isActive,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("rx_stream_name_input")
                            )
                            OutlinedTextField(
                                value = rxPortText,
                                onValueChange = { rxPortText = it.filter(Char::isDigit).take(5) },
                                label = { Text(stringResource(R.string.udp_port_label)) },
                                singleLine = true,
                                enabled = !rx.isActive,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rx_port_input")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.rx_buffer_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BufferPreset.entries.forEach { preset ->
                                    val selected = settings.bufferPreset == preset
                                    val labelRes = when (preset) {
                                        BufferPreset.LOW -> R.string.buffer_low_short
                                        BufferPreset.BALANCED -> R.string.buffer_balanced_short
                                        BufferPreset.SAFE -> R.string.buffer_safe_short
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val port = rxPortText.toIntOrNull() ?: 6980
                                            onUpdateReceiveConfig(rxStreamName, port, preset, settings.receiveGain)
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = StudioEmeraldSoft,
                                            selectedLabelColor = StudioEmerald
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onToggleReceiveMute,
                                modifier = Modifier.testTag("rx_mute_btn")
                            ) {
                                Icon(
                                    imageVector = if (uiState.receiveMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(
                                        if (uiState.receiveMuted) R.string.cd_rx_unmute else R.string.cd_rx_mute
                                    ),
                                    tint = if (uiState.receiveMuted) StudioCrimson else StudioEmerald
                                )
                            }
                            Slider(
                                value = settings.receiveGain,
                                onValueChange = { g ->
                                    val port = rxPortText.toIntOrNull() ?: 6980
                                    onUpdateReceiveConfig(rxStreamName, port, settings.bufferPreset, g)
                                },
                                valueRange = 0f..1.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = StudioEmerald,
                                    activeTrackColor = StudioEmerald
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(settings.receiveGain * 100).toInt()}%",
                                style = MonoReadoutStyle,
                                color = TextPrimary
                            )
                        }

                        Button(
                            onClick = if (rx.isActive) onStopReceive else requestStartReceive,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (rx.isActive) StudioCrimson else StudioEmerald,
                                contentColor = if (rx.isActive) TextPrimary else StudioBg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("rx_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (rx.isActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(if (rx.isActive) R.string.rx_stop_btn else R.string.rx_start_btn),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            // Card 2: Phone -> PC (Send Audio)
            item {
                val tx = uiState.sendTelemetry
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (tx.isActive) StudioCyan.copy(alpha = 0.5f) else StudioOutlineSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(StudioCyanSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = StudioCyan
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.tx_card_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = stringResource(R.string.tx_card_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = stringResource(if (tx.isActive) R.string.status_sending else R.string.status_inactive),
                                dotColor = if (tx.isActive) StudioCyan else TextMuted
                            )
                        }

                        VuMeterBar(rmsDbfs = tx.rmsDbfs, peakDbfs = tx.peakDbfs)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TelemetryMetric(stringResource(R.string.metric_dest), "${settings.hostIp}:${settings.vbanPort}")
                            TelemetryMetric(stringResource(R.string.metric_pps), "${tx.packetsPerSec}")
                            TelemetryMetric(stringResource(R.string.metric_frame), "${tx.bufferFillMs} ms")
                            TelemetryMetric(stringResource(R.string.metric_level), AudioMath.formatDb(tx.rmsDbfs))
                        }

                        tx.errorMessage?.let { err ->
                            Surface(
                                color = StudioCrimsonSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioCrimson,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourceOptionCard(
                                title = stringResource(R.string.tx_source_internal_title),
                                subtitle = stringResource(R.string.tx_source_internal_sub),
                                icon = Icons.Rounded.MusicNote,
                                selected = settings.captureSource == CaptureSource.INTERNAL_PLAYBACK,
                                enabled = !tx.isActive,
                                testTag = "tx_source_internal",
                                onClick = {
                                    onUpdateSendConfig(
                                        txStreamName,
                                        CaptureSource.INTERNAL_PLAYBACK,
                                        settings.audioPreset,
                                        settings.samplesPerPacket,
                                        settings.sendGain
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SourceOptionCard(
                                title = stringResource(R.string.tx_source_mic_title),
                                subtitle = stringResource(R.string.tx_source_mic_sub),
                                icon = Icons.Rounded.Mic,
                                selected = settings.captureSource == CaptureSource.MICROPHONE,
                                enabled = !tx.isActive,
                                testTag = "tx_source_mic",
                                onClick = {
                                    onUpdateSendConfig(
                                        txStreamName,
                                        CaptureSource.MICROPHONE,
                                        settings.audioPreset,
                                        settings.samplesPerPacket,
                                        settings.sendGain
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (settings.captureSource == CaptureSource.INTERNAL_PLAYBACK) {
                            Text(
                                text = stringResource(R.string.tx_internal_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }

                        OutlinedTextField(
                            value = txStreamName,
                            onValueChange = { txStreamName = it.take(16) },
                            label = { Text(stringResource(R.string.tx_stream_label)) },
                            singleLine = true,
                            enabled = !tx.isActive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tx_stream_name_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.tx_format_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AudioStreamPreset.entries.forEach { preset ->
                                    val labelRes = when (preset) {
                                        AudioStreamPreset.STUDIO_48K_STEREO -> R.string.audio_preset_48k_stereo_short
                                        AudioStreamPreset.MUSIC_44K_STEREO -> R.string.audio_preset_44k_stereo_short
                                        AudioStreamPreset.VOICE_48K_MONO -> R.string.audio_preset_48k_mono_short
                                    }
                                    FilterChip(
                                        selected = settings.audioPreset == preset,
                                        enabled = !tx.isActive,
                                        onClick = {
                                            onUpdateSendConfig(
                                                txStreamName,
                                                settings.captureSource,
                                                preset,
                                                settings.samplesPerPacket,
                                                settings.sendGain
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = StudioCyanSoft,
                                            selectedLabelColor = StudioCyan
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.tx_packet_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(128 to "128 (2.7ms)", 192 to "192 (4ms)", 256 to "256 (5.3ms)").forEach { (samples, label) ->
                                    FilterChip(
                                        selected = settings.samplesPerPacket == samples,
                                        enabled = !tx.isActive,
                                        onClick = {
                                            onUpdateSendConfig(
                                                txStreamName,
                                                settings.captureSource,
                                                settings.audioPreset,
                                                samples,
                                                settings.sendGain
                                            )
                                        },
                                        label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = StudioCyanSoft,
                                            selectedLabelColor = StudioCyan
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onToggleSendMute,
                                modifier = Modifier.testTag("tx_mute_btn")
                            ) {
                                Icon(
                                    imageVector = if (uiState.sendMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(
                                        if (uiState.sendMuted) R.string.cd_tx_unmute else R.string.cd_tx_mute
                                    ),
                                    tint = if (uiState.sendMuted) StudioCrimson else StudioCyan
                                )
                            }
                            Slider(
                                value = settings.sendGain,
                                onValueChange = { g ->
                                    onUpdateSendConfig(
                                        txStreamName,
                                        settings.captureSource,
                                        settings.audioPreset,
                                        settings.samplesPerPacket,
                                        g
                                    )
                                },
                                valueRange = 0f..2.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = StudioCyan,
                                    activeTrackColor = StudioCyan
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(settings.sendGain * 100).toInt()}%",
                                style = MonoReadoutStyle,
                                color = TextPrimary
                            )
                        }

                        Button(
                            onClick = if (tx.isActive) onStopSend else requestStartSend,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tx.isActive) StudioCrimson else StudioCyan,
                                contentColor = if (tx.isActive) TextPrimary else StudioBg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("tx_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (tx.isActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(if (tx.isActive) R.string.tx_stop_btn else R.string.tx_start_btn),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SignalFlowCard(
    pcHost: String,
    phoneIp: String,
    rxTelemetry: StreamTelemetry,
    txTelemetry: StreamTelemetry
) {
    val transition = rememberInfiniteTransition(label = "signal_flow")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_progress"
    )

    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Computer,
                    contentDescription = stringResource(R.string.audio_diagram_pc_cd),
                    tint = StudioAmber,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.audio_diagram_pc_label), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Text(pcHost, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            Canvas(
                modifier = Modifier
                    .weight(1.3f)
                    .height(38.dp)
            ) {
                val yTop = size.height * 0.30f
                val yBot = size.height * 0.70f
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                drawLine(
                    color = if (rxTelemetry.isActive) StudioEmerald.copy(alpha = 0.45f) else StudioOutline,
                    start = Offset(0f, yTop),
                    end = Offset(size.width, yTop),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = if (rxTelemetry.isReceivingPackets) null else dash
                )
                if (rxTelemetry.isReceivingPackets) {
                    val x = pulse * size.width
                    drawCircle(color = StudioEmerald, radius = 4.5.dp.toPx(), center = Offset(x, yTop))
                }

                drawLine(
                    color = if (txTelemetry.isActive) StudioCyan.copy(alpha = 0.45f) else StudioOutline,
                    start = Offset(0f, yBot),
                    end = Offset(size.width, yBot),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = if (txTelemetry.isActive) null else dash
                )
                if (txTelemetry.isActive) {
                    val x = (1f - pulse) * size.width
                    drawCircle(color = StudioCyan, radius = 4.5.dp.toPx(), center = Offset(x, yBot))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Smartphone,
                    contentDescription = stringResource(R.string.audio_diagram_phone_cd),
                    tint = StudioCyan,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.audio_diagram_phone_label), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Text(phoneIp, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun SourceOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .testTag(testTag)
            .clickable(enabled = enabled, onClick = onClick),
        color = if (selected) StudioCyanSoft else StudioSurfaceHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) StudioCyan else StudioOutlineSubtle)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) StudioCyan else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) TextPrimary else TextSecondary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
        Text(text = value, style = MonoReadoutStyle, color = TextPrimary)
    }
}
