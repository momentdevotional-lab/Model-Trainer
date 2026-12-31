package dev.modeltrainer.app.data

import android.content.Context
import org.json.JSONArray

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("model_trainer_prefs_v2", Context.MODE_PRIVATE)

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
}
