package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppLanguage
import com.example.model.ConnectionProfile
import com.example.model.ConnectionState
import com.example.model.ControlProtocol
import com.example.network.DiscoveredVbanHost
import com.example.ui.MainUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoReadoutStyle
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ConnectionScreen(
    uiState: MainUiState,
    onSaveConnection: (
        hostIp: String,
        vbanPort: Int,
        localListenPort: Int,
        bridgePort: Int,
        commandStream: String,
        protocol: ControlProtocol
    ) -> Unit,
    onTestConnection: () -> Unit,
    onScanLan: () -> Unit,
    onSelectDiscoveredHost: (DiscoveredVbanHost) -> Unit,
    onSaveProfile: (String) -> Unit,
    onApplyProfile: (ConnectionProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onRefreshIp: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onCopyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val settings = uiState.settings
    val displayLocalIp = uiState.localDeviceIp.ifBlank { stringResource(R.string.no_wifi) }
    val copiedMsg = stringResource(R.string.conn_ip_copied, displayLocalIp)

    var hostIp by remember { mutableStateOf(settings.hostIp) }
    var vbanPort by remember { mutableStateOf(settings.vbanPort.toString()) }
    var listenPort by remember { mutableStateOf(settings.localListenPort.toString()) }
    var bridgePort by remember { mutableStateOf(settings.bridgePort.toString()) }
    var cmdStream by remember { mutableStateOf(settings.commandStreamName) }
    var protocol by remember { mutableStateOf(settings.protocol) }
    var showSaveProfileDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.hostIp, settings.vbanPort, settings.bridgePort, settings.protocol, settings.commandStreamName) {
        hostIp = settings.hostIp
        vbanPort = settings.vbanPort.toString()
        listenPort = settings.localListenPort.toString()
        bridgePort = settings.bridgePort.toString()
        cmdStream = settings.commandStreamName
        protocol = settings.protocol
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero_1798673680777)
    } else null

    val saveCurrentInputs = {
        onSaveConnection(
            hostIp.trim(),
            vbanPort.toIntOrNull()?.coerceIn(1, 65535) ?: 6980,
            listenPort.toIntOrNull()?.coerceIn(1, 65535) ?: 6980,
            bridgePort.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
            cmdStream.trim().ifBlank { "Command1" },
            protocol
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Studio Console Banner showing phone's Wi-Fi IP
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 8.5f)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_studio_hero_1798673680777,
                            contentDescription = stringResource(R.string.conn_hero_image_cd),
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0x660E1116),
                                            Color(0xDD0E1116),
                                            Color(0xFA0E1116)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = StudioEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.conn_phone_ip_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = displayLocalIp,
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = MonoReadoutStyle.fontFamily
                                    ),
                                    color = TextPrimary,
                                    modifier = Modifier.clickable { onRefreshIp() }
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(displayLocalIp))
                                        onCopyMessage(copiedMsg)
                                    },
                                    modifier = Modifier.testTag("copy_local_ip_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.conn_copy_ip_cd),
                                        tint = StudioAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Status summary
            item {
                val dotColor = when (uiState.connectionState) {
                    ConnectionState.CONNECTED_BRIDGE -> StudioEmerald
                    ConnectionState.READY_VBAN -> StudioAmber
                    ConnectionState.ERROR -> StudioCrimson
                    ConnectionState.TESTING -> StudioCyan
                    ConnectionState.IDLE -> TextMuted
                }
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (uiState.connectionState == ConnectionState.TESTING) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = StudioCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            StatusPill(
                                label = stringResource(
                                    when (uiState.connectionState) {
                                        ConnectionState.CONNECTED_BRIDGE -> R.string.conn_pill_synced
                                        ConnectionState.READY_VBAN -> R.string.conn_pill_vban_ready
                                        ConnectionState.ERROR -> R.string.conn_pill_check
                                        else -> R.string.conn_pill_standby
                                    }
                                ),
                                dotColor = dotColor
                            )
                        }
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Language selector (defaults to device locale, English fallback)
            item {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = StudioCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.language_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = stringResource(R.string.language_section_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = settings.language == lang
                                val labelRes = when (lang) {
                                    AppLanguage.SYSTEM -> R.string.lang_system
                                    AppLanguage.ENGLISH -> R.string.lang_en
                                    AppLanguage.SPANISH -> R.string.lang_es
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSetLanguage(lang) },
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioAmberSoft,
                                        selectedLabelColor = StudioAmber
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("lang_${lang.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Protocol Mode Selector
            item {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.conn_protocol_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        ControlProtocol.entries.forEach { option ->
                            val selected = protocol == option
                            val labelRes = if (option == ControlProtocol.VBAN_NATIVE) {
                                R.string.protocol_vban_label
                            } else {
                                R.string.protocol_bridge_label
                            }
                            val descRes = if (option == ControlProtocol.VBAN_NATIVE) {
                                R.string.protocol_vban_desc
                            } else {
                                R.string.protocol_bridge_desc
                            }
                            Surface(
                                color = if (selected) StudioAmberSoft else StudioSurfaceHigh,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) StudioAmber else StudioOutlineSubtle
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        protocol = option
                                        onSaveConnection(
                                            hostIp.trim(),
                                            vbanPort.toIntOrNull() ?: 6980,
                                            listenPort.toIntOrNull() ?: 6980,
                                            bridgePort.toIntOrNull() ?: 8080,
                                            cmdStream.trim().ifBlank { "Command1" },
                                            option
                                        )
                                    }
                                    .testTag("protocol_${option.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = {
                                            protocol = option
                                            onSaveConnection(
                                                hostIp.trim(),
                                                vbanPort.toIntOrNull() ?: 6980,
                                                listenPort.toIntOrNull() ?: 6980,
                                                bridgePort.toIntOrNull() ?: 8080,
                                                cmdStream.trim().ifBlank { "Command1" },
                                                option
                                            )
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) StudioAmber else TextPrimary
                                        )
                                        Text(
                                            text = stringResource(descRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Host & Port configuration
            item {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.conn_pc_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            IconButton(
                                onClick = { showSaveProfileDialog = true },
                                modifier = Modifier.testTag("save_profile_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = stringResource(R.string.conn_save_profile_cd),
                                    tint = StudioAmber
                                )
                            }
                        }

                        OutlinedTextField(
                            value = hostIp,
                            onValueChange = { hostIp = it.trim() },
                            label = { Text(stringResource(R.string.conn_host_ip_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("host_ip_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = vbanPort,
                                onValueChange = { vbanPort = it.filter(Char::isDigit).take(5) },
                                label = { Text(stringResource(R.string.conn_vban_port_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vban_port_input")
                            )
                            OutlinedTextField(
                                value = bridgePort,
                                onValueChange = { bridgePort = it.filter(Char::isDigit).take(5) },
                                label = { Text(stringResource(R.string.conn_bridge_port_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bridge_port_input")
                            )
                        }

                        OutlinedTextField(
                            value = cmdStream,
                            onValueChange = { cmdStream = it.take(16) },
                            label = { Text(stringResource(R.string.conn_cmd_stream_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cmd_stream_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    saveCurrentInputs()
                                    onTestConnection()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StudioAmber,
                                    contentColor = StudioBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_connection_btn")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.conn_save_and_test))
                            }

                            OutlinedButton(
                                onClick = onScanLan,
                                enabled = !uiState.isScanning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("scan_lan_btn")
                            ) {
                                if (uiState.isScanning) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(if (uiState.isScanning) R.string.conn_scanning else R.string.conn_scan_lan))
                            }
                        }
                    }
                }
            }

            if (uiState.discoveredHosts.isNotEmpty()) {
                item {
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StudioEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.conn_discovered_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioEmerald
                            )
                            uiState.discoveredHosts.forEach { host ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(StudioSurfaceHigh)
                                        .clickable { onSelectDiscoveredHost(host) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(host.appName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(host.ip, style = MonoReadoutStyle, color = StudioEmerald)
                                    }
                                    Text("${host.latencyMs} ms", style = MonoCodeStyle, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            if (settings.profiles.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.conn_profiles_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(settings.profiles, key = { it.id }) { profile ->
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StudioOutlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApplyProfile(profile) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    text = "${profile.hostIp} · ${if (profile.protocol == ControlProtocol.VBAN_NATIVE) "VBAN:${profile.vbanPort}" else "Bridge:${profile.bridgePort}"}",
                                    style = MonoCodeStyle,
                                    color = TextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.conn_delete_profile_cd, profile.name),
                                    tint = TextMuted
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.conn_log_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        if (uiState.commandLog.isEmpty()) {
                            Text(
                                text = stringResource(R.string.conn_log_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            uiState.commandLog.take(8).forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = entry.timestamp, style = MonoCodeStyle, color = TextMuted)
                                    Text(
                                        text = entry.transport,
                                        style = MonoCodeStyle,
                                        color = if (entry.ok) StudioAmber else StudioCrimson
                                    )
                                    Text(
                                        text = entry.command,
                                        style = MonoCodeStyle,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showSaveProfileDialog) {
        var profileName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveProfileDialog = false },
            containerColor = StudioSurfaceElevated,
            title = { Text(stringResource(R.string.conn_save_profile_dialog_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it.take(28) },
                    label = { Text(stringResource(R.string.conn_profile_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    saveCurrentInputs()
                    onSaveProfile(profileName)
                    showSaveProfileDialog = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveProfileDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
