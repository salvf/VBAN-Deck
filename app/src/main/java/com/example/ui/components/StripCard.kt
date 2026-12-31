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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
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
import com.example.model.StripState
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
import com.example.ui.theme.StudioSoloGold
import com.example.ui.theme.StudioSoloSoft
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact console strip card matching Voicemeeter Banana's 5 input channels (Strip[0]..Strip[4]).
 */
@Composable
fun StripCard(
    strip: StripState,
    onGainChange: (db: Float, isFinal: Boolean) -> Unit,
    onToggleFlag: (flag: String) -> Unit,
    onRenameClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (strip.isVirtual) StudioCyan else StudioAmber
    val accentBg = if (strip.isVirtual) StudioCyanSoft else StudioAmberSoft
    val borderColor = when {
        strip.mute -> StudioCrimson.copy(alpha = 0.45f)
        strip.solo -> StudioSoloGold.copy(alpha = 0.55f)
        else -> StudioOutlineSubtle
    }

    val defaultLabel = when (strip.index) {
        0 -> stringResource(R.string.strip_default_0)
        1 -> stringResource(R.string.strip_default_1)
        2 -> stringResource(R.string.strip_default_2)
        3 -> stringResource(R.string.strip_default_3)
        4 -> stringResource(R.string.strip_default_4)
        else -> strip.defaultName
    }
    val channelName = strip.customLabel.ifBlank { defaultLabel }
    val channelType = stringResource(
        if (strip.isVirtual) R.string.channel_type_virtual else R.string.channel_type_hardware
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("strip_card_${strip.index}"),
        color = StudioSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // Header row: slot tag, name, rename icon, dB readout, reset button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentBg)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (strip.isVirtual) Icons.Rounded.Tune else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strip.slotTag,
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
                        text = channelName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (strip.mute) TextMuted else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Strip[${strip.index}] · $channelType",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                Surface(
                    color = if (strip.mute) StudioCrimsonSoft else accentBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = AudioMath.formatDb(strip.gainDb),
                        style = MonoReadoutStyle,
                        color = if (strip.mute) StudioCrimson else accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                IconButton(
                    onClick = { onGainChange(0f, true) },
                    modifier = Modifier.testTag("strip_${strip.index}_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_reset_channel_zero, channelName),
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Optional real peak meter when connected via Remote API Bridge
            if (strip.hasLiveMeter) {
                Spacer(modifier = Modifier.height(8.dp))
                VuMeterBar(
                    rmsDbfs = strip.levelDb - 4f,
                    peakDbfs = strip.levelDb
                )
            }

            // Studio gain fader (-60..+12 dB)
            StudioFader(
                gainDb = strip.gainDb,
                accentColor = accent,
                isMuted = strip.mute,
                contentDesc = stringResource(R.string.cd_strip_volume, channelName),
                testTag = "strip_${strip.index}_fader",
                onValueChange = onGainChange
            )

            // Routing matrix + Mute / Solo / Mono
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConsoleToggleButton(
                    label = "A1",
                    active = strip.a1,
                    activeColor = StudioEmerald,
                    activeBg = StudioEmeraldSoft,
                    testTag = "strip_${strip.index}_a1",
                    onClick = { onToggleFlag("A1") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "A2",
                    active = strip.a2,
                    activeColor = StudioEmerald,
                    activeBg = StudioEmeraldSoft,
                    testTag = "strip_${strip.index}_a2",
                    onClick = { onToggleFlag("A2") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "A3",
                    active = strip.a3,
                    activeColor = StudioEmerald,
                    activeBg = StudioEmeraldSoft,
                    testTag = "strip_${strip.index}_a3",
                    onClick = { onToggleFlag("A3") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "B1",
                    active = strip.b1,
                    activeColor = StudioCyan,
                    activeBg = StudioCyanSoft,
                    testTag = "strip_${strip.index}_b1",
                    onClick = { onToggleFlag("B1") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "B2",
                    active = strip.b2,
                    activeColor = StudioCyan,
                    activeBg = StudioCyanSoft,
                    testTag = "strip_${strip.index}_b2",
                    onClick = { onToggleFlag("B2") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConsoleToggleButton(
                    label = "MUTE",
                    active = strip.mute,
                    activeColor = StudioCrimson,
                    activeBg = StudioCrimsonSoft,
                    testTag = "strip_${strip.index}_mute",
                    onClick = { onToggleFlag("Mute") },
                    modifier = Modifier.weight(1.2f)
                )
                ConsoleToggleButton(
                    label = "SOLO",
                    active = strip.solo,
                    activeColor = StudioSoloGold,
                    activeBg = StudioSoloSoft,
                    testTag = "strip_${strip.index}_solo",
                    onClick = { onToggleFlag("Solo") },
                    modifier = Modifier.weight(1f)
                )
                ConsoleToggleButton(
                    label = "MONO",
                    active = strip.mono,
                    activeColor = accent,
                    activeBg = accentBg,
                    testTag = "strip_${strip.index}_mono",
                    onClick = { onToggleFlag("Mono") },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.testTag("strip_${strip.index}_rename_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cd_rename_channel, channelName),
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
