package dev.modeltrainer.app.data

data class DetectedKey(
    val provider: ProviderType,
    val apiKey: String,
    val customBaseUrl: String? = null,
    val suggestedModel: String? = null
)

object SmartKeyDetector {
    private val patterns: List<Pair<ProviderType, Regex>> = listOf(
        ProviderType.NVIDIA to Regex("""nvapi-[A-Za-z0-9_\-]{8,}"""),
        ProviderType.GROQ to Regex("""gsk_[A-Za-z0-9_\-]{8,}"""),
        ProviderType.OPENROUTER to Regex("""sk-or-v1-[A-Za-z0-9_\-]{8,}"""),
        ProviderType.ANTHROPIC to Regex("""sk-ant-[A-Za-z0-9_\-]{8,}"""),
        ProviderType.GEMINI to Regex("""AIza[0-9A-Za-z_\-]{8,}"""),
        ProviderType.HUGGINGFACE to Regex("""hf_[A-Za-z0-9]{8,}"""),
        ProviderType.OPENAI to Regex("""sk-(?!or-|ant-)[A-Za-z0-9_\-]{12,}""")
    )

    private val bearerRegex = Regex("""Bearer\s+([A-Za-z0-9_\-\.]{8,})""", RegexOption.IGNORE_CASE)
    private val urlRegex = Regex("""https?://[^\s"'\\]+""", RegexOption.IGNORE_CASE)
    private val modelRegex = Regex(""""model"\s*:\s*"([^"]+)"""")

    private fun extractBaseUrl(rawUrl: String): String {
        val clean = rawUrl.trimEnd('/', ',', ';')
        val v1Idx = clean.indexOf("/v1")
        return if (v1Idx != -1) clean.substring(0, v1Idx + 3) else clean
    }

    private fun guessProviderFromUrl(url: String): ProviderType? {
        val low = url.lowercase()
        return ProviderType.entries.firstOrNull { type ->
            val host = type.defaultBaseUrl.substringAfter("://").substringBefore("/")
            host.isNotBlank() && low.contains(host.lowercase())
        }
    }

    fun detectAll(text: String): List<DetectedKey> {
        val found = mutableListOf<DetectedKey>()
        val seen = mutableSetOf<String>()

        val detectedUrl = urlRegex.find(text)?.value?.let { extractBaseUrl(it) }
        val urlProvider = detectedUrl?.let { guessProviderFromUrl(it) }
        val detectedModel = modelRegex.find(text)?.groupValues?.getOrNull(1)

        // 1. Known prefixed keys (works even with short test keys or embedded inside curl/python/bash)
        for ((provider, regex) in patterns) {
            for (match in regex.findAll(text)) {
                val key = match.value
                if (seen.add("${provider.id}:$key")) {
                    found.add(DetectedKey(provider, key, detectedUrl, detectedModel))
                }
            }
        }

        // 2. Generic Authorization: Bearer <token> fallback for ANY provider/custom URL
        if (found.isEmpty()) {
            val bearer = bearerRegex.find(text)?.groupValues?.getOrNull(1)
            if (!bearer.isNullOrBlank()) {
                val target = urlProvider ?: ProviderType.CUSTOM
                found.add(DetectedKey(target, bearer, detectedUrl, detectedModel))
            }
        }

        return found
    }
}
