package dev.modeltrainer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.data.TrainingPrompts

@Composable
fun ShellScreen(vm: TrainerViewModel, onSendErrorToTrainer: (String) -> Unit) {
    val state by vm.ui.collectAsState()
    val clipboard = LocalClipboardManager.current
    var commandText by remember { mutableStateOf("") }
    val lineCount = if (commandText.isEmpty()) 0 else commandText.count { it == '\n' } + 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "ALPINE PROOT SHELL",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "${state.alpineStatus} · $lineCount lines",
                    color = if (state.alpineReady) EmeraldOk else AmberWarn,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            IconButton(onClick = { vm.clearShell() }) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Shell", tint = TextMuted)
            }
        }

        // Sandbox Mode Toggle
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = state.useAlpineSandbox,
                onClick = { vm.setUseAlpineSandbox(true) },
                label = { Text("PRoot + Alpine Linux", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = ObsidianBg)
            )
            FilterChip(
                selected = !state.useAlpineSandbox,
                onClick = { vm.setUseAlpineSandbox(false) },
                label = { Text("Android /system/bin/sh", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanPrimary, selectedLabelColor = ObsidianBg)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrainingPrompts.SHELL_SNIPPETS.forEach { (label, snippet) ->
                SuggestionChip(
                    onClick = {
                        commandText = if (commandText.isBlank()) snippet else "$commandText\n$snippet"
                    },
                    label = { Text(label, color = TextPrimary, fontSize = 11.sp) }
                )
            }
        }

        OutlinedTextField(
            value = commandText,
            onValueChange = { commandText = it },
            placeholder = {
                Text(
                    "Paste ANY Alpine Linux / bash / Python / Colab code block...",
                    color = TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            },
            textStyle = TextStyle(
                color = EmeraldOk,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp
            ),
            modifier = Modifier.fillMaxWidth().height(165.dp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPrimary,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = SlateSurface,
                unfocusedContainerColor = SlateSurface
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotEmpty()) {
                        commandText = if (commandText.isEmpty()) clip else "$commandText\n$clip"
                        vm.inspectAndAutoFetchKeysFromText(clip)
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Paste", color = TextPrimary, fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = {
                    val colabFormatted = if (commandText.trimStart().startsWith("import ") || commandText.trimStart().startsWith("from ")) {
                        "%%python\n$commandText"
                    } else {
                        "%%bash\n$commandText"
                    }
                    clipboard.setText(AnnotatedString(dev.modeltrainer.app.data.ColabExecutor.COLAB_BRIDGE_CELL))
                },
                modifier = Modifier.weight(1.1f),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Bridge", color = TextPrimary, fontSize = 12.sp)
            }

            if (state.isRunningShell) {
                Button(
                    onClick = { vm.stopShellCommand() },
                    modifier = Modifier.weight(1.1f),
                    colors = ButtonDefaults.buttonColors(containerColor = RoseErr, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else {
                Button(
                    onClick = { vm.inspectAndAutoFetchKeysFromText(commandText); vm.runShellCommand(commandText) },
                    enabled = commandText.isNotBlank(),
                    modifier = Modifier.weight(1.1f),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Run", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        if (state.isRunningShell) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = EmeraldOk, trackColor = SlateCard)
            if (state.liveShellOutput.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, EmeraldOk.copy(0.4f)),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) {
                    Text(
                        text = state.liveShellOutput.takeLast(1200),
                        color = EmeraldOk,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.shellHistory, key = { it.id }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, if (item.exitCode == 0) EmeraldOk.copy(0.4f) else RoseErr.copy(0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.modeLabel} · EXIT ${item.exitCode} · ${item.elapsedMs}ms",
                                color = if (item.exitCode == 0) EmeraldOk else RoseErr,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row {
                                if (item.exitCode != 0) {
                                    IconButton(
                                        onClick = { onSendErrorToTrainer("COMMAND:\n${item.command}\n\nOUTPUT:\n${item.output}") },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.BugReport, contentDescription = "Debug", tint = RoseErr, modifier = Modifier.size(16.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(item.output)) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Output", tint = TextMuted, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        SelectionContainer {
                            Text(
                                text = "$ ${item.command}\n\n${item.output}",
                                color = TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
