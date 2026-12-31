package dev.modeltrainer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.R
import dev.modeltrainer.app.data.ChatEntry
import dev.modeltrainer.app.data.DualMode
import dev.modeltrainer.app.data.TrainingPrompts

@Composable
fun TrainerScreen(
    vm: TrainerViewModel,
    onOpenSettings: () -> Unit,
    onOpenDriveDialog: () -> Unit
) {
    val state by vm.ui.collectAsState()
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_model_trainer_fantasy),
                    contentDescription = "Model Trainer",
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "MODEL TRAINER",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        letterSpacing = 1.sp
                    )
                    Text(text = state.statusLine, color = CyanPrimary, fontSize = 11.sp)
                }
            }
            Row {
                IconButton(onClick = onOpenDriveDialog) {
                    Icon(
                        imageVector = if (state.drive.connected) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                        contentDescription = "Google Drive",
                        tint = if (state.drive.connected) EmeraldOk else AmberWarn
                    )
                }
                IconButton(onClick = { vm.clearChat() }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear", tint = TextMuted)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Providers", tint = CyanPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = SlateCard),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "A: ${state.modelA.provider.displayName} · ${state.modelA.modelId}",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = if (state.dualMode == DualMode.SINGLE) "B: Off" else "B: ${state.modelB.provider.displayName} · ${state.modelB.modelId}",
                    color = if (state.dualMode == DualMode.SINGLE) TextMuted else EmeraldOk,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DualMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.dualMode == mode,
                            onClick = { vm.setDualMode(mode) },
                            label = {
                                Text(
                                    when (mode) {
                                        DualMode.PARALLEL -> "Fast Parallel"
                                        DualMode.VERIFY -> "A→B Verify"
                                        DualMode.SINGLE -> "Single"
                                    },
                                    fontSize = 10.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = ObsidianBg
                            )
                        )
                    }
                }
            }
        }

        if (state.isGenerating) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanPrimary, trackColor = SlateCard)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrainingPrompts.COLAB_PRESETS.forEach { (label, template) ->
                SuggestionChip(
                    onClick = { input = template },
                    label = { Text(label, color = TextPrimary, fontSize = 11.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.messages, key = { it.id }) { entry ->
                MessageCard(entry = entry, onCopy = { clipboard.setText(AnnotatedString(entry.content)) })
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Enter exact Colab training command or code task...", color = TextMuted, fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SlateSurface,
                    unfocusedContainerColor = SlateSurface
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Card(
                onClick = {
                    val text = input
                    input = ""
                    vm.sendPrompt(text)
                },
                colors = CardDefaults.cardColors(containerColor = CyanPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send", tint = ObsidianBg)
                }
            }
        }
    }
}

@Composable
private fun MessageCard(entry: ChatEntry, onCopy: () -> Unit) {
    val borderColor = when (entry.role) {
        "user" -> BlueAccent
        "model_a" -> CyanPrimary
        "model_b" -> EmeraldOk
        else -> AmberWarn
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (entry.role == "user") SlateSurface else SlateCard),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.badge,
                    color = borderColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                IconButton(onClick = onCopy, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = TextMuted, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            SelectionContainer {
                Text(text = entry.content, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}
