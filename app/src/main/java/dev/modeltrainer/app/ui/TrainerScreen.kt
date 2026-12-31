package dev.modeltrainer.app.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.modeltrainer.app.R
import dev.modeltrainer.app.data.ChatAttachment
import dev.modeltrainer.app.data.ChatEntry
import dev.modeltrainer.app.data.DualMode

private val LightBackdrop = Brush.verticalGradient(
    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC), Color(0xFFEFF6FF))
)

@Composable
fun TrainerScreen(
    vm: TrainerViewModel,
    onOpenSettings: () -> Unit,
    onOpenDriveDialog: () -> Unit,
    onOpenMemory: () -> Unit
) {
    val state by vm.ui.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    var sandboxCmd by remember { mutableStateOf("") }
    var pickingSlot by remember { mutableStateOf<String?>(null) }
    var controlsExpanded by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showLiveComputer by remember { mutableStateOf(false) }
    var showInlineSandbox by remember { mutableStateOf(true) }
    val attachments = remember { mutableStateListOf<ChatAttachment>() }
    val listState = rememberLazyListState()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            runCatching {
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                var name = uri.lastPathSegment ?: "file"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                if (mime.startsWith("image/")) {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    attachments.add(
                        ChatAttachment(name = name, mimeType = mime, isImage = true, base64DataUrl = "data:$mime;base64,$b64")
                    )
                } else {
                    val txt = String(bytes.take(24000).toByteArray(), Charsets.UTF_8)
                    attachments.add(
                        ChatAttachment(name = name, mimeType = mime, isImage = false, textContent = txt)
                    )
                }
            }
        }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(state.messages.lastIndex)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightBackdrop)
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // Slim clean header with New Chat (+) & Chat History icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).clickable { controlsExpanded = !controlsExpanded }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_model_trainer_fantasy),
                    contentDescription = "Model Trainer",
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MODEL TRAINER",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                    Text(
                        text = state.statusLine,
                        color = CyanPrimary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    if (controlsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand Models",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { vm.newChat() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = "New Chat", tint = CyanPrimary, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { showHistoryDialog = true }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.History, contentDescription = "Chat History", tint = TextPrimary, modifier = Modifier.size(20.dp))
            }
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(Color.White)
                ) {
                    DropdownMenuItem(text = { Text("New Chat", color = CyanPrimary) }, onClick = { showMenu = false; vm.newChat() })
                    DropdownMenuItem(text = { Text("Chat History (${state.chatSessions.size})", color = TextPrimary) }, onClick = { showMenu = false; showHistoryDialog = true })
                    DropdownMenuItem(text = { Text("Scan Full App", color = TextPrimary) }, onClick = { showMenu = false; vm.scanAppNow() })
                    DropdownMenuItem(text = { Text("Sync Connected Apps", color = TextPrimary) }, onClick = { showMenu = false; vm.syncAllConnectors() })
                    DropdownMenuItem(text = { Text("Living Memory (.md)", color = TextPrimary) }, onClick = { showMenu = false; onOpenMemory() })
                    DropdownMenuItem(text = { Text(if (state.drive.connected) "Google Drive (Connected)" else "Connect Google Drive", color = TextPrimary) }, onClick = { showMenu = false; onOpenDriveDialog() })
                    DropdownMenuItem(text = { Text("Models & Providers", color = TextPrimary) }, onClick = { showMenu = false; onOpenSettings() })
                    DropdownMenuItem(text = { Text("Sign Out (${state.auth.email.ifBlank { "Local" }})", color = RoseErr) }, onClick = { showMenu = false; vm.logout() })
                }
            }
        }

        // Collapsible Model A/B Picker Strip
        AnimatedVisibility(visible = controlsExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "A · ${state.modelA.provider.displayName}: ${state.modelA.modelId} (tap)",
                        color = CyanPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { pickingSlot = "A" }
                    )
                    Text(
                        text = if (state.dualMode == DualMode.SINGLE) "B · Off (tap to pick)" else "B · ${state.modelB.provider.displayName}: ${state.modelB.modelId} (tap)",
                        color = if (state.dualMode == DualMode.SINGLE) TextMuted else EmeraldOk,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { pickingSlot = "B" }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DualMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.dualMode == mode,
                                onClick = { vm.setDualMode(mode) },
                                label = { Text(if (mode == DualMode.VERIFY) "A→B Verify" else mode.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanPrimary,
                                    selectedLabelColor = Color.White,
                                    labelColor = TextPrimary
                                )
                            )
                        }
                        FilterChip(
                            selected = state.freeFallbackEnabled,
                            onClick = { vm.setAutoFallback(!state.freeFallbackEnabled) },
                            label = { Text("Free Fallback", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VioletAccent, selectedLabelColor = Color.White)
                        )
                        FilterChip(
                            selected = state.autoTools,
                            onClick = { vm.setAutoTools(!state.autoTools) },
                            label = { Text("Auto Tools", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = Color.White)
                        )
                    }
                }
            }
        }

        if (state.isGenerating) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = CyanPrimary, trackColor = SlateCard)
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Main Chat Feed (clean, full height!)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.messages, key = { it.id }) { entry ->
                MessageCard(entry = entry, onCopy = { clipboard.setText(AnnotatedString(entry.content)) })
            }
        }

        // Inline Live Computer Panel (inside chat bottom area, NOT upper portion!)
        AnimatedVisibility(visible = showLiveComputer) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, EmeraldOk),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(190.dp).padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(SlateCard).padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE COMPUTER · ${state.lastComputerUrl}",
                            color = EmeraldOk,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showLiveComputer = false }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextMuted, modifier = Modifier.size(14.dp))
                        }
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = WebViewClient()
                                loadUrl(state.lastComputerUrl)
                            }
                        },
                        update = { wv ->
                            if (wv.url != state.lastComputerUrl && state.lastComputerUrl.startsWith("http")) {
                                wv.loadUrl(state.lastComputerUrl)
                            }
                        }
                    )
                }
            }
        }

        // Inline Linux + Alpine Sandbox Panel (inside chat bottom area like nanoMuse!)
        AnimatedVisibility(visible = showInlineSandbox) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, CyanPrimary.copy(0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "● LIVE AGENT LINUX SANDBOX · PRoot + Alpine",
                            color = EmeraldOk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        IconButton(onClick = { showInlineSandbox = false }, modifier = Modifier.size(18.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextMuted, modifier = Modifier.size(14.dp))
                        }
                    }
                    val lastShell = state.shellHistory.firstOrNull()
                    if (lastShell != null) {
                        Text(
                            text = "$ ${lastShell.command}\n${lastShell.output.take(400)}",
                            color = TextPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().background(SlateCard, RoundedCornerShape(8.dp)).padding(6.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = sandboxCmd,
                            onValueChange = { sandboxCmd = it },
                            placeholder = { Text("ls, pwd, python3 --version...", fontSize = 11.sp, color = TextMuted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )
                        Button(
                            onClick = {
                                val cmd = sandboxCmd.trim()
                                if (cmd.isNotEmpty()) {
                                    vm.runShellCommand(cmd)
                                    sandboxCmd = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Run", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Attachment Preview Chips
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                attachments.forEach { att ->
                    FilterChip(
                        selected = true,
                        onClick = { attachments.remove(att) },
                        label = { Text("${if (att.isImage) "IMG" else "FILE"}: ${att.name} ×", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VioletAccent, selectedLabelColor = Color.White)
                    )
                }
            }
        }

        // Bottom Inline Tool Bar inside Chat (Linux Sandbox, Live Computer, Scan)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = showInlineSandbox,
                onClick = { showInlineSandbox = !showInlineSandbox },
                leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Linux Sandbox", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanPrimary, selectedLabelColor = Color.White, labelColor = TextPrimary)
            )
            FilterChip(
                selected = showLiveComputer,
                onClick = { showLiveComputer = !showLiveComputer },
                leadingIcon = { Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Live Computer", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = Color.White, labelColor = TextPrimary)
            )
            FilterChip(
                selected = false,
                onClick = { vm.scanAppNow() },
                label = { Text("Scan App", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(labelColor = TextPrimary)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Always-visible Composer above keyboard
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { filePicker.launch(arrayOf("image/*", "text/*", "application/json", "application/octet-stream")) },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Attach file or image", tint = CyanPrimary)
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Message Model Trainer...", color = TextMuted, fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                maxLines = 4,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = if (state.isGenerating) SlateCard else CyanPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(44.dp).clickable(enabled = !state.isGenerating) {
                    if (input.isNotBlank() || attachments.isNotEmpty()) {
                        vm.sendPrompt(input, attachments.toList())
                        input = ""
                        attachments.clear()
                    }
                }
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send",
                        tint = if (state.isGenerating) TextMuted else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    // Chat History Dialog (old chats preserved!)
    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            containerColor = Color.White,
            title = { Text("Chat History", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (state.chatSessions.isEmpty()) {
                    Text("No saved chats yet. Tap + in the header to start a new chat anytime.", color = TextMuted, fontSize = 12.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.chatSessions, key = { it.id }) { session ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateCard),
                                border = BorderStroke(1.dp, if (session.id == state.activeSessionId) CyanPrimary else BorderSubtle),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    vm.switchChat(session.id)
                                    showHistoryDialog = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(session.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${session.messages.size} messages", color = TextMuted, fontSize = 10.sp)
                                    }
                                    IconButton(onClick = { vm.deleteChat(session.id) }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = RoseErr, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showHistoryDialog = false; vm.newChat() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color.White)
                ) { Text("New Chat") }
            },
            dismissButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Close", color = TextMuted) }
            }
        )
    }

    if (pickingSlot != null) {
        val isA = pickingSlot == "A"
        ModelPickerDialog(
            title = if (isA) "Pick Model A" else "Pick Model B",
            currentProvider = if (isA) state.modelA.provider else state.modelB.provider,
            currentModelId = if (isA) state.modelA.modelId else state.modelB.modelId,
            providers = state.providers,
            onSelect = { prov, id ->
                vm.updateModelSlot(isA, prov, id)
                pickingSlot = null
            },
            onDismiss = { pickingSlot = null }
        )
    }
}

@Composable
private fun MessageCard(entry: ChatEntry, onCopy: () -> Unit) {
    val isError = entry.badge.contains("ERROR", ignoreCase = true)
    if (isError) {
        // Slim compact error pill (never a giant card!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFEF2F2), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${entry.badge}: ${entry.content.take(110)}",
                color = RoseErr,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCopy, modifier = Modifier.size(18.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = RoseErr, modifier = Modifier.size(12.dp))
            }
        }
        return
    }

    val isUser = entry.role == "user"
    val borderColor = when {
        isUser -> VioletAccent.copy(0.6f)
        entry.role == "model_a" -> CyanPrimary.copy(0.6f)
        entry.role == "model_b" -> EmeraldOk.copy(0.6f)
        entry.role == "tool" -> BlueAccent.copy(0.6f)
        else -> BorderSubtle
    }
    val badgeColor = when {
        isUser -> VioletAccent
        entry.role == "model_a" -> CyanPrimary
        entry.role == "model_b" -> EmeraldOk
        entry.role == "tool" -> BlueAccent
        else -> TextMuted
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isUser) Color(0xFFF5F3FF) else Color.White),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(entry.badge, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                IconButton(onClick = onCopy, modifier = Modifier.size(18.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = TextMuted, modifier = Modifier.size(12.dp))
                }
            }
            Text(entry.content, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
