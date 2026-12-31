package dev.modeltrainer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ProviderClient {
    private val http = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchModels(config: ProviderConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.baseUrl.trimEnd('/')
            val url = when (config.type.protocol) {
                ProviderProtocol.CLOUDFLARE -> {
                    require(config.accountId.isNotBlank()) { "Enter Cloudflare Account ID first." }
                    require(config.apiKey.isNotBlank()) { "Enter Cloudflare API Token first." }
                    "$base/accounts/${config.accountId.trim()}/ai/models/search?task=Text%20Generation"
                }
                ProviderProtocol.ANTHROPIC -> {
                    require(config.apiKey.isNotBlank()) { "Enter Anthropic API key first." }
                    "$base/models"
                }
                ProviderProtocol.OPENAI_COMPAT -> {
                    if (!config.type.keyOptional) {
                        require(config.apiKey.isNotBlank()) { "Enter ${config.type.displayName} API key first." }
                    }
                    "$base/models"
                }
            }

            val reqBuilder = Request.Builder().url(url).get()
            if (config.type.protocol == ProviderProtocol.ANTHROPIC) {
                reqBuilder.addHeader("x-api-key", config.apiKey.trim())
                reqBuilder.addHeader("anthropic-version", "2023-06-01")
            } else if (config.apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            http.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${bodyStr.take(200)}")
                val models = mutableListOf<String>()
                if (bodyStr.trimStart().startsWith("[")) {
                    val arr = JSONArray(bodyStr)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").ifBlank { obj.optString("name") }
                        if (id.isNotBlank()) models.add(id)
                    }
                } else {
                    val root = JSONObject(bodyStr)
                    val arr = when (config.type.protocol) {
                        ProviderProtocol.CLOUDFLARE -> root.optJSONArray("result")
                        else -> root.optJSONArray("data") ?: root.optJSONArray("models")
                    } ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.opt(i)
                        if (item is JSONObject) {
                            val id = item.optString("id").ifBlank { item.optString("name") }
                            if (id.isNotBlank()) models.add(id)
                        } else if (item is String && item.isNotBlank()) {
                            models.add(item)
                        }
                    }
                }
                models.distinct().sorted()
            }
        }
    }

    suspend fun chatCompletion(
        config: ProviderConfig,
        modelId: String,
        systemPrompt: String,
        conversation: List<Pair<String, String>>,
        imageDataUrls: List<String> = emptyList(),
        temperature: Float = 0.15f,
        maxTokens: Int = 2048
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        runCatching {
            require(modelId.isNotBlank()) { "No model selected for ${config.type.displayName}." }
            val base = config.baseUrl.trimEnd('/')

            val (endpoint, payload, isAnthropic) = when (config.type.protocol) {
                ProviderProtocol.CLOUDFLARE -> {
                    require(config.accountId.isNotBlank()) { "Cloudflare Account ID missing." }
                    require(config.apiKey.isNotBlank()) { "Cloudflare API Token missing." }
                    Triple(
                        "$base/accounts/${config.accountId.trim()}/ai/v1/chat/completions",
                        buildOpenAiPayload(modelId, systemPrompt, conversation, imageDataUrls, temperature, maxTokens),
                        false
                    )
                }
                ProviderProtocol.ANTHROPIC -> {
                    require(config.apiKey.isNotBlank()) { "Anthropic API key missing." }
                    val msgs = JSONArray()
                    conversation.forEach { (r, c) ->
                        msgs.put(JSONObject().put("role", if (r == "assistant") "assistant" else "user").put("content", c))
                    }
                    val obj = JSONObject()
                        .put("model", modelId.trim())
                        .put("max_tokens", maxTokens)
                        .put("temperature", temperature.toDouble())
                        .put("system", systemPrompt)
                        .put("messages", msgs)
                    Triple("$base/messages", obj, true)
                }
                ProviderProtocol.OPENAI_COMPAT -> {
                    if (!config.type.keyOptional) {
                        require(config.apiKey.isNotBlank()) { "${config.type.displayName} API key missing." }
                    }
                    Triple(
                        "$base/chat/completions",
                        buildOpenAiPayload(modelId, systemPrompt, conversation, imageDataUrls, temperature, maxTokens),
                        false
                    )
                }
            }

            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody(jsonType))

            if (isAnthropic) {
                reqBuilder.addHeader("x-api-key", config.apiKey.trim())
                reqBuilder.addHeader("anthropic-version", "2023-06-01")
            } else if (config.apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            http.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${bodyStr.take(240)}")
                val root = JSONObject(bodyStr)
                val text = if (isAnthropic) {
                    val contentArr = root.optJSONArray("content") ?: JSONArray()
                    val sb = StringBuilder()
                    for (i in 0 until contentArr.length()) {
                        val block = contentArr.optJSONObject(i) ?: continue
                        val t = block.optString("text")
                        if (t.isNotBlank()) sb.append(t)
                    }
                    sb.toString()
                } else {
                    val choices = root.optJSONArray("choices") ?: error("Missing choices in response")
                    val first = choices.optJSONObject(0) ?: error("Empty choices in response")
                    first.optJSONObject("message")?.optString("content").orEmpty()
                }
                if (text.isBlank()) error("Empty completion returned.")
                text.trim() to (System.currentTimeMillis() - started)
            }
        }
    }

    private fun buildOpenAiPayload(
        modelId: String,
        systemPrompt: String,
        conversation: List<Pair<String, String>>,
        imageDataUrls: List<String>,
        temperature: Float,
        maxTokens: Int
    ): JSONObject {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
        conversation.forEachIndexed { idx, (role, content) ->
            val isLastUser = (idx == conversation.lastIndex && role == "user" && imageDataUrls.isNotEmpty())
            if (isLastUser) {
                val parts = JSONArray().put(JSONObject().put("type", "text").put("text", content))
                imageDataUrls.forEach { dataUrl ->
                    parts.put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", dataUrl))
                    )
                }
                messages.put(JSONObject().put("role", "user").put("content", parts))
            } else {
                messages.put(JSONObject().put("role", role).put("content", content))
            }
        }
        return JSONObject()
            .put("model", modelId.trim())
            .put("messages", messages)
            .put("temperature", temperature.toDouble())
            .put("max_tokens", maxTokens)
    }
}
