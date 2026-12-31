package dev.modeltrainer.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.modeltrainer.app.data.AlpineSandboxManager
import dev.modeltrainer.app.data.AppPreferences
import dev.modeltrainer.app.data.AuthState
import dev.modeltrainer.app.data.ChatAttachment
import dev.modeltrainer.app.data.ChatEntry
import dev.modeltrainer.app.data.ChatSession
import dev.modeltrainer.app.data.CustomCodeModel
import dev.modeltrainer.app.data.ColabExecutor
import dev.modeltrainer.app.data.ConnectorClient
import dev.modeltrainer.app.data.ConnectorConfig
import dev.modeltrainer.app.data.ConnectorType
import dev.modeltrainer.app.data.DriveSyncState
import dev.modeltrainer.app.data.DualMode
import dev.modeltrainer.app.data.FREE_MODELS_CATALOG
import dev.modeltrainer.app.data.GoogleDriveSync
import dev.modeltrainer.app.data.LocalAuthManager
import dev.modeltrainer.app.data.MemoryManager
import dev.modeltrainer.app.data.ModelSlot
import dev.modeltrainer.app.data.PERMANENT_MODELS
import dev.modeltrainer.app.data.PermanentModelProfile
import dev.modeltrainer.app.data.ProviderClient
import dev.modeltrainer.app.data.ProviderConfig
import dev.modeltrainer.app.data.ProviderType
import dev.modeltrainer.app.data.ShellEntry
import dev.modeltrainer.app.data.SmartKeyDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TrainerUiState(
    val auth: AuthState = AuthState(),
    val providers: Map<ProviderType, ProviderConfig> = emptyMap(),
    val connectors: Map<ConnectorType, ConnectorConfig> = emptyMap(),
    val memoryFiles: Map<String, String> = emptyMap(),
    val modelA: ModelSlot = ModelSlot("Model A · Implementer", ProviderType.NVIDIA, PERMANENT_MODELS[0].modelFor(ProviderType.NVIDIA)),
    val modelB: ModelSlot = ModelSlot("Model B · Verifier", ProviderType.GROQ, PERMANENT_MODELS[1].modelFor(ProviderType.GROQ)),
    val dualMode: DualMode = DualMode.PARALLEL,
    val autoFallback: Boolean = true,
    val autoTools: Boolean = true,
    val systemPrompt: String = "",
    val temperature: Float = 0.15f,
    val messages: List<ChatEntry> = emptyList(),
    val chatSessions: List<ChatSession> = emptyList(),
    val customCodeModels: List<CustomCodeModel> = emptyList(),
    val activeSessionId: String = java.util.UUID.randomUUID().toString(),
    val shellHistory: List<ShellEntry> = emptyList(),
    val useAlpineSandbox: Boolean = true,
    val alpineReady: Boolean = false,
    val alpineStatus: String = "Alpine sandbox initializing...",
    val drive: DriveSyncState = DriveSyncState(),
    val showDrivePopup: Boolean = false,
    val pendingBrowserUrl: String? = null,
    val lastComputerUrl: String = "https://colab.research.google.com",
    val connectorSyncSummary: String = "Link Google Drive, Colab, GitHub, Hugging Face, Kaggle, W&B & MCP",
    val pendingTabIndex: Int? = null,
    val pendingOpenMemory: Boolean = false,
    val isGenerating: Boolean = false,
    val isSyncingAllModels: Boolean = false,
    val isFetchingProvider: ProviderType? = null,
    val isRunningShell: Boolean = false,
    val liveShellOutput: String = "",
    val statusLine: String = "Ready"
)

class TrainerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPreferences(app)
    private val authMgr = LocalAuthManager(app)
    private val client = ProviderClient()
    private val connectorClient = ConnectorClient()
    private val colabExecutor = ColabExecutor()
    private val driveSync = GoogleDriveSync()
    private val memoryManager = MemoryManager(app)
    private val alpine = AlpineSandboxManager(app)
    private val cacheDir = app.cacheDir
    private val connectorPrefs = app.getSharedPreferences("model_trainer_connectors", Context.MODE_PRIVATE)

    private var activeShellProcess: Process? = null
    private var activeShellJob: Job? = null

    private val _ui = MutableStateFlow(loadInitialState())
    val ui: StateFlow<TrainerUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            alpine.ensureExtracted { msg ->
                _ui.update { it.copy(alpineStatus = msg) }
            }.onSuccess { msg ->
                _ui.update { it.copy(alpineReady = true, alpineStatus = msg) }
            }.onFailure { err ->
                _ui.update { it.copy(alpineReady = false, alpineStatus = "Alpine fallback: ${err.message}") }
            }
        }
    }

    private fun loadInitialState(): TrainerUiState {
        val provMap = ProviderType.entries.associateWith { prefs.loadProvider(it) }
        val connMap = ConnectorType.entries.associateWith { type ->
            ConnectorConfig(
                type = type,
                enabled = connectorPrefs.getBoolean("${type.id}_enabled", false),
                token = connectorPrefs.getString("${type.id}_token", "") ?: "",
                extraValue = connectorPrefs.getString("${type.id}_extra", "") ?: ""
            )
        }
        val slotA = prefs.loadSlot("slot_a", ProviderType.NVIDIA, PERMANENT_MODELS[0].modelFor(ProviderType.NVIDIA), "Model A · Implementer")
        val slotB = prefs.loadSlot("slot_b", ProviderType.GROQ, PERMANENT_MODELS[1].modelFor(ProviderType.GROQ), "Model B · Verifier")
        val savedChat = prefs.loadChatHistory().ifEmpty {
            listOf(
                ChatEntry(
                    role = "system",
                    badge = "MODEL TRAINER v7.0",
                    content = "Paste ANY API key (NVIDIA nvapi-, Groq gsk_, OpenRouter sk-or-, Gemini AIza, HF hf_, OpenAI sk-) in Shell to auto-fetch models instantly. Connect Colab Tunnel in Connect tab to execute training code directly on your Colab GPU."
                )
            )
        }
        return TrainerUiState(
            auth = authMgr.currentState(),
            providers = provMap,
            connectors = connMap,
            memoryFiles = memoryManager.loadAll(),
            modelA = slotA,
            modelB = slotB,
            dualMode = prefs.loadDualMode(),
            autoFallback = prefs.loadAutoFallback(),
            autoTools = prefs.loadAutoTools(),
            systemPrompt = prefs.loadSystemPrompt(),
            temperature = prefs.loadTemperature(),
            messages = savedChat,
            showDrivePopup = false
        )
    }

    fun register(email: String, password: String) {
        authMgr.register(email, password)
            .onSuccess { e -> _ui.update { it.copy(auth = AuthState(true, e, ""), statusLine = "Signed in: $e") } }
            .onFailure { err -> _ui.update { it.copy(auth = it.auth.copy(error = err.message ?: "Sign up failed")) } }
    }

    fun login(email: String, password: String) {
        authMgr.login(email, password)
            .onSuccess { e -> _ui.update { it.copy(auth = AuthState(true, e, ""), statusLine = "Welcome back: $e") } }
            .onFailure { err -> _ui.update { it.copy(auth = it.auth.copy(error = err.message ?: "Login failed")) } }
    }

    fun logout() {
        authMgr.logout()
        _ui.update { it.copy(auth = AuthState(false, "", ""), statusLine = "Signed out") }
    }

    fun inspectAndAutoFetchKeysFromText(rawText: String) {
        val detected = SmartKeyDetector.detectAll(rawText)
        if (detected.isEmpty()) return
        viewModelScope.launch {
            detected.forEach { d ->
                val effectiveUrl = d.customBaseUrl?.takeIf { d.provider == ProviderType.CUSTOM }
                updateProviderField(d.provider, apiKey = d.apiKey, baseUrl = effectiveUrl)
                val baseCfg = _ui.value.providers[d.provider] ?: ProviderConfig(d.provider)
                val cfg = baseCfg.copy(apiKey = d.apiKey, baseUrl = effectiveUrl ?: baseCfg.baseUrl)
                // Save pasted code snippet model into its OWN separate list (NOT polluting provider list!)
                if (!d.suggestedModel.isNullOrBlank()) {
                    val exactModel = d.suggestedModel.trim()
                    val customEntry = CustomCodeModel(
                        providerId = d.provider.id,
                        modelId = exactModel,
                        baseUrl = effectiveUrl ?: cfg.baseUrl,
                        apiKey = d.apiKey
                    )
                    val nextCustom = (listOf(customEntry) + _ui.value.customCodeModels.filterNot {
                        it.modelId == exactModel && it.providerId == d.provider.id
                    }).take(50)
                    prefs.saveCustomCodeModels(nextCustom)
                    updateModelSlot(true, d.provider, exactModel)
                    _ui.update { st ->
                        val log = ShellEntry(
                            command = "custom-model ${d.provider.id}",
                            output = "Saved exact model to Pasted Code Models list (separate from provider):\n$exactModel",
                            exitCode = 0,
                            elapsedMs = 0L,
                            modeLabel = "SAVED MODEL"
                        )
                        st.copy(
                            customCodeModels = nextCustom,
                            shellHistory = listOf(log) + st.shellHistory,
                            statusLine = "Saved to Pasted Models: $exactModel"
                        )
                    }
                    return@forEach
                }
                _ui.update { it.copy(statusLine = "Auto-detected ${d.provider.displayName} key → fetching models...") }
                client.fetchModels(cfg)
                    .onSuccess { list ->
                        val updated = cfg.copy(apiKey = d.apiKey, fetchedModels = list, statusMessage = "Auto-fetched ${list.size} models")
                        prefs.saveProvider(updated)
                        _ui.update { st ->
                            val log = ShellEntry(
                                command = "auto-fetch ${d.provider.id}",
                                output = "Detected ${d.provider.displayName} key & fetched ${list.size} models:\n" + list.take(25).joinToString("\n"),
                                exitCode = 0,
                                elapsedMs = 0L,
                                modeLabel = "AUTO FETCH"
                            )
                            st.copy(
                                providers = st.providers + (d.provider to updated),
                                shellHistory = listOf(log) + st.shellHistory,
                                statusLine = "${d.provider.displayName}: ${list.size} models ready"
                            )
                        }
                    }
                    .onFailure { err ->
                        _ui.update { st ->
                            val log = ShellEntry(
                                command = "auto-fetch ${d.provider.id}",
                                output = "Detected ${d.provider.displayName} key, but fetch failed: ${err.message}",
                                exitCode = 1,
                                elapsedMs = 0L,
                                modeLabel = "AUTO FETCH"
                            )
                            st.copy(shellHistory = listOf(log) + st.shellHistory)
                        }
                    }
            }
        }
    }

    private fun appendMessage(entry: ChatEntry) {
        _ui.update { state ->
            val updated = state.messages + entry
            prefs.saveChatHistory(updated)
            state.copy(messages = updated)
        }
    }

    fun consumePendingNavigation() {
        _ui.update { it.copy(pendingTabIndex = null, pendingOpenMemory = false) }
    }

    fun consumePendingBrowserUrl() {
        _ui.update { it.copy(pendingBrowserUrl = null) }
    }

    fun setAutoFallback(enabled: Boolean) {
        prefs.saveAutoFallback(enabled)
        _ui.update { it.copy(autoFallback = enabled, statusLine = "Free fallback: ${if (enabled) "ON" else "OFF"}") }
    }

    fun setAutoTools(enabled: Boolean) {
        prefs.saveAutoTools(enabled)
        _ui.update { it.copy(autoTools = enabled, statusLine = "Agent tools: ${if (enabled) "ON" else "OFF"}") }
    }

    fun setUseAlpineSandbox(enabled: Boolean) {
        _ui.update { it.copy(useAlpineSandbox = enabled) }
    }

    fun saveMemoryFile(fileName: String, content: String) {
        memoryManager.save(fileName, content)
        _ui.update { it.copy(memoryFiles = it.memoryFiles + (fileName to content), statusLine = "Saved $fileName") }
        autoSyncIfConnected()
    }

    fun updateConnector(type: ConnectorType, enabled: Boolean? = null, token: String? = null, extraValue: String? = null) {
        _ui.update { state ->
            val old = state.connectors[type] ?: ConnectorConfig(type)
            val updated = old.copy(enabled = enabled ?: old.enabled, token = token ?: old.token, extraValue = extraValue ?: old.extraValue)
            connectorPrefs.edit()
                .putBoolean("${type.id}_enabled", updated.enabled)
                .putString("${type.id}_token", updated.token.trim())
                .putString("${type.id}_extra", updated.extraValue.trim())
                .apply()
            state.copy(connectors = state.connectors + (type to updated))
        }
        autoSyncIfConnected()
    }

    fun testConnector(type: ConnectorType) {
        val cfg = _ui.value.connectors[type] ?: ConnectorConfig(type)
        viewModelScope.launch {
            _ui.update { it.copy(connectors = it.connectors + (type to cfg.copy(isTesting = true, status = "Testing..."))) }
            connectorClient.testConnector(cfg)
                .onSuccess { msg ->
                    _ui.update {
                        it.copy(
                            connectors = it.connectors + (type to cfg.copy(enabled = true, isTesting = false, status = msg)),
                            statusLine = "${type.title}: $msg"
                        )
                    }
                    autoSyncIfConnected()
                }
                .onFailure { err ->
                    _ui.update {
                        it.copy(
                            connectors = it.connectors + (type to cfg.copy(isTesting = false, status = "Error: ${err.message}")),
                            statusLine = "${type.title} test failed"
                        )
                    }
                }
        }
    }



    private fun makeSessionTitle(msgs: List<ChatEntry>): String {
        val firstUser = msgs.firstOrNull { it.role == "user" }?.content?.trim()
        return if (!firstUser.isNullOrBlank()) firstUser.replace("\n", " ").take(38) else "Saved Chat"
    }

    private fun archiveCurrentChatIfNeeded(state: TrainerUiState): List<ChatSession> {
        val hasReal = state.messages.any { it.role == "user" || it.role.startsWith("model_") }
        if (!hasReal) return state.chatSessions
        val updatedSession = ChatSession(
            id = state.activeSessionId,
            title = makeSessionTitle(state.messages),
            updatedAt = System.currentTimeMillis(),
            messages = state.messages
        )
        return (listOf(updatedSession) + state.chatSessions.filterNot { it.id == state.activeSessionId }).take(40)
    }

    fun newChat() {
        val snap = _ui.value
        val archived = archiveCurrentChatIfNeeded(snap)
        prefs.saveChatSessions(archived)
        val fresh = listOf(
            ChatEntry(
                role = "system",
                badge = "NEW CHAT",
                content = "Ready. Type a task, attach files/images, or open Linux Sandbox below."
            )
        )
        prefs.saveChatHistory(fresh)
        _ui.update {
            it.copy(
                chatSessions = archived,
                activeSessionId = java.util.UUID.randomUUID().toString(),
                messages = fresh,
                statusLine = "New chat started (${archived.size} saved)"
            )
        }
    }

    fun switchChat(sessionId: String) {
        val snap = _ui.value
        val target = snap.chatSessions.firstOrNull { it.id == sessionId } ?: return
        val archived = archiveCurrentChatIfNeeded(snap)
        prefs.saveChatSessions(archived)
        prefs.saveChatHistory(target.messages)
        _ui.update {
            it.copy(
                chatSessions = archived,
                activeSessionId = target.id,
                messages = target.messages,
                statusLine = "Opened: ${target.title}"
            )
        }
    }

    fun deleteChat(sessionId: String) {
        val updated = _ui.value.chatSessions.filterNot { it.id == sessionId }
        prefs.saveChatSessions(updated)
        _ui.update { it.copy(chatSessions = updated, statusLine = "Chat deleted") }
    }

    private fun shortenError(raw: String?): String {
        if (raw.isNullOrBlank()) return "Request failed."
        val flat = raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        return when {
            flat.contains("401") || flat.contains("invalid", ignoreCase = true) && flat.contains("key", ignoreCase = true) -> "Invalid API key (HTTP 401)"
            flat.contains("403") -> "Access denied (HTTP 403)"
            flat.contains("404") -> "Model or URL not found (HTTP 404)"
            flat.contains("429") || flat.contains("rate limit", ignoreCase = true) -> "Rate limit reached (HTTP 429)"
            flat.contains("timeout", ignoreCase = true) || flat.contains("timed out", ignoreCase = true) -> "Timed out — check network or provider"
            flat.contains("ECONNREFUSED") || flat.contains("Failed to connect", ignoreCase = true) -> "Connection refused — check URL/key"
            flat.contains("No configured provider", ignoreCase = true) -> "Add an API key in Models tab first"
            else -> if (flat.length > 105) flat.take(102) + "..." else flat
        }
    }



    fun deleteCustomCodeModel(id: String) {
        val next = _ui.value.customCodeModels.filterNot { it.id == id }
        prefs.saveCustomCodeModels(next)
        _ui.update { it.copy(customCodeModels = next, statusLine = "Removed pasted code model") }
    }

    fun selectCustomCodeModel(isSlotA: Boolean, item: CustomCodeModel) {
        val prov = ProviderType.entries.firstOrNull { it.id == item.providerId } ?: ProviderType.CUSTOM
        updateProviderField(prov, apiKey = item.apiKey, baseUrl = item.baseUrl)
        updateModelSlot(isSlotA, prov, item.modelId)
    }

    fun removeProvider(type: ProviderType) {
        prefs.clearProvider(type)
        val blank = ProviderConfig(type = type, statusMessage = "Removed")
        _ui.update { st ->
            val nextA = if (st.modelA.provider == type) ModelSlot("Model A · Implementer", ProviderType.NVIDIA, "qwen/qwen2.5-coder-32b-instruct") else st.modelA
            val nextB = if (st.modelB.provider == type) ModelSlot("Model B · Verifier", ProviderType.GROQ, "deepseek-r1-distill-llama-70b") else st.modelB
            prefs.saveSlot("slot_a", nextA)
            prefs.saveSlot("slot_b", nextB)
            st.copy(
                providers = st.providers + (type to blank),
                modelA = nextA,
                modelB = nextB,
                statusLine = "Removed ${type.displayName}"
            )
        }
        autoSyncIfConnected()
    }

    fun scanAppNow() {
        appendMessage(ChatEntry(role = "tool", badge = "FULL APP SCAN", content = buildFullAppScanReport()))
    }

    fun syncAllConnectors() {
        viewModelScope.launch {
            _ui.update { it.copy(connectorSyncSummary = "Syncing all connected apps...", statusLine = "Syncing connected apps...") }
            val current = _ui.value.connectors
            var okCount = 0
            var failCount = 0
            val updates = mutableMapOf<ConnectorType, ConnectorConfig>()

            for (type in ConnectorType.entries) {
                val cfg = current[type] ?: ConnectorConfig(type)
                val hasData = cfg.token.isNotBlank() || cfg.extraValue.isNotBlank()
                if (!hasData && !cfg.enabled) {
                    updates[type] = cfg
                    continue
                }
                val res = connectorClient.testConnector(cfg)
                res.onSuccess { msg ->
                    okCount++
                    updates[type] = cfg.copy(enabled = true, isTesting = false, status = msg)
                }.onFailure { err ->
                    failCount++
                    updates[type] = cfg.copy(isTesting = false, status = "Error: ${err.message}")
                }
            }

            val driveConnected = _ui.value.drive.connected
            if (driveConnected) {
                okCount++
                autoSyncIfConnected()
            }

            val summary = if (okCount == 0 && failCount == 0) {
                "No apps configured yet — add a token or URL below."
            } else {
                "Synced $okCount app(s)" + (if (failCount > 0) " · $failCount failed" else "")
            }
            _ui.update {
                it.copy(
                    connectors = it.connectors + updates,
                    connectorSyncSummary = summary,
                    statusLine = summary
                )
            }
        }
    }

    private fun buildFullAppScanReport(): String {
        val snap = _ui.value
        val activeProviders = snap.providers.values.filter { it.isConfigured }
        val connectedApps = snap.connectors.values.filter { it.enabled || it.token.isNotBlank() || it.extraValue.isNotBlank() }
        val memorySummary = memoryManager.loadAll().entries.joinToString("\n") { (name, content) ->
            "- ${name} (${content.length} chars)"
        }.ifBlank { "- (empty)" }
        val providerSummary = activeProviders.joinToString("\n") { p ->
            "- ${p.type.displayName}: ${p.fetchedModels.size} model(s) synced"
        }.ifBlank { "- None configured yet (paste any API key or curl in Terminal/Chat)" }
        val appSummary = connectedApps.joinToString("\n") { c ->
            "- ${c.type.title}: ${c.status}" + (if (c.extraValue.isNotBlank()) " [${c.extraValue}]" else "")
        }.ifBlank { "- No external connectors configured yet" }
        return buildString {
            appendLine("=== FULL MODEL TRAINER APP SCAN ===")
            appendLine("Theme: Pure White Light Theme (v9.0)")
            appendLine("Signed-in Agent Account: ${snap.auth.email.ifBlank { "not signed in" }}")
            appendLine("Active Model A: ${snap.modelA.provider.displayName} / ${snap.modelA.modelId}")
            appendLine("Active Model B: ${snap.modelB.provider.displayName} / ${snap.modelB.modelId}")
            appendLine("Dual Mode: ${snap.dualMode.name} | Free Fallback: ${snap.autoFallback} | Agent Tools: ${snap.autoTools}")
            appendLine("Google Drive: ${if (snap.drive.connected) "CONNECTED (${snap.drive.lastSyncLabel})" else "NOT CONNECTED"}")
            appendLine("Live Computer URL: ${snap.lastComputerUrl}")
            appendLine("Chat Messages Stored: ${snap.messages.size}")
            appendLine("\nConfigured AI Providers:")
            appendLine(providerSummary)
            appendLine("\nConnected Apps:")
            appendLine(appSummary)
            appendLine("\nLiving Memory Files:")
            appendLine(memorySummary)
            appendLine("\nRecent Shell Commands (${snap.shellHistory.size}):")
            snap.shellHistory.takeLast(5).forEach { s ->
                appendLine("- [${s.modeLabel} exit=${s.exitCode}] $ ${s.command}")
            }
        }.toString()
    }

    private fun buildAgentCapabilitiesPrompt(): String {
        val snap = _ui.value
        val connected = snap.connectors.values.filter { it.enabled || it.token.isNotBlank() || it.extraValue.isNotBlank() }
        val connLine = if (connected.isEmpty()) "none" else connected.joinToString(", ") { "${it.type.title} (${it.status})" }
        return """

[FULL APP AGENT CONTROL ENABLED]
You can control the entire Model Trainer app using these exact tags:
- [[SCAN_APP]] -> Scan all providers, models, connected apps, Drive, memory files, shell logs & live browser URL.
- [[SYNC_APPS]] -> Live-sync all configured connected apps now.
- [[COLAB]]python_code[[/COLAB]] -> Run Python/training code directly on the connected Google Colab GPU bridge (or auto-export .ipynb & open Colab in Live Computer).
- [[SHELL]]bash_command[[/SHELL]] -> Execute inside the embedded PRoot + Alpine Linux shell.
- [[BROWSER]]https://url[[/BROWSER]] -> Open and drive the in-app Chrome-like browser & Live Computer preview.
- [[NAVIGATE]]trainer|shell|browser|connect|models|memory[[/NAVIGATE]] -> Switch the app screen.
Current Connected Apps: $connLine
Current Google Drive: ${if (snap.drive.connected) "CONNECTED" else "DISCONNECTED"}
Current Live Computer URL: ${snap.lastComputerUrl}
""".trimIndent()
    }

    fun setShowDriveDialog(show: Boolean) {
        if (!show) prefs.saveDrivePopupDismissed(true)
        _ui.update { it.copy(showDrivePopup = show) }
    }

    fun setDriveOnlyMode(enabled: Boolean) {
        _ui.update { it.copy(drive = it.drive.copy(driveOnlyMode = enabled)) }
    }

    fun getDriveOAuthUrl(clientId: String): String = driveSync.buildOAuthUrl(clientId)

    fun connectGoogleDrive(token: String, clientId: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(drive = it.drive.copy(isSyncing = true, lastSyncLabel = "Verifying..."), statusLine = "Connecting Google Drive...") }
            driveSync.verifyAndEnsureFolder(clean)
                .onSuccess { (email, folderId) ->
                    prefs.saveDrivePopupDismissed(true)
                    _ui.update {
                        it.copy(
                            drive = it.drive.copy(
                                connected = true,
                                accessToken = clean,
                                oauthClientId = clientId.trim(),
                                userEmail = email,
                                folderId = folderId,
                                isSyncing = false,
                                lastSyncLabel = "Connected ($email)"
                            ),
                            showDrivePopup = false,
                            statusLine = "Drive connected (chat preserved)"
                        )
                    }
                    syncAllToDriveNow()
                }
                .onFailure { err ->
                    _ui.update {
                        it.copy(
                            drive = it.drive.copy(isSyncing = false, lastSyncLabel = "Error: ${err.message}"),
                            statusLine = "Drive auth failed"
                        )
                    }
                }
        }
    }

    fun disconnectGoogleDrive() {
        _ui.update { it.copy(drive = DriveSyncState(), statusLine = "Google Drive disconnected (chat kept)") }
    }

    fun syncAllToDriveNow() {
        val snap = _ui.value
        if (!snap.drive.connected || snap.drive.accessToken.isBlank() || snap.drive.folderId.isBlank()) return
        viewModelScope.launch {
            _ui.update { it.copy(drive = it.drive.copy(isSyncing = true)) }
            val chatJson = JSONArray().apply {
                snap.messages.forEach { m ->
                    put(JSONObject().put("role", m.role).put("badge", m.badge).put("content", m.content).put("latencyMs", m.latencyMs))
                }
            }.toString(2)
            val shellJson = JSONArray().apply {
                snap.shellHistory.forEach { s ->
                    put(JSONObject().put("mode", s.modeLabel).put("cmd", s.command).put("out", s.output).put("exit", s.exitCode).put("ms", s.elapsedMs))
                }
            }.toString(2)
            val configJson = JSONObject()
                .put("modelA", JSONObject().put("provider", snap.modelA.provider.id).put("model", snap.modelA.modelId))
                .put("modelB", JSONObject().put("provider", snap.modelB.provider.id).put("model", snap.modelB.modelId))
                .put("dualMode", snap.dualMode.name)
                .put("temperature", snap.temperature)
                .toString(2)
            val connJson = JSONObject().apply {
                snap.connectors.forEach { (type, cfg) ->
                    put(type.id, JSONObject().put("enabled", cfg.enabled).put("extra", cfg.extraValue).put("status", cfg.status))
                }
            }.toString(2)
            val memoryBundle = JSONObject().apply {
                snap.memoryFiles.forEach { (k, v) -> put(k, v) }
            }.toString(2)

            val t = snap.drive.accessToken
            val f = snap.drive.folderId
            val okChat = driveSync.uploadJsonFile(t, f, "model_trainer_chats.json", chatJson).isSuccess
            val okShell = driveSync.uploadJsonFile(t, f, "model_trainer_shell_logs.json", shellJson).isSuccess
            val okCfg = driveSync.uploadJsonFile(t, f, "model_trainer_config.json", configJson).isSuccess
            val okConn = driveSync.uploadJsonFile(t, f, "model_trainer_connectors.json", connJson).isSuccess
            val okMem = driveSync.uploadJsonFile(t, f, "model_trainer_memory_md.json", memoryBundle).isSuccess
            val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            _ui.update {
                it.copy(
                    drive = it.drive.copy(
                        isSyncing = false,
                        lastSyncLabel = if (okChat && okShell && okCfg && okConn && okMem) "Synced to Drive at $stamp" else "Partial sync at $stamp"
                    )
                )
            }
        }
    }

    private fun autoSyncIfConnected() {
        if (_ui.value.drive.connected) syncAllToDriveNow()
    }

    fun updateProviderField(type: ProviderType, apiKey: String? = null, accountId: String? = null, baseUrl: String? = null) {
        _ui.update { state ->
            val old = state.providers[type] ?: ProviderConfig(type)
            val updated = old.copy(apiKey = apiKey ?: old.apiKey, accountId = accountId ?: old.accountId, baseUrl = baseUrl ?: old.baseUrl)
            prefs.saveProvider(updated)
            state.copy(providers = state.providers + (type to updated))
        }
    }

    fun fetchModels(type: ProviderType) {
        val cfg = _ui.value.providers[type] ?: ProviderConfig(type)
        viewModelScope.launch {
            _ui.update { it.copy(isFetchingProvider = type, statusLine = "Fetching ${type.displayName}...") }
            client.fetchModels(cfg)
                .onSuccess { list ->
                    val updated = cfg.copy(fetchedModels = list, statusMessage = "Loaded ${list.size} models")
                    prefs.saveProvider(updated)
                    _ui.update { state ->
                        state.copy(providers = state.providers + (type to updated), isFetchingProvider = null, statusLine = "${type.displayName}: ${list.size} models synced")
                    }
                }
                .onFailure { err ->
                    val updated = cfg.copy(statusMessage = "Error: ${err.message}")
                    _ui.update { state ->
                        state.copy(providers = state.providers + (type to updated), isFetchingProvider = null, statusLine = "Fetch failed")
                    }
                }
        }
    }

    fun syncAllConfiguredModels() {
        val configured = _ui.value.providers.values.filter { it.apiKey.isNotBlank() || (it.type.needsAccountId && it.accountId.isNotBlank()) }
        if (configured.isEmpty()) {
            _ui.update { it.copy(statusLine = "Add at least 1 API key (or paste in Shell!)") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isSyncingAllModels = true, statusLine = "Syncing ${configured.size} providers...") }
            var totalModels = 0
            val results = configured.map { cfg -> async { cfg.type to client.fetchModels(cfg) } }.awaitAll()
            _ui.update { state ->
                val map = state.providers.toMutableMap()
                results.forEach { (type, res) ->
                    val old = map[type] ?: ProviderConfig(type)
                    val updated = res.fold(
                        onSuccess = { list -> totalModels += list.size; old.copy(fetchedModels = list, statusMessage = "Synced ${list.size} models") },
                        onFailure = { err -> old.copy(statusMessage = "Error: ${err.message}") }
                    )
                    prefs.saveProvider(updated)
                    map[type] = updated
                }
                state.copy(providers = map, isSyncingAllModels = false, statusLine = "Synced $totalModels models total")
            }
        }
    }

    fun setDualMode(mode: DualMode) {
        prefs.saveDualMode(mode)
        _ui.update { it.copy(dualMode = mode, statusLine = "Mode: ${mode.name}") }
        autoSyncIfConnected()
    }

    fun updateModelSlot(isSlotA: Boolean, provider: ProviderType, modelId: String) {
        if (isSlotA) {
            val slot = ModelSlot("Model A · Implementer", provider, modelId)
            prefs.saveSlot("slot_a", slot)
            _ui.update { it.copy(modelA = slot, statusLine = "Model A → ${provider.displayName} · $modelId") }
        } else {
            val slot = ModelSlot("Model B · Verifier", provider, modelId)
            prefs.saveSlot("slot_b", slot)
            _ui.update { it.copy(modelB = slot, statusLine = "Model B → ${provider.displayName} · $modelId") }
        }
        autoSyncIfConnected()
    }

    fun applyPermanentModel(isSlotA: Boolean, profile: PermanentModelProfile, provider: ProviderType) {
        updateModelSlot(isSlotA, provider, profile.modelFor(provider))
    }

    fun updateSystemPrompt(prompt: String) {
        prefs.saveSystemPrompt(prompt)
        _ui.update { it.copy(systemPrompt = prompt) }
    }

    fun updateTemperature(value: Float) {
        prefs.saveTemperature(value)
        _ui.update { it.copy(temperature = value) }
    }

    private fun buildConversationHistory(): List<Pair<String, String>> {
        return _ui.value.messages
            .filter { it.role == "user" || it.role == "model_a" || it.role == "model_b" || it.role == "tool" }
            .takeLast(10)
            .map {
                val role = if (it.role == "model_a" || it.role == "model_b") "assistant" else "user"
                role to it.content.take(2500)
            }
    }

    private suspend fun callWithFallback(
        primary: ModelSlot,
        systemPrompt: String,
        conversation: List<Pair<String, String>>,
        temperature: Float,
        imageUrls: List<String> = emptyList()
    ): Triple<String, Long, String> {
        val snap = _ui.value
        val candidates = buildList {
            if (snap.providers[primary.provider]?.isConfigured == true) add(primary.provider to primary.modelId)
            if (snap.autoFallback) {
                FREE_MODELS_CATALOG.forEach { entry ->
                    val cfg = snap.providers[entry.provider]
                    if (cfg?.isConfigured == true && !entry.provider.keyOptional && (entry.provider != primary.provider || entry.modelId != primary.modelId)) {
                        add(entry.provider to entry.modelId)
                    }
                }
            }
        }.distinct()

        var lastError = "No API key added yet. Open Models tab or paste an API key (nvapi-, gsk_, sk-or-...) in Shell."
        for ((idx, pair) in candidates.withIndex()) {
            val (prov, modelId) = pair
            val cfg = snap.providers[prov] ?: ProviderConfig(prov)
            val res = client.chatCompletion(cfg, modelId, systemPrompt, conversation, imageUrls, temperature)
            if (res.isSuccess) {
                val (txt, ms) = res.getOrThrow()
                val label = if (idx == 0) "${prov.displayName} · ${ms}ms" else "FALLBACK → ${prov.displayName} ($modelId) · ${ms}ms"
                return Triple(txt, ms, label)
            } else {
                lastError = "${prov.displayName} ($modelId): ${res.exceptionOrNull()?.message}"
            }
        }
        error(lastError)
    }

    private suspend fun processAutonomousTools(text: String) {
        if (!_ui.value.autoTools) return

        // 1. Run Python training code directly on linked Google Colab GPU bridge if present
        val colabCfg = _ui.value.connectors[ConnectorType.COLAB_TUNNEL]
        val pyBlockRegex = Regex("```python\\s*([\\s\\S]*?)```")
        if (colabCfg != null && colabCfg.extraValue.isNotBlank() && colabCfg.enabled) {
            val pyMatch = pyBlockRegex.find(text)
            if (pyMatch != null) {
                val pyCode = pyMatch.groupValues[1].trim()
                val res = colabExecutor.runRemotePython(colabCfg.extraValue, colabCfg.token, pyCode)
                res.onSuccess { out ->
                    appendMessage(ChatEntry(role = "tool", badge = "COLAB GPU EXECUTED", content = out.take(2200)))
                }.onFailure { err ->
                    appendMessage(ChatEntry(role = "tool", badge = "COLAB BRIDGE ERROR", content = shortenError(err.message)))
                }
            }
        }

        // 2. Auto-upload generated training notebook to Google Drive if connected
        val drive = _ui.value.drive
        if (drive.connected && drive.folderId.isNotBlank()) {
            val pyMatch = pyBlockRegex.find(text)
            if (pyMatch != null) {
                val nbJson = colabExecutor.buildNotebookJson("model_trainer_job.ipynb", pyMatch.groupValues[1].trim())
                driveSync.uploadJsonFile(drive.accessToken, drive.folderId, "model_trainer_job.ipynb", nbJson)
                    .onSuccess {
                        appendMessage(ChatEntry(role = "tool", badge = "DRIVE NOTEBOOK SAVED", content = "Saved ModelTrainer/model_trainer_job.ipynb — ready to open directly in Google Colab."))
                    }
            }
        }

        // 3. Autonomous Alpine/PRoot shell execution
        val shellRegex = Regex("\\[\\[SHELL\\]\\]([\\s\\S]*?)\\[\\[/SHELL\\]\\]")
        for (match in shellRegex.findAll(text)) {
            val cmd = match.groupValues[1].trim()
            if (cmd.isNotEmpty()) {
                val entry = executeShellSync(cmd)
                appendMessage(
                    ChatEntry(
                        role = "tool",
                        badge = "AUTO TOOL · ${entry.modeLabel} (EXIT ${entry.exitCode})",
                        content = "$ ${entry.command}\n${entry.output.take(1500)}"
                    )
                )
            }
        }

        // 4. Autonomous Secure Browser launch
        val browserRegex = Regex("\\[\\[BROWSER\\]\\](https?://[^\\s\\]]+)\\[\\[/BROWSER\\]\\]")
        val urlMatch = browserRegex.find(text)
        if (urlMatch != null) {
            val url = urlMatch.groupValues[1].trim()
            appendMessage(ChatEntry(role = "tool", badge = "AUTO TOOL · SECURE BROWSER", content = "Opened: $url"))
            _ui.update { it.copy(pendingBrowserUrl = url, lastComputerUrl = url) }
        }
        // 5. Direct [[COLAB]] execution hook (runs on Colab Bridge or auto-opens Colab + exports .ipynb)
        val colabTagRegex = Regex("\\[\\[COLAB\\]\\]([\\s\\S]*?)\\[\\[/COLAB\\]\\]")
        for (match in colabTagRegex.findAll(text)) {
            val code = match.groupValues[1].trim()
            if (code.isEmpty()) continue
            val cCfg = _ui.value.connectors[ConnectorType.COLAB_TUNNEL]
            if (cCfg != null && cCfg.extraValue.isNotBlank()) {
                val res = colabExecutor.runRemotePython(cCfg.extraValue, cCfg.token, code)
                res.onSuccess { out ->
                    appendMessage(ChatEntry(role = "tool", badge = "COLAB SESSION EXECUTED", content = out.take(2200)))
                }.onFailure { err ->
                    appendMessage(ChatEntry(role = "tool", badge = "COLAB BRIDGE ERROR", content = shortenError(err.message)))
                }
            } else {
                val nbJson = colabExecutor.buildNotebookJson("model_trainer_job.ipynb", code)
                val drv = _ui.value.drive
                if (drv.connected && drv.folderId.isNotBlank()) {
                    driveSync.uploadJsonFile(drv.accessToken, drv.folderId, "model_trainer_job.ipynb", nbJson)
                }
                _ui.update { it.copy(pendingBrowserUrl = "https://colab.research.google.com", lastComputerUrl = "https://colab.research.google.com") }
                appendMessage(
                    ChatEntry(
                        role = "tool",
                        badge = "COLAB SESSION READY",
                        content = "Opened Google Colab in Live Computer. Paste your Colab Bridge URL in Connect -> Google Colab Tunnel for silent remote GPU runs."
                    )
                )
            }
        }

        // 6. Full app scan hook [[SCAN_APP]]
        if (text.contains("[[SCAN_APP]]")) {
            val report = buildFullAppScanReport()
            appendMessage(ChatEntry(role = "tool", badge = "FULL APP SCAN", content = report))
        }

        // 7. Live sync connected apps hook [[SYNC_APPS]]
        if (text.contains("[[SYNC_APPS]]")) {
            syncAllConnectors()
            appendMessage(ChatEntry(role = "tool", badge = "CONNECTORS SYNC", content = "Triggered live sync across all connected apps."))
        }

        // 8. App navigation hook [[NAVIGATE]]
        val navRegex = Regex("\\[\\[NAVIGATE\\]\\]\\s*([a-zA-Z]+)\\s*\\[\\[/NAVIGATE\\]\\]")
        navRegex.find(text)?.let { m ->
            when (m.groupValues[1].lowercase()) {
                "trainer", "chat" -> _ui.update { it.copy(pendingTabIndex = 0) }
                "shell", "terminal" -> _ui.update { it.copy(pendingTabIndex = 1) }
                "browser", "chrome" -> _ui.update { it.copy(pendingTabIndex = 2) }
                "connect", "connectors", "apps" -> _ui.update { it.copy(pendingTabIndex = 3) }
                "models", "settings" -> _ui.update { it.copy(pendingTabIndex = 4) }
                "memory" -> _ui.update { it.copy(pendingOpenMemory = true) }
            }
        }
    }

    fun sendPrompt(rawText: String, attachments: List<ChatAttachment> = emptyList()) {
        val textAttachments = attachments.filter { !it.isImage }.joinToString("\n\n") { "FILE: ${it.name}\n```\n${it.textContent.take(6000)}\n```" }
        val imageUrls = attachments.filter { it.isImage }.map { it.base64DataUrl }
        val prompt = listOf(rawText.trim(), textAttachments).filter { it.isNotBlank() }.joinToString("\n\n")
        if ((prompt.isEmpty() && imageUrls.isEmpty()) || _ui.value.isGenerating) return

        inspectAndAutoFetchKeysFromText(prompt)

        val snap = _ui.value
        val memoryBlock = memoryManager.buildPromptContext()
        appendMessage(ChatEntry(role = "user", badge = "YOU", content = rawText.trim().ifBlank { "Analyze attached media/files." }, attachmentNames = attachments.map { it.name }))
        val history = buildConversationHistory()
        _ui.update {
            it.copy(
                isGenerating = true,
                statusLine = if (snap.dualMode == DualMode.PARALLEL) "Running A + B in parallel..." else "Running ${snap.modelA.modelId}..."
            )
        }

        viewModelScope.launch {
            val sysA = snap.systemPrompt + memoryBlock + "\n[ROLE: MODEL A · EXECUTOR] Deliver complete runnable ```python``` training code ready for automatic Colab GPU execution."
            when (snap.dualMode) {
                DualMode.PARALLEL -> {
                    val sysB = snap.systemPrompt + memoryBlock + "\n[ROLE: MODEL B · OPTIMIZER] Verify VRAM/CUDA safety and return concrete fixes."
                    val defA = async { runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature, imageUrls) } }
                    val defB = async { runCatching { callWithFallback(snap.modelB, sysB, history, snap.temperature, imageUrls) } }
                    val rA = defA.await()
                    val rB = defB.await()
                    rA.fold(
                        onSuccess = { (txt, ms, badge) ->
                            appendMessage(ChatEntry(role = "model_a", badge = "A · $badge", content = txt, latencyMs = ms))
                            processAutonomousTools(txt)
                        },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = shortenError(err.message))) }
                    )
                    rB.fold(
                        onSuccess = { (txt, ms, badge) -> appendMessage(ChatEntry(role = "model_b", badge = "B · $badge", content = txt, latencyMs = ms)) },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL B ERROR", content = shortenError(err.message))) }
                    )
                    _ui.update { it.copy(isGenerating = false, statusLine = "Parallel complete") }
                }
                DualMode.SINGLE -> {
                    val rA = runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature, imageUrls) }
                    rA.fold(
                        onSuccess = { (txt, ms, badge) ->
                            appendMessage(ChatEntry(role = "model_a", badge = "A · $badge", content = txt, latencyMs = ms))
                            processAutonomousTools(txt)
                        },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = shortenError(err.message))) }
                    )
                    _ui.update { it.copy(isGenerating = false, statusLine = "Ready") }
                }
                DualMode.VERIFY -> {
                    val rA = runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature, imageUrls) }
                    val (txtA, msA, badgeA) = rA.getOrElse { err ->
                        appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = shortenError(err.message)))
                        _ui.update { it.copy(isGenerating = false, statusLine = "Model A error") }
                        return@launch
                    }
                    appendMessage(ChatEntry(role = "model_a", badge = "A · $badgeA", content = txtA, latencyMs = msA))
                    processAutonomousTools(txtA)
                    _ui.update { it.copy(statusLine = "Verifying with Model B...") }
                    val sysB = snap.systemPrompt + memoryBlock + "\n[ROLE: MODEL B · VERIFIER] Audit Model A strictly for Colab/VRAM bugs."
                    val rB = runCatching { callWithFallback(snap.modelB, sysB, listOf("user" to "TASK:\n$prompt\n\nMODEL A:\n$txtA"), 0.1f) }
                    rB.fold(
                        onSuccess = { (txtB, msB, badgeB) -> appendMessage(ChatEntry(role = "model_b", badge = "B · VERIFY · $badgeB", content = txtB, latencyMs = msB)) },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL B ERROR", content = err.message ?: "Verify failed")) }
                    )
                    _ui.update { it.copy(isGenerating = false, statusLine = "Verify pass complete") }
                }
            }
            autoSyncIfConnected()
        }
    }

    fun clearChat() {
        val cleared = listOf(ChatEntry(role = "system", badge = "NEW CHAT", content = "Previous chat cleared. Ready for your next Colab training job."))
        prefs.saveChatHistory(cleared)
        _ui.update { it.copy(messages = cleared, statusLine = "Ready") }
        autoSyncIfConnected()
    }

    private fun looksLikePython(code: String): Boolean {
        val t = code.trimStart()
        return t.startsWith("import ") || t.startsWith("from ") || t.startsWith("def ") ||
            t.startsWith("class ") || t.startsWith("print(") || t.startsWith("torch.") || t.contains("import torch")
    }

    private suspend fun executeShellSync(rawCommand: String): ShellEntry = withContext(Dispatchers.IO) {
        val cmd = rawCommand.trimEnd()
        val isPython = looksLikePython(cmd)
        val wantAlpine = _ui.value.useAlpineSandbox && alpine.isInstalled() && alpine.hasProotBinary()
        val modeLabel = when {
            wantAlpine && isPython -> "ALPINE PY"
            wantAlpine -> "ALPINE PROOT"
            isPython -> "ANDROID PY"
            else -> "ANDROID SH"
        }
        val started = System.currentTimeMillis()
        val entry = runCatching {
            val process = if (wantAlpine) {
                val scriptFile = File(cacheDir, "mt_alpine.sh")
                val wrapped = if (isPython) {
                    val pyFile = File(cacheDir, "mt_run.py")
                    pyFile.writeText(cmd)
                    "if command -v python3 >/dev/null 2>&1; then python3 /tmp/mt_run.py; else echo 'python3 not installed yet. Run: apk add python3 py3-pip'; exit 127; fi"
                } else cmd
                alpine.buildProotProcess(wrapped, memoryManager.memoryDir, scriptFile)
            } else {
                if (isPython) {
                    val scriptFile = File(cacheDir, "mt_run.py")
                    scriptFile.writeText(cmd)
                    ProcessBuilder("/system/bin/sh", "-c", "python3 '${scriptFile.absolutePath}'")
                } else {
                    val scriptFile = File(cacheDir, "mt_run.sh")
                    scriptFile.writeText(cmd)
                    ProcessBuilder("/system/bin/sh", scriptFile.absolutePath)
                }.redirectErrorStream(true).start()
            }

            activeShellProcess = process
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append('\n')
                    if (sb.length < 24000) _ui.update { st -> st.copy(liveShellOutput = sb.toString()) }
                }
            }
            val code = process.waitFor()
            activeShellProcess = null
            ShellEntry(command = cmd, output = sb.toString().ifBlank { "(no output)" }, exitCode = code, elapsedMs = System.currentTimeMillis() - started, modeLabel = modeLabel)
        }.getOrElse { err ->
            activeShellProcess = null
            ShellEntry(command = cmd, output = "Execution error: ${err.message}", exitCode = -1, elapsedMs = System.currentTimeMillis() - started, modeLabel = modeLabel)
        }
        _ui.update { it.copy(shellHistory = listOf(entry) + it.shellHistory) }
        entry
    }

    fun runShellCommand(rawCommand: String) {
        if (rawCommand.isBlank() || _ui.value.isRunningShell) return
        _ui.update { it.copy(isRunningShell = true, liveShellOutput = "", statusLine = "Running command...") }
        activeShellJob = viewModelScope.launch {
            val entry = executeShellSync(rawCommand)
            _ui.update {
                it.copy(
                    isRunningShell = false,
                    liveShellOutput = "",
                    statusLine = "${entry.modeLabel} exit ${entry.exitCode} (${entry.elapsedMs}ms)"
                )
            }
            autoSyncIfConnected()
        }
    }

    fun stopShellCommand() {
        activeShellProcess?.destroyForcibly()
        activeShellProcess = null
        activeShellJob?.cancel()
        activeShellJob = null
        _ui.update { it.copy(isRunningShell = false, liveShellOutput = "", statusLine = "Shell stopped") }
    }

    fun clearShell() {
        _ui.update { it.copy(shellHistory = emptyList(), liveShellOutput = "", statusLine = "Shell cleared") }
        autoSyncIfConnected()
    }
}
