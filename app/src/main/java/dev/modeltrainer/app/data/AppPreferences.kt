package dev.modeltrainer.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("model_trainer_prefs_v6", Context.MODE_PRIVATE)

    fun loadProvider(type: ProviderType): ProviderConfig {
        val key = prefs.getString("${type.id}_api_key", "") ?: ""
        val accountId = prefs.getString("${type.id}_account_id", "") ?: ""
        val baseUrl = prefs.getString("${type.id}_base_url", type.defaultBaseUrl) ?: type.defaultBaseUrl
        val modelsRaw = prefs.getString("${type.id}_models", "[]") ?: "[]"
        val list = runCatching {
            val arr = JSONArray(modelsRaw)
            List(arr.length()) { idx -> arr.getString(idx) }
        }.getOrDefault(emptyList())
        return ProviderConfig(
            type = type,
            apiKey = key,
            accountId = accountId,
            baseUrl = baseUrl,
            fetchedModels = list
        )
    }

    fun saveProvider(config: ProviderConfig) {
        val arr = JSONArray()
        config.fetchedModels.forEach { arr.put(it) }
        prefs.edit()
            .putString("${config.type.id}_api_key", config.apiKey.trim())
            .putString("${config.type.id}_account_id", config.accountId.trim())
            .putString("${config.type.id}_base_url", config.baseUrl.trim().ifEmpty { config.type.defaultBaseUrl })
            .putString("${config.type.id}_models", arr.toString())
            .apply()
    }

    fun loadChatHistory(): List<ChatEntry> {
        val raw = prefs.getString("chat_history", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                ChatEntry(
                    id = obj.optLong("id", System.nanoTime() + idx),
                    role = obj.optString("role", "system"),
                    badge = obj.optString("badge", ""),
                    content = obj.optString("content", ""),
                    latencyMs = obj.optLong("latencyMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveChatHistory(messages: List<ChatEntry>) {
        val arr = JSONArray()
        messages.takeLast(120).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("badge", m.badge)
                    .put("content", m.content)
                    .put("latencyMs", m.latencyMs)
            )
        }
        prefs.edit().putString("chat_history", arr.toString()).apply()
    }

    fun loadDrivePopupDismissed(): Boolean = prefs.getBoolean("drive_popup_dismissed", false)
    fun saveDrivePopupDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean("drive_popup_dismissed", dismissed).apply()
    }

    fun loadAutoTools(): Boolean = prefs.getBoolean("auto_tools", true)
    fun saveAutoTools(enabled: Boolean) {
        prefs.edit().putBoolean("auto_tools", enabled).apply()
    }

    fun loadAutoFallback(): Boolean = prefs.getBoolean("auto_fallback", true)
    fun saveAutoFallback(enabled: Boolean) {
        prefs.edit().putBoolean("auto_fallback", enabled).apply()
    }

    fun loadDualMode(): DualMode {
        val raw = prefs.getString("dual_mode", DualMode.PARALLEL.name) ?: DualMode.PARALLEL.name
        return runCatching { DualMode.valueOf(raw) }.getOrDefault(DualMode.PARALLEL)
    }

    fun saveDualMode(mode: DualMode) {
        prefs.edit().putString("dual_mode", mode.name).apply()
    }

    fun loadSlot(prefix: String, fallbackProvider: ProviderType, fallbackModel: String, label: String): ModelSlot {
        val providerId = prefs.getString("${prefix}_provider", fallbackProvider.id) ?: fallbackProvider.id
        val provider = ProviderType.fromId(providerId)
        val modelId = prefs.getString("${prefix}_model", fallbackModel) ?: fallbackModel
        return ModelSlot(label = label, provider = provider, modelId = modelId)
    }

    fun saveSlot(prefix: String, slot: ModelSlot) {
        prefs.edit()
            .putString("${prefix}_provider", slot.provider.id)
            .putString("${prefix}_model", slot.modelId.trim())
            .apply()
    }

    fun loadSystemPrompt(): String =
        prefs.getString("system_prompt", TrainingPrompts.DEFAULT_SYSTEM_PROMPT)
            ?: TrainingPrompts.DEFAULT_SYSTEM_PROMPT

    fun saveSystemPrompt(prompt: String) {
        prefs.edit().putString("system_prompt", prompt).apply()
    }

    fun loadTemperature(): Float = prefs.getFloat("temperature", 0.15f)
    fun saveTemperature(value: Float) {
        prefs.edit().putFloat("temperature", value.coerceIn(0f, 1.5f)).apply()
    }

    fun loadChatSessions(): List<ChatSession> {
        val raw = prefs.getString("chat_sessions_json", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val msgsArr = o.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val mo = msgsArr.optJSONObject(j) ?: continue
                            add(
                                ChatEntry(
                                    id = mo.optString("id"),
                                    role = mo.optString("role"),
                                    badge = mo.optString("badge"),
                                    content = mo.optString("content"),
                                    latencyMs = mo.optLong("latencyMs", 0L),
                                    timestamp = mo.optLong("timestamp", 0L)
                                )
                            )
                        }
                    }
                    add(
                        ChatSession(
                            id = o.optString("id"),
                            title = o.optString("title", "Saved Chat"),
                            updatedAt = o.optLong("updatedAt", 0L),
                            messages = msgs
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveChatSessions(sessions: List<ChatSession>) {
        val arr = JSONArray()
        sessions.take(40).forEach { s ->
            val msgsArr = JSONArray()
            s.messages.takeLast(80).forEach { m ->
                msgsArr.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("role", m.role)
                        .put("badge", m.badge)
                        .put("content", m.content)
                        .put("latencyMs", m.latencyMs)
                        .put("timestamp", m.timestamp)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("updatedAt", s.updatedAt)
                    .put("messages", msgsArr)
            )
        }
        prefs.edit().putString("chat_sessions_json", arr.toString()).apply()
    }

    fun clearProvider(type: ProviderType) {
        prefs.edit()
            .remove("${type.id}_api_key")
            .remove("${type.id}_account_id")
            .remove("${type.id}_base_url")
            .remove("${type.id}_models")
            .apply()
    }

    fun loadCustomCodeModels(): List<CustomCodeModel> {
        val raw = prefs.getString("custom_code_models_json", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CustomCodeModel(
                            id = o.optString("id"),
                            providerId = o.optString("providerId"),
                            modelId = o.optString("modelId"),
                            baseUrl = o.optString("baseUrl"),
                            apiKey = o.optString("apiKey"),
                            addedAt = o.optLong("addedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomCodeModels(list: List<CustomCodeModel>) {
        val arr = JSONArray()
        list.take(50).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("providerId", m.providerId)
                    .put("modelId", m.modelId)
                    .put("baseUrl", m.baseUrl)
                    .put("apiKey", m.apiKey)
                    .put("addedAt", m.addedAt)
            )
        }
        prefs.edit().putString("custom_code_models_json", arr.toString()).apply()
    }
}
