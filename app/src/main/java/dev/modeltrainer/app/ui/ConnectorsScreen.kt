package dev.modeltrainer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.data.ConnectorConfig
import dev.modeltrainer.app.data.ConnectorType

@Composable
fun ConnectorsScreen(
    vm: TrainerViewModel,
    onOpenDrivePopup: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit
) {
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "CONNECTORS HUB",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "Link Google Drive, Colab, GitHub, Hugging Face, Kaggle, W&B & MCP",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        // Google Drive primary connector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, if (state.drive.connected) EmeraldOk.copy(0.6f) else AmberWarn.copy(0.55f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.drive.connected) "Google Drive · CONNECTED" else "Google Drive · STORAGE",
                            color = if (state.drive.connected) EmeraldOk else AmberWarn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (state.drive.connected) "${state.drive.lastSyncLabel} · Zero mobile storage: ${if (state.drive.driveOnlyMode) "ON" else "OFF"}"
                            else "Connect to auto-transfer chats, shell logs & configs off your phone.",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenDrivePopup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.drive.connected) EmeraldOk else CyanPrimary,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Text(if (state.drive.connected) "Manage" else "Connect", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(ConnectorType.entries, key = { it.id }) { type ->
            val cfg = state.connectors[type] ?: ConnectorConfig(type)
            ConnectorCard(
                cfg = cfg,
                onToggle = { vm.updateConnector(type, enabled = it) },
                onUpdateToken = { vm.updateConnector(type, token = it) },
                onUpdateExtra = { vm.updateConnector(type, extraValue = it) },
                onTest = { vm.testConnector(type) },
                onOpenBrowser = if (type == ConnectorType.COLAB_TUNNEL || type == ConnectorType.CUSTOM_MCP) {
                    {
                        val url = cfg.extraValue.ifBlank { "https://colab.research.google.com" }
                        onOpenUrlInBrowser(url)
                    }
                } else null
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ConnectorCard(
    cfg: ConnectorConfig,
    onToggle: (Boolean) -> Unit,
    onUpdateToken: (String) -> Unit,
    onUpdateExtra: (String) -> Unit,
    onTest: () -> Unit,
    onOpenBrowser: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        border = BorderStroke(1.dp, if (cfg.enabled) CyanPrimary.copy(0.55f) else BorderSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(cfg.type.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(cfg.type.subtitle, color = TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = cfg.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanPrimary)
                )
            }

            OutlinedTextField(
                value = cfg.extraValue,
                onValueChange = onUpdateExtra,
                label = { Text(cfg.type.extraLabel, fontSize = 11.sp) },
                placeholder = if (cfg.type.urlHint.isNotBlank()) ({ Text(cfg.type.urlHint, fontSize = 11.sp, color = TextMuted) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            OutlinedTextField(
                value = cfg.token,
                onValueChange = onUpdateToken,
                label = { Text(cfg.type.tokenLabel, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cfg.status,
                    color = when {
                        cfg.status.startsWith("Connected") || cfg.status.startsWith("Reachable") -> EmeraldOk
                        cfg.status.startsWith("Error") -> RoseErr
                        else -> TextMuted
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onOpenBrowser != null) {
                        OutlinedButton(onClick = onOpenBrowser, border = BorderStroke(1.dp, BorderSubtle)) {
                            Text("Open", color = TextPrimary, fontSize = 11.sp)
                        }
                    }
                    Button(
                        onClick = onTest,
                        enabled = !cfg.isTesting,
                        colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = ObsidianBg)
                    ) {
                        Text(
                            when {
                                cfg.isTesting -> "..."
                                cfg.type.supportsLiveTest -> "Test"
                                else -> "Save"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
