package dev.modeltrainer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.data.FREE_MODELS_CATALOG
import dev.modeltrainer.app.data.ProviderConfig
import dev.modeltrainer.app.data.ProviderType

@Composable
fun ModelPickerDialog(
    title: String,
    currentProvider: ProviderType,
    currentModelId: String,
    providers: Map<ProviderType, ProviderConfig>,
    onSelect: (ProviderType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableStateOf("Free") }
    var search by remember { mutableStateOf("") }
    var customProvider by remember { mutableStateOf(currentProvider) }
    var customModel by remember { mutableStateOf(currentModelId) }

    val allFetched = remember(providers) {
        buildList {
            providers.forEach { (type, cfg) ->
                cfg.fetchedModels.forEach { model ->
                    add(Triple(type, model, "${type.displayName} · $model"))
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Free", "Fetched (${allFetched.size})", "Custom").forEach { label ->
                        FilterChip(
                            selected = tab == label,
                            onClick = { tab = label },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = ObsidianBg
                            )
                        )
                    }
                }

                if (tab == "Custom") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProviderType.entries.forEach { p ->
                            FilterChip(
                                selected = customProvider == p,
                                onClick = { customProvider = p },
                                label = { Text(p.displayName.substringBefore(" "), fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VioletAccent,
                                    selectedLabelColor = ObsidianBg
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        label = { Text("Exact Model ID", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Button(
                        onClick = {
                            if (customModel.isNotBlank()) onSelect(customProvider, customModel.trim())
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = androidx.compose.ui.graphics.Color.White)
                    ) {
                        Text("Use This Model", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Filter models...", fontSize = 12.sp, color = TextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (tab == "Free") {
                            val itemsList = FREE_MODELS_CATALOG.filter {
                                search.isBlank() || it.label.contains(search, true) || it.modelId.contains(search, true)
                            }
                            items(itemsList) { entry ->
                                val isReady = providers[entry.provider]?.isConfigured == true
                                val isSelected = entry.provider == currentProvider && entry.modelId == currentModelId
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isSelected -> CyanPrimary
                                            isReady -> EmeraldOk.copy(0.6f)
                                            else -> BorderSubtle.copy(0.5f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth().clickable { onSelect(entry.provider, entry.modelId) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(entry.label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${entry.modelId} · ${if (isReady) "KEY READY" else "ADD KEY"}",
                                            color = if (isReady) EmeraldOk else AmberWarn,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        } else {
                            val filtered = allFetched.filter {
                                search.isBlank() || it.third.contains(search, true)
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    Text(
                                        "No fetched models yet. Open Models tab and tap 'Sync All' after adding an API key.",
                                        color = TextMuted,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                items(filtered.take(100)) { (type, modelId, _) ->
                                    val isSelected = type == currentProvider && modelId == currentModelId
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                                        border = BorderStroke(1.dp, if (isSelected) CyanPrimary else BorderSubtle.copy(0.5f)),
                                        modifier = Modifier.fillMaxWidth().clickable { onSelect(type, modelId) }
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(modelId, color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                            Text(type.displayName, color = CyanPrimary, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextMuted)
            }
        }
    )
}
