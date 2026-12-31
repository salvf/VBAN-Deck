package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.MainUiState
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GuideScreen(
    uiState: MainUiState,
    onCopyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val phoneIp = uiState.localDeviceIp.ifBlank { stringResource(R.string.no_wifi) }
    val rxStream = uiState.settings.receiveStreamName.ifBlank { "Stream1" }
    val txStream = uiState.settings.sendStreamName.ifBlank { "PhoneAudio" }
    val cmdStream = uiState.settings.commandStreamName.ifBlank { "Command1" }
    val port = uiState.settings.vbanPort
    val bridgePort = uiState.settings.bridgePort

    val firewallCmd = """New-NetFirewallRule -DisplayName "VBan Deck UDP" -Direction Inbound -Protocol UDP -LocalPort $port -Action Allow"""
    val bridgeComment = stringResource(R.string.guide_bridge_comment, bridgePort)
    val msgFirewallCopied = stringResource(R.string.msg_powershell_copied)
    val msgBridgeCopied = stringResource(R.string.msg_bridge_script_copied)

    val pythonBridgeScript = """
$bridgeComment
from flask import Flask, jsonify, request
import voicemeeterlib

app = Flask(__name__)
vm = voicemeeterlib.api("banana")
vm.login()

@app.get("/api/state")
def get_state():
    strips = []
    for i in range(5):
        s = vm.strip[i]
        strips.append({
            "index": i,
            "label": s.label or "",
            "gain": float(s.gain),
            "mute": bool(s.mute),
            "solo": bool(s.solo),
            "mono": bool(s.mono),
            "a1": bool(s.A1), "a2": bool(s.A2), "a3": bool(s.A3),
            "b1": bool(s.B1), "b2": bool(s.B2),
            "levelDb": -60.0
        })
    buses = []
    for i in range(5):
        b = vm.bus[i]
        buses.append({
            "index": i,
            "label": b.label or "",
            "gain": float(b.gain),
            "mute": bool(b.mute),
            "mono": bool(b.mono),
            "eq": bool(b.eq.on),
            "levelDb": -60.0
        })
    return jsonify({"version": "Voicemeeter Banana", "strips": strips, "buses": buses})

@app.post("/api/command")
def post_command():
    script = (request.get_json(silent=True) or {}).get("script", "")
    if script:
        vm.apply_script(script)
    return jsonify({"ok": True})

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=$bridgePort)
    """.trimIndent()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.guide_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.guide_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            item {
                GuideStepCard(
                    stepNumber = "1",
                    accentColor = StudioAmber,
                    title = stringResource(R.string.guide_step1_title),
                    description = stringResource(R.string.guide_step1_desc, port)
                )
            }

            item {
                GuideStepCard(
                    stepNumber = "2",
                    accentColor = StudioAmber,
                    title = stringResource(R.string.guide_step2_title),
                    description = stringResource(R.string.guide_step2_desc, cmdStream, phoneIp, port)
                )
            }

            item {
                GuideStepCard(
                    stepNumber = "3",
                    accentColor = StudioEmerald,
                    title = stringResource(R.string.guide_step3_title),
                    description = stringResource(R.string.guide_step3_desc, rxStream, phoneIp, port)
                )
            }

            item {
                GuideStepCard(
                    stepNumber = "4",
                    accentColor = StudioCyan,
                    title = stringResource(R.string.guide_step4_title),
                    description = stringResource(R.string.guide_step4_desc, txStream, phoneIp, port)
                )
            }

            item {
                CodeSnippetCard(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.guide_firewall_title, port),
                    subtitle = stringResource(R.string.guide_firewall_sub),
                    code = firewallCmd,
                    accentColor = StudioAmber,
                    testTag = "copy_firewall_btn",
                    onCopy = {
                        clipboard.setText(AnnotatedString(firewallCmd))
                        onCopyMessage(msgFirewallCopied)
                    }
                )
            }

            item {
                CodeSnippetCard(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.guide_bridge_title),
                    subtitle = stringResource(R.string.guide_bridge_sub),
                    code = pythonBridgeScript,
                    accentColor = StudioCyan,
                    testTag = "copy_bridge_script_btn",
                    onCopy = {
                        clipboard.setText(AnnotatedString(pythonBridgeScript))
                        onCopyMessage(msgBridgeCopied)
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun GuideStepCard(
    stepNumber: String,
    accentColor: androidx.compose.ui.graphics.Color,
    title: String,
    description: String
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun CodeSnippetCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    code: String,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onCopy: () -> Unit
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_code),
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Surface(
                color = StudioBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, StudioOutlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = code,
                    style = MonoCodeStyle,
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
