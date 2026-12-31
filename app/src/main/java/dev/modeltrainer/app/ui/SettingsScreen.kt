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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import dev.modeltrainer.app.data.PERMANENT_MODELS
import dev.modeltrainer.app.data.ProviderConfig
import dev.modeltrainer.app.data.ProviderType

@Composable
fun SettingsScreen(
    vm: TrainerViewModel,
    onOpenDrivePopup: () -> Unit
) {
    val state by vm.ui.collectAsState()
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf("All", "Configured", "Featured", "Major Labs", "Cloud", "Local")

    val filteredProviders = remember(search, selectedCategory, state.providers) {
        ProviderType.entries.filter { type ->
            val cfg = state.providers[type] ?: ProviderConfig(type)
            val matchesQuery = search.isBlank() ||
                type.displayName.contains(search, ignoreCase = true) ||
                type.defaultBaseUrl.contains(search, ignoreCase = true) ||
                cfg.fetchedModels.any { it.contains(search, ignoreCase = true) }
            val matchesCat = when (selectedCategory) {
                "All" -> true
                "Configured" -> cfg.isConfigured
                else -> type.category == selectedCategory
            }
            matchesQuery && matchesCat
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MODELS & PROVIDERS",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "${ProviderType.entries.size} providers · auto-saved + Drive sync",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
                Button(
                    onClick = { vm.syncAllConfiguredModels() },
                    enabled = !state.isSyncingAllModels,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Text(if (state.isSyncingAllModels) "Syncing..." else "Sync All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Google Drive Auto-Transfer Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, if (state.drive.connected) EmeraldOk.copy(0.7f) else AmberWarn.copy(0.7f)),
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
                            text = if (state.drive.connected) "GOOGLE DRIVE SYNC ACTIVE" else "GOOGLE DRIVE NOT CONNECTED",
                            color = if (state.drive.connected) EmeraldOk else AmberWarn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(state.drive.lastSyncLabel, color = TextMuted, fontSize = 11.sp)
                    }
                    Button(
                        onClick = onOpenDrivePopup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.drive.connected) EmeraldOk else CyanPrimary,
                            contentColor = androidx.compose.ui.graphics.Color.White
                        )
                    ) {
                        Text(if (state.drive.connected) "Manage" else "Connect", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 3 Permanent Model Slots
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("3 PERMANENT MODEL PROFILES", color = CyanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    PERMANENT_MODELS.forEach { profile ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateSurface),
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(profile.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(profile.roleHint, color = TextMuted, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(ProviderType.NVIDIA, ProviderType.GROQ, ProviderType.CLOUDFLARE, ProviderType.OPENROUTER, ProviderType.OLLAMA).forEach { prov ->
                                        FilterChip(
                                            selected = state.modelA.modelId == profile.modelFor(prov) && state.modelA.provider == prov,
                                            onClick = { vm.applyPermanentModel(true, profile, prov) },
                                            label = { Text("A · ${prov.displayName.substringBefore(" ")}", fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanPrimary, selectedLabelColor = ObsidianBg)
                                        )
                                        FilterChip(
                                            selected = state.modelB.modelId == profile.modelFor(prov) && state.modelB.provider == prov,
                                            onClick = { vm.applyPermanentModel(false, profile, prov) },
                                            label = { Text("B · ${prov.displayName.substringBefore(" ")}", fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = ObsidianBg)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search 38 providers...", color = TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SlateSurface,
                        unfocusedContainerColor = SlateSurface
                    )
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VioletAccent, selectedLabelColor = ObsidianBg)
                        )
                    }
                }
            }
        }

        items(filteredProviders, key = { it.id }) { type ->
            val cfg = state.providers[type] ?: ProviderConfig(type)
            ProviderCard(
                config = cfg,
                selectedA = state.modelA.provider == type,
                selectedAModel = state.modelA.modelId,
                selectedB = state.modelB.provider == type,
                selectedBModel = state.modelB.modelId,
                isFetching = state.isFetchingProvider == type,
                onUpdateKey = { vm.updateProviderField(type, apiKey = it) },
                onUpdateAccount = { vm.updateProviderField(type, accountId = it) },
                onUpdateUrl = { vm.updateProviderField(type, baseUrl = it) },
                onFetch = { vm.fetchModels(type) },
                onPickA = { vm.updateModelSlot(true, type, it) },
                onPickB = { vm.updateModelSlot(false, type, it) }
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("GOOGLE COLAB TRAINING PROMPT", color = CyanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.systemPrompt,
                        onValueChange = { vm.updateSystemPrompt(it) },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Temperature: ${"%.2f".format(state.temperature)}", color = TextMuted, fontSize = 12.sp)
                    Slider(
                        value = state.temperature,
                        onValueChange = { vm.updateTemperature(it) },
                        valueRange = 0f..1.2f,
                        colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ProviderCard(
    config: ProviderConfig,
    selectedA: Boolean,
    selectedAModel: String,
    selectedB: Boolean,
    selectedBModel: String,
    isFetching: Boolean,
    onUpdateKey: (String) -> Unit,
    onUpdateAccount: (String) -> Unit,
    onUpdateUrl: (String) -> Unit,
    onFetch: () -> Unit,
    onPickA: (String) -> Unit,
    onPickB: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        border = BorderStroke(1.dp, if (config.isConfigured) EmeraldOk.copy(0.75f) else BorderSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(config.type.displayName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(config.type.category, color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                Button(
                    onClick = onFetch,
                    enabled = !isFetching,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = androidx.compose.ui.graphics.Color.White)
                ) {
                    Text(if (isFetching) "..." else "Fetch", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (config.type.needsAccountId) {
                OutlinedTextField(
                    value = config.accountId,
                    onValueChange = onUpdateAccount,
                    label = { Text("Cloudflare Account ID", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            OutlinedTextField(
                value = config.apiKey,
                onValueChange = onUpdateKey,
                label = {
                    Text(
                        when {
                            config.type.needsAccountId -> "API Token"
                            config.type.keyOptional -> "API Key (optional)"
                            else -> "API Key"
                        },
                        fontSize = 11.sp
                    )
                },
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
                value = config.baseUrl,
                onValueChange = onUpdateUrl,
                label = { Text("Base URL", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            if (config.statusMessage.isNotBlank()) {
                Text(
                    text = config.statusMessage,
                    color = if (config.statusMessage.startsWith("Error")) RoseErr else EmeraldOk,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (config.fetchedModels.isNotEmpty()) {
                Text("Synced Models (${config.fetchedModels.size}):", color = TextMuted, fontSize = 10.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    config.fetchedModels.take(60).forEach { modelId ->
                        FilterChip(
                            selected = selectedA && selectedAModel == modelId,
                            onClick = { onPickA(modelId) },
                            label = { Text("A: $modelId", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanPrimary, selectedLabelColor = ObsidianBg)
                        )
                        FilterChip(
                            selected = selectedB && selectedBModel == modelId,
                            onClick = { onPickB(modelId) },
                            label = { Text("B: $modelId", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldOk, selectedLabelColor = ObsidianBg)
                        )
                    }
                }
            }
        }
    }
}
