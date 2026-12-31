package dev.modeltrainer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.data.DriveSyncState

@Composable
fun GoogleDriveConnectDialog(
    state: DriveSyncState,
    onDismiss: () -> Unit,
    onConnect: (token: String, clientId: String) -> Unit,
    onOpenOAuthBrowser: (clientId: String) -> Unit,
    onDisconnect: () -> Unit,
    onToggleDriveOnly: (Boolean) -> Unit,
    onSyncNow: () -> Unit
) {
    var tokenInput by remember { mutableStateOf(state.accessToken) }
    var clientIdInput by remember { mutableStateOf(state.oauthClientId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateCard,
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = if (state.connected) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                contentDescription = null,
                tint = if (state.connected) EmeraldOk else CyanPrimary,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = if (state.connected) "Google Drive Connected" else "Connect App to Google Drive",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (state.connected) {
                        "Signed in as ${state.userEmail}. All chats, shell logs, and training presets automatically transfer to your Google Drive folder (ModelTrainer/)."
                    } else {
                        "Connect Model Trainer to your Google Drive. Once connected, the app will automatically transfer all chats, shell outputs, and configs to Drive instead of storing them on mobile."
                    },
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Zero Mobile Storage", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Auto-wipe local cache after Drive sync", color = TextMuted, fontSize = 10.sp)
                        }
                        Switch(
                            checked = state.driveOnlyMode,
                            onCheckedChange = onToggleDriveOnly,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = EmeraldOk)
                        )
                    }
                }

                if (!state.connected) {
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        label = { Text("OAuth Client ID (optional)", fontSize = 11.sp) },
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
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Google Drive OAuth Access Token", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedButton(
                        onClick = { onOpenOAuthBrowser(clientIdInput) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, CyanPrimary.copy(0.6f))
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign In via Secure Browser", color = CyanPrimary, fontSize = 12.sp)
                    }
                } else {
                    Text(
                        text = "Status: ${state.lastSyncLabel}",
                        color = EmeraldOk,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            if (state.connected) {
                Button(
                    onClick = onSyncNow,
                    enabled = !state.isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Text(if (state.isSyncing) "Syncing..." else "Sync Now", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { onConnect(tokenInput, clientIdInput) },
                    enabled = tokenInput.isNotBlank() && !state.isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Text(if (state.isSyncing) "Connecting..." else "Connect Drive", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            Row {
                if (state.connected) {
                    TextButton(onClick = onDisconnect) {
                        Text("Disconnect", color = RoseErr)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (state.connected) "Close" else "Later", color = TextMuted)
                }
            }
        }
    )
}
