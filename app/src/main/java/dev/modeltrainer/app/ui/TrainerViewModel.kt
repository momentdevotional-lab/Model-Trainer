package dev.modeltrainer.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.modeltrainer.app.data.AlpineSandboxManager
import dev.modeltrainer.app.data.AppPreferences
import dev.modeltrainer.app.data.AuthState
import dev.modeltrainer.app.data.ChatEntry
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
    val shellHistory: List<ShellEntry> = emptyList(),
    val useAlpineSandbox: Boolean = true,
    val alpineReady: Boolean = false,
    val alpineStatus: String = "Alpine sandbox initializing...",
    val drive: DriveSyncState = DriveSyncState(),
    val showDrivePopup: Boolean = false,
    val pendingBrowserUrl: String? = null,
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
                if (!d.suggestedModel.isNullOrBlank()) {
                    updateModelSlot(true, d.provider, d.suggestedModel)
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
        temperature: Float
    ): Triple<String, Long, String> {
        val snap = _ui.value
        val candidates = buildList {
            add(primary.provider to primary.modelId)
            if (snap.autoFallback) {
                FREE_MODELS_CATALOG.forEach { entry ->
                    val cfg = snap.providers[entry.provider]
                    if (cfg?.isConfigured == true && (entry.provider != primary.provider || entry.modelId != primary.modelId)) {
                        add(entry.provider to entry.modelId)
                    }
                }
            }
        }.distinct()

        var lastError = "No configured providers available."
        for ((idx, pair) in candidates.withIndex()) {
            val (prov, modelId) = pair
            val cfg = snap.providers[prov] ?: ProviderConfig(prov)
            val res = client.chatCompletion(cfg, modelId, systemPrompt, conversation, temperature)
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
                    appendMessage(ChatEntry(role = "tool", badge = "COLAB BRIDGE ERROR", content = err.message ?: "Failed"))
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
            _ui.update { it.copy(pendingBrowserUrl = url) }
        }
    }

    fun sendPrompt(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _ui.value.isGenerating) return

        inspectAndAutoFetchKeysFromText(prompt)

        val snap = _ui.value
        val memoryBlock = memoryManager.buildPromptContext()
        appendMessage(ChatEntry(role = "user", badge = "YOU", content = prompt))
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
                    val defA = async { runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature) } }
                    val defB = async { runCatching { callWithFallback(snap.modelB, sysB, history, snap.temperature) } }
                    val rA = defA.await()
                    val rB = defB.await()
                    rA.fold(
                        onSuccess = { (txt, ms, badge) ->
                            appendMessage(ChatEntry(role = "model_a", badge = "A · $badge", content = txt, latencyMs = ms))
                            processAutonomousTools(txt)
                        },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed")) }
                    )
                    rB.fold(
                        onSuccess = { (txt, ms, badge) -> appendMessage(ChatEntry(role = "model_b", badge = "B · $badge", content = txt, latencyMs = ms)) },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL B ERROR", content = err.message ?: "Failed")) }
                    )
                    _ui.update { it.copy(isGenerating = false, statusLine = "Parallel complete") }
                }
                DualMode.SINGLE -> {
                    val rA = runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature) }
                    rA.fold(
                        onSuccess = { (txt, ms, badge) ->
                            appendMessage(ChatEntry(role = "model_a", badge = "A · $badge", content = txt, latencyMs = ms))
                            processAutonomousTools(txt)
                        },
                        onFailure = { err -> appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed")) }
                    )
                    _ui.update { it.copy(isGenerating = false, statusLine = "Ready") }
                }
                DualMode.VERIFY -> {
                    val rA = runCatching { callWithFallback(snap.modelA, sysA, history, snap.temperature) }
                    val (txtA, msA, badgeA) = rA.getOrElse { err ->
                        appendMessage(ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed"))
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
