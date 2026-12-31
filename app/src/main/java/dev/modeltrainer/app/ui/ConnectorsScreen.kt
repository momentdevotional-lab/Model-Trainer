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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.modeltrainer.app.data.ConnectorConfig
import dev.modeltrainer.app.data.ConnectorType
import org.json.JSONObject

private data class CatalogConnector(
    val id: String,
    val name: String,
    val category: String,
    val url: String,
    val docs: String,
    val about: String
)

@Composable
fun ConnectorsScreen(
    vm: TrainerViewModel,
    onOpenDrivePopup: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit
) {
    val state by vm.ui.collectAsState()
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }

    val catalog = remember(context) {
        runCatching {
            val raw = context.assets.open("connectors_catalog.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(raw).optJSONArray("connectors") ?: return@runCatching emptyList<CatalogConnector>()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val aboutObj = o.optJSONObject("about")
                    add(
                        CatalogConnector(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            category = o.optString("category"),
                            url = o.optString("url"),
                            docs = o.optString("docs"),
                            about = aboutObj?.optString("en").orEmpty()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    val filteredCore = remember(search) {
        if (search.isBlank()) ConnectorType.entries
        else ConnectorType.entries.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.subtitle.contains(search, ignoreCase = true)
        }
    }

    val filteredCatalog = remember(search, catalog) {
        if (search.isBlank()) catalog
        else catalog.filter {
            it.name.contains(search, ignoreCase = true) ||
                it.category.contains(search, ignoreCase = true) ||
                it.about.contains(search, ignoreCase = true) ||
                it.url.contains(search, ignoreCase = true)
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
                        text = "CONNECTORS HUB",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = state.connectorSyncSummary,
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { vm.syncAllConnectors() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Sync All Apps", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search ${ConnectorType.entries.size + catalog.size} connectors (Notion, GitHub, Slack, MCP...)", fontSize = 12.sp, color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SlateSurface,
                    unfocusedContainerColor = SlateSurface
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Google Drive primary connector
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
                            contentColor = Color.White
                        )
                    ) {
                        Text(if (state.drive.connected) "Manage" else "Connect", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (filteredCore.isNotEmpty()) {
            item {
                Text(
                    text = "CORE INTEGRATIONS (${filteredCore.size})",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            items(filteredCore, key = { it.id }) { type ->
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
        }

        if (filteredCatalog.isNotEmpty()) {
            item {
                Text(
                    text = "ALL MCP & APP CONNECTORS (${filteredCatalog.size})",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            items(filteredCatalog, key = { "cat_${it.id}" }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.name} · ${item.category.uppercase()}",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            if (item.about.isNotBlank()) {
                                Text(text = item.about, color = TextMuted, fontSize = 11.sp)
                            }
                            if (item.url.isNotBlank()) {
                                Text(
                                    text = item.url,
                                    color = BlueAccent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (item.url.isNotBlank()) {
                                    vm.updateConnector(ConnectorType.CUSTOM_MCP, enabled = true, extraValue = item.url)
                                }
                                val target = item.docs.ifBlank { item.url }
                                if (target.startsWith("http")) onOpenUrlInBrowser(target)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Connect", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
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
        border = BorderStroke(1.dp, if (cfg.enabled) CyanPrimary.copy(0.65f) else BorderSubtle),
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
                    Text(cfg.type.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(cfg.type.subtitle, color = TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = cfg.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = CyanPrimary)
                )
            }

            OutlinedTextField(
                value = cfg.extraValue,
                onValueChange = onUpdateExtra,
                label = { Text(cfg.type.extraLabel, fontSize = 11.sp) },
                placeholder = if (cfg.type.urlHint.isNotBlank()) ({ Text(cfg.type.urlHint, fontSize = 11.sp) }) else null,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = cfg.token,
                onValueChange = onUpdateToken,
                label = { Text(cfg.type.tokenLabel, fontSize = 11.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cfg.status,
                    color = if (cfg.status.startsWith("Error")) RoseErr else if (cfg.enabled) EmeraldOk else TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenBrowser != null) {
                        OutlinedButton(onClick = onOpenBrowser) {
                            Text("Open", fontSize = 11.sp, color = CyanPrimary)
                        }
                    }
                    Button(
                        onClick = onTest,
                        enabled = !cfg.isTesting,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color.White)
                    ) {
                        Text(if (cfg.isTesting) "..." else "Test", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
