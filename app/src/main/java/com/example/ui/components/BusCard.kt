package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AudioMath
import com.example.model.BusState
import com.example.ui.theme.MonoReadoutStyle
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCrimsonSoft
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanSoft
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldSoft
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Console output card matching Voicemeeter Banana's 5 output buses (A1, A2, A3, B1, B2).
 */
@Composable
fun BusCard(
    bus: BusState,
    onGainChange: (db: Float, isFinal: Boolean) -> Unit,
    onToggleFlag: (flag: String) -> Unit,
    onRenameClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (bus.isVirtual) StudioCyan else StudioEmerald
    val accentBg = if (bus.isVirtual) StudioCyanSoft else StudioEmeraldSoft
    val borderColor = if (bus.mute) StudioCrimson.copy(alpha = 0.45f) else StudioOutlineSubtle

    val defaultLabel = when (bus.index) {
        0 -> stringResource(R.string.bus_default_0)
        1 -> stringResource(R.string.bus_default_1)
        2 -> stringResource(R.string.bus_default_2)
        3 -> stringResource(R.string.bus_default_3)
        4 -> stringResource(R.string.bus_default_4)
        else -> bus.defaultName
    }
    val busName = bus.customLabel.ifBlank { defaultLabel }
    val busType = stringResource(
        if (bus.isVirtual) R.string.bus_type_virtual else R.string.bus_type_physical
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bus_card_${bus.index}"),
        color = StudioSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentBg)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (bus.isVirtual) Icons.Rounded.GraphicEq else Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = bus.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onRenameClick)
                ) {
                    Text(
                        text = busName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bus.mute) TextMuted else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Bus[${bus.index}] · $busType",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                Surface(
                    color = if (bus.mute) StudioCrimsonSoft else accentBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = AudioMath.formatDb(bus.gainDb),
                        style = MonoReadoutStyle,
                        color = if (bus.mute) StudioCrimson else accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                IconButton(
                    onClick = { onGainChange(0f, true) },
                    modifier = Modifier.testTag("bus_${bus.index}_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_reset_channel_zero, bus.code),
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (bus.hasLiveMeter) {
                Spacer(modifier = Modifier.height(8.dp))
                VuMeterBar(
                    rmsDbfs = bus.levelDb - 4f,
                    peakDbfs = bus.levelDb
                )
            }

            StudioFader(
                gainDb = bus.gainDb,
                accentColor = accent,
                isMuted = bus.mute,
                contentDesc = stringResource(R.string.cd_bus_volume, bus.code),
                testTag = "bus_${bus.index}_fader",
                onValueChange = onGainChange
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConsoleToggleButton(
                    label = "MUTE",
                    active = bus.mute,
                    activeColor = StudioCrimson,
                    activeBg = StudioCrimsonSoft,
                    testTag = "bus_${bus.index}_mute",
                    onClick = { onToggleFlag("Mute") },
                    modifier = Modifier.weight(1.2f)
                )
                ConsoleToggleButton(
                    label = "MONO",
                    active = bus.mono,
                    activeColor = accent,
                    activeBg = accentBg,
                    testTag = "bus_${bus.index}_mono",
                    onClick = { onToggleFlag("Mono") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "EQ",
                    active = bus.eqOn,
                    activeColor = StudioAmber,
                    activeBg = StudioAmberSoft,
                    testTag = "bus_${bus.index}_eq",
                    onClick = { onToggleFlag("EQ.on") },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.testTag("bus_${bus.index}_rename_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cd_rename_channel, bus.code),
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
