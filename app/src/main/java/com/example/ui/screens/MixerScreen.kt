package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BusState
import com.example.model.ConnectionState
import com.example.model.ControlProtocol
import com.example.model.StripState
import com.example.ui.MainUiState
import com.example.ui.components.BusCard
import com.example.ui.components.RenameChannelDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.StripCard
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Adaptive Voicemeeter Banana mixer screen:
 * - Compact/Medium phones: tabbed Inputs (5 Strips) / Outputs (5 Buses)
 * - Expanded tablets/foldables: side-by-side Strips and Buses console view
 */
@Composable
fun MixerScreen(
    uiState: MainUiState,
    onStripGain: (Int, Float, Boolean) -> Unit,
    onStripToggle: (Int, String) -> Unit,
    onStripRename: (Int, String) -> Unit,
    onBusGain: (Int, Float, Boolean) -> Unit,
    onBusToggle: (Int, String) -> Unit,
    onBusRename: (Int, String) -> Unit,
    onRestartEngine: () -> Unit,
    onResetAllGains: () -> Unit,
    onGoToConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var renameStripTarget by remember { mutableStateOf<StripState?>(null) }
    var renameBusTarget by remember { mutableStateOf<BusState?>(null) }

    val statusColor = when (uiState.connectionState) {
        ConnectionState.CONNECTED_BRIDGE -> StudioEmerald
        ConnectionState.READY_VBAN -> StudioAmber
        ConnectionState.ERROR -> StudioCrimson
        ConnectionState.TESTING -> StudioAmber
        ConnectionState.IDLE -> TextMuted
    }
    val statusText = when (uiState.connectionState) {
        ConnectionState.CONNECTED_BRIDGE -> stringResource(R.string.status_bridge_ms, uiState.lastLatencyMs ?: 0)
        ConnectionState.READY_VBAN -> stringResource(R.string.status_vban_ip, uiState.settings.hostIp)
        ConnectionState.ERROR -> stringResource(R.string.status_lan_error)
        ConnectionState.TESTING -> stringResource(R.string.status_testing)
        ConnectionState.IDLE -> stringResource(R.string.status_disconnected)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top hardware console header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(
                            if (uiState.settings.protocol == ControlProtocol.VBAN_NATIVE) {
                                R.string.mixer_subtitle_vban
                            } else {
                                R.string.mixer_subtitle_bridge
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onResetAllGains,
                        modifier = Modifier.testTag("mixer_reset_all_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = stringResource(R.string.mixer_reset_all_cd),
                            tint = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onRestartEngine,
                        modifier = Modifier.testTag("mixer_restart_engine_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.mixer_restart_engine_cd),
                            tint = StudioAmber
                        )
                    }
                }
            }

            // Connection & active stream status strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    label = statusText,
                    dotColor = statusColor,
                    modifier = Modifier
                        .clickable(onClick = onGoToConnection)
                        .testTag("mixer_status_pill")
                )

                val streamingLabel = when {
                    uiState.receiveTelemetry.isActive && uiState.sendTelemetry.isActive -> stringResource(R.string.status_stream_duplex)
                    uiState.receiveTelemetry.isActive -> stringResource(R.string.status_stream_rx)
                    uiState.sendTelemetry.isActive -> stringResource(R.string.status_stream_tx)
                    else -> null
                }
                if (streamingLabel != null) {
                    StatusPill(
                        label = streamingLabel,
                        dotColor = StudioEmerald
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.mixer_section_strips_upper),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioAmber,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(uiState.strips, key = { it.index }) { strip ->
                            StripCard(
                                strip = strip,
                                onGainChange = { db, isFinal -> onStripGain(strip.index, db, isFinal) },
                                onToggleFlag = { flag -> onStripToggle(strip.index, flag) },
                                onRenameClick = { renameStripTarget = strip }
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.mixer_section_buses_upper),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioEmerald,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(uiState.buses, key = { it.index }) { bus ->
                            BusCard(
                                bus = bus,
                                onGainChange = { db, isFinal -> onBusGain(bus.index, db, isFinal) },
                                onToggleFlag = { flag -> onBusToggle(bus.index, flag) },
                                onRenameClick = { renameBusTarget = bus }
                            )
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StudioOutlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SegmentTab(
                                text = stringResource(R.string.mixer_tab_strips),
                                selected = selectedSection == 0,
                                accentColor = StudioAmber,
                                testTag = "tab_strips",
                                onClick = { selectedSection = 0 },
                                modifier = Modifier.weight(1f)
                            )
                            SegmentTab(
                                text = stringResource(R.string.mixer_tab_buses),
                                selected = selectedSection == 1,
                                accentColor = StudioEmerald,
                                testTag = "tab_buses",
                                onClick = { selectedSection = 1 },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    AnimatedContent(
                        targetState = selectedSection,
                        label = "mixer_section",
                        modifier = Modifier.weight(1f)
                    ) { section ->
                        if (section == 0) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    Text(
                                        text = stringResource(R.string.mixer_strips_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                    )
                                }
                                items(uiState.strips, key = { it.index }) { strip ->
                                    StripCard(
                                        strip = strip,
                                        onGainChange = { db, isFinal -> onStripGain(strip.index, db, isFinal) },
                                        onToggleFlag = { flag -> onStripToggle(strip.index, flag) },
                                        onRenameClick = { renameStripTarget = strip }
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = null,
                                            tint = TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.mixer_buses_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted
                                        )
                                    }
                                }
                                items(uiState.buses, key = { it.index }) { bus ->
                                    BusCard(
                                        bus = bus,
                                        onGainChange = { db, isFinal -> onBusGain(bus.index, db, isFinal) },
                                        onToggleFlag = { flag -> onBusToggle(bus.index, flag) },
                                        onRenameClick = { renameBusTarget = bus }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameStripTarget?.let { strip ->
        val defaultName = when (strip.index) {
            0 -> stringResource(R.string.strip_default_0)
            1 -> stringResource(R.string.strip_default_1)
            2 -> stringResource(R.string.strip_default_2)
            3 -> stringResource(R.string.strip_default_3)
            4 -> stringResource(R.string.strip_default_4)
            else -> strip.defaultName
        }
        RenameChannelDialog(
            title = stringResource(R.string.rename_strip_title, strip.index),
            initialValue = strip.customLabel.ifBlank { defaultName },
            onDismiss = { renameStripTarget = null },
            onSave = { newLabel ->
                onStripRename(strip.index, newLabel)
                renameStripTarget = null
            }
        )
    }

    renameBusTarget?.let { bus ->
        val defaultName = when (bus.index) {
            0 -> stringResource(R.string.bus_default_0)
            1 -> stringResource(R.string.bus_default_1)
            2 -> stringResource(R.string.bus_default_2)
            3 -> stringResource(R.string.bus_default_3)
            4 -> stringResource(R.string.bus_default_4)
            else -> bus.defaultName
        }
        RenameChannelDialog(
            title = stringResource(R.string.rename_bus_title, bus.code),
            initialValue = bus.customLabel.ifBlank { defaultName },
            onDismiss = { renameBusTarget = null },
            onSave = { newLabel ->
                onBusRename(bus.index, newLabel)
                renameBusTarget = null
            }
        )
    }
}

@Composable
private fun SegmentTab(
    text: String,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) StudioSurfaceHigh else Color.Transparent)
            .testTag(testTag)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) accentColor else TextSecondary
        )
    }
}
