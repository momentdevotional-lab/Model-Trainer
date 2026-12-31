package dev.modeltrainer.app.ui

import android.annotation.SuppressLint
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Send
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

private val AuroraBrush = Brush.verticalGradient(
    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC), Color(0xFFEFF6FF))
)

@SuppressLint("SetJavaScriptEnabled")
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
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var pickingSlot by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var controlsExpanded by remember { mutableStateOf(false) }
    var showLiveComputer by remember { mutableStateOf(false) }
    val attachments = remember { mutableStateListOf<ChatAttachment>() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            runCatching {
                val cr = context.contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                var name = "file"
                cr.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1 && c.moveToFirst()) name = c.getString(idx)
                }
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                if (mime.startsWith("image/")) {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    attachments.add(
                        ChatAttachment(
                            name = name,
                            mimeType = mime,
                            isImage = true,
                            base64DataUrl = "data:$mime;base64,$b64"
                        )
                    )
                } else {
                    val txt = String(bytes.take(24000).toByteArray(), Charsets.UTF_8)
                    attachments.add(
                        ChatAttachment(
                            name = name,
                            mimeType = mime,
                            isImage = false,
                            textContent = txt
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.scrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraBrush)
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // Ultra-clean slim top header (no clutter!)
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
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MODEL TRAINER",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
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
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = { showLiveComputer = !showLiveComputer }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.Computer,
                    contentDescription = "Live Computer",
                    tint = if (showLiveComputer) EmeraldOk else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(SlateCard)
                ) {
                    DropdownMenuItem(text = { Text("Living Memory (.md)", color = TextPrimary) }, onClick = { showMenu = false; onOpenMemory() })
                    DropdownMenuItem(text = { Text(if (state.drive.connected) "Google Drive (Connected)" else "Connect Google Drive", color = TextPrimary) }, onClick = { showMenu = false; onOpenDriveDialog() })
                    DropdownMenuItem(text = { Text("Models & Providers", color = TextPrimary) }, onClick = { showMenu = false; onOpenSettings() })
                    DropdownMenuItem(text = { Text("New Chat / Clear", color = AmberWarn) }, onClick = { showMenu = false; vm.clearChat() })
                    DropdownMenuItem(text = { Text("Sign Out (${state.auth.email.ifBlank { "Local" }})", color = RoseErr) }, onClick = { showMenu = false; vm.logout() })
                }
            }
        }

        // Collapsible Model Selector & Mode Controls
        AnimatedVisibility(visible = controlsExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(14.dp),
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
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanPrimary, selectedLabelColor = ObsidianBg)
                            )
                        }
                        FilterChip(
                            selected = state.autoFallback,
                            onClick = { vm.setAutoFallback(!state.autoFallback) },
                            label = { Text("Free Fallback", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VioletAccent, selectedLabelColor = ObsidianBg)
                        )
                        FilterChip(
                            selected = state.autoTools,
                            onClick = { vm.setAutoTools(!state.autoTools) },
                            label = { Text("Auto Tools", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = ObsidianBg)
                        )
                    }
                }
            }
        }

        // Inline Live Computer Preview right inside Chat!
        AnimatedVisibility(visible = showLiveComputer) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, EmeraldOk.copy(0.75f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(200.dp).padding(vertical = 6.dp)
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

        if (state.isGenerating) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = CyanPrimary, trackColor = SlateCard)
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Main scrollable chat feed (occupies maximum space!)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.messages, key = { it.id }) { entry ->
                MessageCard(entry = entry, onCopy = { clipboard.setText(AnnotatedString(entry.content)) })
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
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VioletAccent, selectedLabelColor = ObsidianBg)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Always-visible Composer above keyboard!
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { filePicker.launch(arrayOf("image/*", "text/*", "application/json", "application/octet-stream")) },
                modifier = Modifier.size(40.dp)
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
                    focusedContainerColor = SlateSurface,
                    unfocusedContainerColor = SlateSurface
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Card(
                onClick = {
                    val text = input
                    val attachedCopy = attachments.toList()
                    input = ""
                    attachments.clear()
                    vm.sendPrompt(text, attachedCopy)
                },
                colors = CardDefaults.cardColors(containerColor = CyanPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(46.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send", tint = ObsidianBg, modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    if (pickingSlot != null) {
        val isA = pickingSlot == "A"
        val slot = if (isA) state.modelA else state.modelB
        ModelPickerDialog(
            title = if (isA) "Select Model A (Implementer)" else "Select Model B (Verifier)",
            currentProvider = slot.provider,
            currentModelId = slot.modelId,
            providers = state.providers,
            onSelect = { prov, model ->
                vm.updateModelSlot(isA, prov, model)
                pickingSlot = null
            },
            onDismiss = { pickingSlot = null }
        )
    }
}

@Composable
private fun MessageCard(entry: ChatEntry, onCopy: () -> Unit) {
    val borderColor = when (entry.role) {
        "user" -> VioletAccent
        "model_a" -> CyanPrimary
        "model_b" -> EmeraldOk
        "tool" -> AmberWarn
        else -> BlueAccent
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (entry.role == "user") SlateSurface else SlateCard),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.badge,
                    color = borderColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCopy, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = TextMuted, modifier = Modifier.size(14.dp))
                }
            }
            if (entry.attachmentNames.isNotEmpty()) {
                Text(
                    text = "Attached: ${entry.attachmentNames.joinToString(", ")}",
                    color = VioletAccent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            SelectionContainer {
                Text(text = entry.content, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
