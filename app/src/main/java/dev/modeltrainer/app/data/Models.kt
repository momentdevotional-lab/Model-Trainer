package dev.modeltrainer.app.data

enum class ProviderProtocol {
    OPENAI_COMPAT,
    CLOUDFLARE,
    ANTHROPIC
}

enum class ProviderType(
    val id: String,
    val displayName: String,
    val category: String,
    val defaultBaseUrl: String,
    val protocol: ProviderProtocol = ProviderProtocol.OPENAI_COMPAT,
    val needsAccountId: Boolean = false,
    val keyOptional: Boolean = false
) {
    NVIDIA("nvidia", "NVIDIA NIM", "Featured", "https://integrate.api.nvidia.com/v1"),
    GROQ("groq", "Groq", "Featured", "https://api.groq.com/openai/v1"),
    CLOUDFLARE("cloudflare", "Cloudflare Workers AI", "Featured", "https://api.cloudflare.com/client/v4", ProviderProtocol.CLOUDFLARE, needsAccountId = true),
    OPENROUTER("openrouter", "OpenRouter", "Featured", "https://openrouter.ai/api/v1"),
    GEMINI("gemini", "Google Gemini", "Featured", "https://generativelanguage.googleapis.com/v1beta/openai"),
    CEREBRAS("cerebras", "Cerebras", "Featured", "https://api.cerebras.ai/v1"),
    SAMBANOVA("sambanova", "SambaNova", "Featured", "https://api.sambanova.ai/v1"),
    HUGGINGFACE("huggingface", "Hugging Face Router", "Featured", "https://router.huggingface.co/v1"),
    OPENAI("openai", "OpenAI", "Major Labs", "https://api.openai.com/v1"),
    ANTHROPIC("anthropic", "Anthropic Claude", "Major Labs", "https://api.anthropic.com/v1", ProviderProtocol.ANTHROPIC),
    DEEPSEEK("deepseek", "DeepSeek", "Major Labs", "https://api.deepseek.com/v1"),
    QWEN("qwen_dashscope", "Qwen (DashScope)", "Major Labs", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1"),
    MISTRAL("mistral", "Mistral AI", "Major Labs", "https://api.mistral.ai/v1"),
    XAI("xai", "xAI (Grok)", "Major Labs", "https://api.x.ai/v1"),
    COHERE("cohere", "Cohere", "Major Labs", "https://api.cohere.ai/compatibility/v1"),
    PERPLEXITY("perplexity", "Perplexity", "Major Labs", "https://api.perplexity.ai"),
    AI21("ai21", "AI21 Labs", "Major Labs", "https://api.ai21.com/studio/v1"),
    TOGETHER("together", "Together AI", "Cloud", "https://api.together.xyz/v1"),
    FIREWORKS("fireworks", "Fireworks AI", "Cloud", "https://api.fireworks.ai/inference/v1"),
    DEEPINFRA("deepinfra", "DeepInfra", "Cloud", "https://api.deepinfra.com/v1/openai"),
    SILICONFLOW("siliconflow", "SiliconFlow", "Cloud", "https://api.siliconflow.com/v1"),
    NOVITA("novita", "Novita AI", "Cloud", "https://api.novita.ai/v3/openai"),
    HYPERBOLIC("hyperbolic", "Hyperbolic", "Cloud", "https://api.hyperbolic.xyz/v1"),
    LEPTON("lepton", "Lepton AI", "Cloud", "https://llama3-1-405b.lepton.run/api/v1"),
    NEBIUS("nebius", "Nebius AI Studio", "Cloud", "https://api.studio.nebius.ai/v1"),
    CHUTES("chutes", "Chutes", "Cloud", "https://llm.chutes.ai/v1"),
    FEATHERLESS("featherless", "Featherless AI", "Cloud", "https://api.featherless.ai/v1"),
    FRIENDLI("friendli", "Friendli AI", "Cloud", "https://api.friendli.ai/serverless/v1"),
    REPLICATE("replicate", "Replicate", "Cloud", "https://openai-proxy.replicate.com/v1"),
    ANYSCALE("anyscale", "Anyscale", "Cloud", "https://api.endpoints.anyscale.com/v1"),
    AIMLAPI("aimlapi", "AIML API", "Cloud", "https://api.aimlapi.com/v1"),
    KLUSTER("kluster", "Kluster AI", "Cloud", "https://api.kluster.ai/v1"),
    VENICE("venice", "Venice AI", "Cloud", "https://api.venice.ai/api/v1"),
    OLLAMA("ollama", "Ollama (Localhost)", "Local", "http://localhost:11434/v1", keyOptional = true),
    LMSTUDIO("lmstudio", "LM Studio (Localhost)", "Local", "http://localhost:1234/v1", keyOptional = true),
    VLLM("vllm", "vLLM (Localhost)", "Local", "http://localhost:8000/v1", keyOptional = true),
    LLAMACPP("llamacpp", "llama.cpp Server", "Local", "http://localhost:8080/v1", keyOptional = true),
    CUSTOM("custom", "Custom / Colab Tunnel", "Local", "http://localhost:8000/v1", keyOptional = true);

    companion object {
        fun fromId(id: String): ProviderType =
            entries.firstOrNull { it.id == id } ?: NVIDIA
    }
}

enum class DualMode { PARALLEL, VERIFY, SINGLE }

data class ProviderConfig(
    val type: ProviderType,
    val apiKey: String = "",
    val accountId: String = "",
    val baseUrl: String = type.defaultBaseUrl,
    val fetchedModels: List<String> = emptyList(),
    val statusMessage: String = ""
) {
    val isConfigured: Boolean
        get() = when {
            type.needsAccountId -> apiKey.isNotBlank() && accountId.isNotBlank()
            type.keyOptional -> apiKey.isNotBlank() || !baseUrl.contains("localhost") && !baseUrl.contains("127.0.0.1")
            else -> apiKey.isNotBlank()
        }
}

data class ModelSlot(
    val label: String,
    val provider: ProviderType,
    val modelId: String
)

data class FreeModelEntry(
    val provider: ProviderType,
    val modelId: String,
    val label: String
)

// Cloud free-tier models ONLY (never auto-fallback to unreachable localhost:11434!)
val FREE_MODELS_CATALOG = listOf(
    FreeModelEntry(ProviderType.OPENROUTER, "deepseek/deepseek-r1:free", "DeepSeek R1 (OpenRouter Free)"),
    FreeModelEntry(ProviderType.OPENROUTER, "qwen/qwen-2.5-coder-32b-instruct:free", "Qwen 2.5 Coder 32B (OpenRouter Free)"),
    FreeModelEntry(ProviderType.OPENROUTER, "meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (OpenRouter Free)"),
    FreeModelEntry(ProviderType.OPENROUTER, "google/gemini-2.0-flash-exp:free", "Gemini 2.0 Flash (OpenRouter Free)"),
    FreeModelEntry(ProviderType.OPENROUTER, "mistralai/mistral-small-3.1-24b-instruct:free", "Mistral Small 3.1 (OpenRouter Free)"),
    FreeModelEntry(ProviderType.GROQ, "llama-3.3-70b-versatile", "Llama 3.3 70B Versatile (Groq Free)"),
    FreeModelEntry(ProviderType.GROQ, "deepseek-r1-distill-llama-70b", "DeepSeek R1 Distill 70B (Groq Free)"),
    FreeModelEntry(ProviderType.GROQ, "qwen-qwq-32b", "Qwen QwQ 32B (Groq Free)"),
    FreeModelEntry(ProviderType.NVIDIA, "qwen/qwen2.5-coder-32b-instruct", "Qwen 2.5 Coder 32B (NVIDIA NIM)"),
    FreeModelEntry(ProviderType.NVIDIA, "deepseek-ai/deepseek-r1", "DeepSeek R1 (NVIDIA NIM)"),
    FreeModelEntry(ProviderType.NVIDIA, "meta/llama-3.3-70b-instruct", "Llama 3.3 70B (NVIDIA NIM)"),
    FreeModelEntry(ProviderType.CLOUDFLARE, "@cf/qwen/qwen2.5-coder-32b-instruct", "Qwen 2.5 Coder 32B (Cloudflare Free)"),
    FreeModelEntry(ProviderType.CLOUDFLARE, "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b", "DeepSeek R1 Distill (Cloudflare Free)"),
    FreeModelEntry(ProviderType.CLOUDFLARE, "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "Llama 3.3 70B Fast (Cloudflare Free)"),
    FreeModelEntry(ProviderType.GEMINI, "gemini-2.5-flash", "Gemini 2.5 Flash (Gemini Free)"),
    FreeModelEntry(ProviderType.GEMINI, "gemini-2.0-flash", "Gemini 2.0 Flash (Gemini Free)"),
    FreeModelEntry(ProviderType.CEREBRAS, "llama-3.3-70b", "Llama 3.3 70B (Cerebras Free)")
)

data class PermanentModelProfile(
    val id: String,
    val title: String,
    val roleHint: String,
    val defaultByProvider: Map<ProviderType, String>
) {
    fun modelFor(provider: ProviderType): String =
        defaultByProvider[provider] ?: defaultByProvider[ProviderType.NVIDIA] ?: ""
}

val PERMANENT_MODELS = listOf(
    PermanentModelProfile(
        id = "qwen_permanent",
        title = "Qwen 2.5 Coder 32B",
        roleHint = "Permanent Slot 1 · Code & Colab Pipelines",
        defaultByProvider = mapOf(
            ProviderType.NVIDIA to "qwen/qwen2.5-coder-32b-instruct",
            ProviderType.GROQ to "qwen-qwq-32b",
            ProviderType.CLOUDFLARE to "@cf/qwen/qwen2.5-coder-32b-instruct",
            ProviderType.OPENROUTER to "qwen/qwen-2.5-coder-32b-instruct:free",
            ProviderType.QWEN to "qwen2.5-coder-32b-instruct",
            ProviderType.TOGETHER to "Qwen/Qwen2.5-Coder-32B-Instruct",
            ProviderType.DEEPINFRA to "Qwen/Qwen2.5-Coder-32B-Instruct",
            ProviderType.OLLAMA to "qwen2.5-coder:32b"
        )
    ),
    PermanentModelProfile(
        id = "deepseek_permanent",
        title = "DeepSeek R1",
        roleHint = "Permanent Slot 2 · Deep Reasoning & Debugging",
        defaultByProvider = mapOf(
            ProviderType.NVIDIA to "deepseek-ai/deepseek-r1",
            ProviderType.GROQ to "deepseek-r1-distill-llama-70b",
            ProviderType.CLOUDFLARE to "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
            ProviderType.OPENROUTER to "deepseek/deepseek-r1:free",
            ProviderType.DEEPSEEK to "deepseek-reasoner",
            ProviderType.TOGETHER to "deepseek-ai/DeepSeek-R1",
            ProviderType.DEEPINFRA to "deepseek-ai/DeepSeek-R1",
            ProviderType.OLLAMA to "deepseek-r1:14b"
        )
    ),
    PermanentModelProfile(
        id = "llama_permanent",
        title = "Llama 3.3 70B",
        roleHint = "Permanent Slot 3 · Planning & Verification",
        defaultByProvider = mapOf(
            ProviderType.NVIDIA to "meta/llama-3.3-70b-instruct",
            ProviderType.GROQ to "llama-3.3-70b-versatile",
            ProviderType.CLOUDFLARE to "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
            ProviderType.OPENROUTER to "meta-llama/llama-3.3-70b-instruct:free",
            ProviderType.CEREBRAS to "llama-3.3-70b",
            ProviderType.SAMBANOVA to "Meta-Llama-3.3-70B-Instruct",
            ProviderType.TOGETHER to "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            ProviderType.OLLAMA to "llama3.3:70b"
        )
    )
)

data class ChatAttachment(
    val name: String,
    val mimeType: String,
    val isImage: Boolean,
    val textContent: String = "",
    val base64DataUrl: String = ""
)

data class ChatEntry(
    val id: Long = System.nanoTime(),
    val role: String, // "user", "model_a", "model_b", "tool", "system"
    val badge: String,
    val content: String,
    val latencyMs: Long = 0L,
    val attachmentNames: List<String> = emptyList()
)

data class ShellEntry(
    val id: Long = System.nanoTime(),
    val command: String,
    val output: String,
    val exitCode: Int,
    val elapsedMs: Long,
    val modeLabel: String
)

object TrainingPrompts {
    const val DEFAULT_SYSTEM_PROMPT =
        "You are Model Trainer, a perfectionist AI model training engineer dedicated exclusively to Google Colab. " +
        "Follow every command strictly with zero fluff and exact runnable code/commands. " +
        "TOOLS: Output [[SHELL]]command[[/SHELL]] to execute in the user's Alpine Linux PRoot sandbox. " +
        "Output [[BROWSER]]https://url[[/BROWSER]] to open a page in the Live Computer browser preview."

    val COLAB_PRESETS = listOf(
        "LoRA / QLoRA" to "Generate an exact runnable Google Colab QLoRA fine-tuning pipeline (T4 16GB safe) with Google Drive checkpoints.",
        "Pretrain Scratch" to "Write a complete PyTorch decoder-only Transformer pretraining script for Google Colab with mixed precision and resume.",
        "Tokenizer + Data" to "Give exact Python/Colab commands to clean, tokenize, and shard a training dataset saved to Google Drive.",
        "Debug OOM / NaN" to "Provide exact diagnostic cells for CUDA OOM or NaN loss on Google Colab with verified safe hyperparameters.",
        "Check Alpine Env" to "Check my Alpine Linux sandbox using [[SHELL]]uname -a && ls -la /root/memory[[/SHELL]]."
    )

    val SHELL_SNIPPETS = listOf(
        "OS Info" to "uname -a && cat /etc/os-release",
        "GPU Info" to "nvidia-smi",
        "RAM & Disk" to "free -h && df -h",
        "Memory Files" to "ls -la /root/memory",
        "Install Python" to "apk update && apk add python3 py3-pip curl git",
        "Torch + CUDA" to "python3 -c \"import torch; print('torch:', torch.__version__, 'cuda:', torch.cuda.is_available())\"",
        "Unsloth + TRL" to "pip install --upgrade --no-cache-dir unsloth trl peft accelerate bitsandbytes datasets"
    )
}


data class ChatSession(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatEntry> = emptyList()
)

data class CustomCodeModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val providerId: String,
    val modelId: String,
    val baseUrl: String,
    val apiKey: String,
    val addedAt: Long = System.currentTimeMillis()
)
