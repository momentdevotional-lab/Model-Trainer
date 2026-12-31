package dev.modeltrainer.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.modeltrainer.app.data.AppPreferences
import dev.modeltrainer.app.data.ChatEntry
import dev.modeltrainer.app.data.ConnectorClient
import dev.modeltrainer.app.data.ConnectorConfig
import dev.modeltrainer.app.data.ConnectorType
import dev.modeltrainer.app.data.DriveSyncState
import dev.modeltrainer.app.data.DualMode
import dev.modeltrainer.app.data.GoogleDriveSync
import dev.modeltrainer.app.data.ModelSlot
import dev.modeltrainer.app.data.PERMANENT_MODELS
import dev.modeltrainer.app.data.PermanentModelProfile
import dev.modeltrainer.app.data.ProviderClient
import dev.modeltrainer.app.data.ProviderConfig
import dev.modeltrainer.app.data.ProviderType
import dev.modeltrainer.app.data.ShellEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
    val providers: Map<ProviderType, ProviderConfig> = emptyMap(),
    val connectors: Map<ConnectorType, ConnectorConfig> = emptyMap(),
    val modelA: ModelSlot = ModelSlot("Model A · Implementer", ProviderType.NVIDIA, PERMANENT_MODELS[0].modelFor(ProviderType.NVIDIA)),
    val modelB: ModelSlot = ModelSlot("Model B · Verifier", ProviderType.GROQ, PERMANENT_MODELS[1].modelFor(ProviderType.GROQ)),
    val dualMode: DualMode = DualMode.PARALLEL,
    val systemPrompt: String = "",
    val temperature: Float = 0.15f,
    val messages: List<ChatEntry> = listOf(
        ChatEntry(
            role = "system",
            badge = "MODEL TRAINER v4.0",
            content = "38 AI providers + Connectors Hub (Drive, Colab, GitHub, HF, Kaggle, W&B, MCP) + Secure Browser ready. Connect Google Drive to auto-transfer data off your phone."
        )
    ),
    val shellHistory: List<ShellEntry> = emptyList(),
    val drive: DriveSyncState = DriveSyncState(),
    val showDrivePopup: Boolean = true,
    val isGenerating: Boolean = false,
    val isFetchingProvider: ProviderType? = null,
    val isRunningShell: Boolean = false,
    val liveShellOutput: String = "",
    val statusLine: String = "Ready"
)

class TrainerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPreferences(app)
    private val client = ProviderClient()
    private val connectorClient = ConnectorClient()
    private val driveSync = GoogleDriveSync()
    private val cacheDir = app.cacheDir
    private val appContext = app
    private val connectorPrefs = app.getSharedPreferences("model_trainer_connectors", Context.MODE_PRIVATE)

    private var activeShellProcess: Process? = null
    private var activeShellJob: Job? = null

    private val _ui = MutableStateFlow(loadInitialState())
    val ui: StateFlow<TrainerUiState> = _ui.asStateFlow()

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
        return TrainerUiState(
            providers = provMap,
            connectors = connMap,
            modelA = slotA,
            modelB = slotB,
            dualMode = prefs.loadDualMode(),
            systemPrompt = prefs.loadSystemPrompt(),
            temperature = prefs.loadTemperature(),
            showDrivePopup = true
        )
    }

    fun updateConnector(type: ConnectorType, enabled: Boolean? = null, token: String? = null, extraValue: String? = null) {
        _ui.update { state ->
            val old = state.connectors[type] ?: ConnectorConfig(type)
            val updated = old.copy(
                enabled = enabled ?: old.enabled,
                token = token ?: old.token,
                extraValue = extraValue ?: old.extraValue
            )
            if (!state.drive.connected || !state.drive.driveOnlyMode) {
                connectorPrefs.edit()
                    .putBoolean("${type.id}_enabled", updated.enabled)
                    .putString("${type.id}_token", updated.token.trim())
                    .putString("${type.id}_extra", updated.extraValue.trim())
                    .apply()
            }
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
                            statusLine = "Drive connected: $email"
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
        _ui.update { it.copy(drive = DriveSyncState(), statusLine = "Google Drive disconnected") }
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

            val t = snap.drive.accessToken
            val f = snap.drive.folderId
            val okChat = driveSync.uploadJsonFile(t, f, "model_trainer_chats.json", chatJson).isSuccess
            val okShell = driveSync.uploadJsonFile(t, f, "model_trainer_shell_logs.json", shellJson).isSuccess
            val okCfg = driveSync.uploadJsonFile(t, f, "model_trainer_config.json", configJson).isSuccess
            val okConn = driveSync.uploadJsonFile(t, f, "model_trainer_connectors.json", connJson).isSuccess

            val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            if (snap.drive.driveOnlyMode && okChat && okShell && okCfg && okConn) {
                runCatching {
                    File(cacheDir, "mt_run.py").delete()
                    File(cacheDir, "mt_run.sh").delete()
                    appContext.getSharedPreferences("model_trainer_prefs_v2", Context.MODE_PRIVATE)
                        .edit()
                        .remove("chat_backup")
                        .remove("shell_backup")
                        .apply()
                }
            }

            _ui.update {
                it.copy(
                    drive = it.drive.copy(
                        isSyncing = false,
                        lastSyncLabel = if (okChat && okShell && okCfg && okConn) "Synced to Drive at $stamp (mobile cleared)" else "Partial sync at $stamp"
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
            if (!state.drive.connected || !state.drive.driveOnlyMode) prefs.saveProvider(updated)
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
                    if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveProvider(updated)
                    _ui.update { state ->
                        state.copy(providers = state.providers + (type to updated), isFetchingProvider = null, statusLine = "${type.displayName}: ${list.size} models")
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

    fun setDualMode(mode: DualMode) {
        if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveDualMode(mode)
        _ui.update { it.copy(dualMode = mode, statusLine = "Mode: ${mode.name}") }
        autoSyncIfConnected()
    }

    fun updateModelSlot(isSlotA: Boolean, provider: ProviderType, modelId: String) {
        if (isSlotA) {
            val slot = ModelSlot("Model A · Implementer", provider, modelId)
            if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveSlot("slot_a", slot)
            _ui.update { it.copy(modelA = slot) }
        } else {
            val slot = ModelSlot("Model B · Verifier", provider, modelId)
            if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveSlot("slot_b", slot)
            _ui.update { it.copy(modelB = slot) }
        }
        autoSyncIfConnected()
    }

    fun applyPermanentModel(isSlotA: Boolean, profile: PermanentModelProfile, provider: ProviderType) {
        updateModelSlot(isSlotA, provider, profile.modelFor(provider))
        _ui.update { it.copy(statusLine = "${if (isSlotA) "A" else "B"} → ${profile.title} (${provider.displayName})") }
    }

    fun updateSystemPrompt(prompt: String) {
        if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveSystemPrompt(prompt)
        _ui.update { it.copy(systemPrompt = prompt) }
    }

    fun updateTemperature(value: Float) {
        if (!_ui.value.drive.connected || !_ui.value.drive.driveOnlyMode) prefs.saveTemperature(value)
        _ui.update { it.copy(temperature = value) }
    }

    fun sendPrompt(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _ui.value.isGenerating) return

        val snap = _ui.value
        val cfgA = snap.providers[snap.modelA.provider] ?: ProviderConfig(snap.modelA.provider)
        val cfgB = snap.providers[snap.modelB.provider] ?: ProviderConfig(snap.modelB.provider)

        _ui.update {
            it.copy(
                messages = it.messages + ChatEntry(role = "user", badge = "YOU", content = prompt),
                isGenerating = true,
                statusLine = if (snap.dualMode == DualMode.PARALLEL) "Running A + B in parallel..." else "Running ${snap.modelA.modelId}..."
            )
        }

        viewModelScope.launch {
            val sysA = snap.systemPrompt + "\n[ROLE: MODEL A · IMPLEMENTER] Output exact runnable Google Colab training code and commands."
            when (snap.dualMode) {
                DualMode.PARALLEL -> {
                    val sysB = snap.systemPrompt + "\n[ROLE: MODEL B · OPTIMIZER & CHECKER] Independently deliver the cleanest VRAM-safe Google Colab solution, flags, and bug checklist."
                    val defA = async { client.chatCompletion(cfgA, snap.modelA.modelId, sysA, prompt, snap.temperature) }
                    val defB = async { client.chatCompletion(cfgB, snap.modelB.modelId, sysB, prompt, snap.temperature) }
                    val rA = defA.await()
                    val rB = defB.await()
                    val additions = mutableListOf<ChatEntry>()
                    rA.fold(
                        onSuccess = { (txt, ms) -> additions.add(ChatEntry(role = "model_a", badge = "A · ${snap.modelA.provider.displayName} · ${ms}ms", content = txt, latencyMs = ms)) },
                        onFailure = { err -> additions.add(ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed")) }
                    )
                    rB.fold(
                        onSuccess = { (txt, ms) -> additions.add(ChatEntry(role = "model_b", badge = "B · ${snap.modelB.provider.displayName} · ${ms}ms", content = txt, latencyMs = ms)) },
                        onFailure = { err -> additions.add(ChatEntry(role = "system", badge = "MODEL B ERROR", content = err.message ?: "Failed")) }
                    )
                    _ui.update { it.copy(messages = it.messages + additions, isGenerating = false, statusLine = "Parallel complete") }
                }
                DualMode.SINGLE -> {
                    val rA = client.chatCompletion(cfgA, snap.modelA.modelId, sysA, prompt, snap.temperature)
                    val entry = rA.fold(
                        onSuccess = { (txt, ms) -> ChatEntry(role = "model_a", badge = "A · ${snap.modelA.provider.displayName} · ${ms}ms", content = txt, latencyMs = ms) },
                        onFailure = { err -> ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed") }
                    )
                    _ui.update { it.copy(messages = it.messages + entry, isGenerating = false, statusLine = "Done") }
                }
                DualMode.VERIFY -> {
                    val rA = client.chatCompletion(cfgA, snap.modelA.modelId, sysA, prompt, snap.temperature)
                    val (txtA, msA) = rA.getOrElse { err ->
                        _ui.update {
                            it.copy(
                                messages = it.messages + ChatEntry(role = "system", badge = "MODEL A ERROR", content = err.message ?: "Failed"),
                                isGenerating = false,
                                statusLine = "Model A error"
                            )
                        }
                        return@launch
                    }
                    _ui.update {
                        it.copy(
                            messages = it.messages + ChatEntry(role = "model_a", badge = "A · ${snap.modelA.provider.displayName} · ${msA}ms", content = txtA, latencyMs = msA),
                            statusLine = "Verifying with Model B..."
                        )
                    }
                    val sysB = snap.systemPrompt + "\n[ROLE: MODEL B · PERFECTIONIST VERIFIER] Audit Model A strictly for Google Colab compatibility, VRAM/CUDA bugs, missing imports, or unfollowed instructions."
                    val rB = client.chatCompletion(cfgB, snap.modelB.modelId, sysB, "TASK:\n$prompt\n\nMODEL A:\n$txtA", 0.1f)
                    val entryB = rB.fold(
                        onSuccess = { (txtB, msB) -> ChatEntry(role = "model_b", badge = "B · VERIFY · ${snap.modelB.provider.displayName} · ${msB}ms", content = txtB, latencyMs = msB) },
                        onFailure = { err -> ChatEntry(role = "system", badge = "MODEL B ERROR", content = err.message ?: "Verify failed") }
                    )
                    _ui.update { it.copy(messages = it.messages + entryB, isGenerating = false, statusLine = "Verify pass complete") }
                }
            }
            autoSyncIfConnected()
        }
    }

    fun clearChat() {
        _ui.update {
            it.copy(
                messages = listOf(ChatEntry(role = "system", badge = "CLEARED", content = "Ready for your next Colab training command.")),
                statusLine = "Ready"
            )
        }
        autoSyncIfConnected()
    }

    private fun looksLikePython(code: String): Boolean {
        val t = code.trimStart()
        return t.startsWith("import ") || t.startsWith("from ") || t.startsWith("def ") ||
            t.startsWith("class ") || t.startsWith("print(") || t.startsWith("torch.") || t.contains("import torch")
    }

    fun runShellCommand(rawCommand: String) {
        val cmd = rawCommand.trimEnd()
        if (cmd.isBlank() || _ui.value.isRunningShell) return
        val isPython = looksLikePython(cmd)
        val modeLabel = if (isPython) "PYTHON" else "SHELL"
        _ui.update { it.copy(isRunningShell = true, liveShellOutput = "", statusLine = "Running $modeLabel...") }

        activeShellJob = viewModelScope.launch {
            val started = System.currentTimeMillis()
            val entry = withContext(Dispatchers.IO) {
                runCatching {
                    val process = if (isPython) {
                        val scriptFile = File(cacheDir, "mt_run.py")
                        scriptFile.writeText(cmd)
                        ProcessBuilder("/system/bin/sh", "-c", "python3 '${scriptFile.absolutePath}'")
                    } else {
                        val scriptFile = File(cacheDir, "mt_run.sh")
                        scriptFile.writeText(cmd)
                        ProcessBuilder("/system/bin/sh", scriptFile.absolutePath)
                    }.redirectErrorStream(true).start()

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
            }
            _ui.update {
                it.copy(
                    shellHistory = listOf(entry) + it.shellHistory,
                    isRunningShell = false,
                    liveShellOutput = "",
                    statusLine = "$modeLabel exit ${entry.exitCode} (${entry.elapsedMs}ms)"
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
