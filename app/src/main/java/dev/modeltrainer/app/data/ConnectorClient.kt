package dev.modeltrainer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class ConnectorType(
    val id: String,
    val title: String,
    val subtitle: String,
    val tokenLabel: String,
    val extraLabel: String,
    val urlHint: String = "",
    val supportsLiveTest: Boolean = false
) {
    COLAB_TUNNEL(
        id = "colab_tunnel",
        title = "Google Colab Tunnel",
        subtitle = "Connect live Colab notebook (ngrok / cloudflared / localtunnel)",
        tokenLabel = "Bearer Token (optional)",
        extraLabel = "Notebook / API Tunnel URL",
        urlHint = "https://your-tunnel.trycloudflare.com",
        supportsLiveTest = true
    ),
    GITHUB(
        id = "github",
        title = "GitHub",
        subtitle = "Verify account & target repo for notebooks/scripts",
        tokenLabel = "Personal Access Token (PAT)",
        extraLabel = "Default Repo (owner/repo)",
        supportsLiveTest = true
    ),
    HUGGINGFACE(
        id = "huggingface",
        title = "Hugging Face Hub",
        subtitle = "Datasets, models, and checkpoint uploads",
        tokenLabel = "Access Token (hf_...)",
        extraLabel = "Default HF Repo (user/model)",
        supportsLiveTest = true
    ),
    KAGGLE(
        id = "kaggle",
        title = "Kaggle",
        subtitle = "Dataset downloads inside Google Colab",
        tokenLabel = "Kaggle API Key",
        extraLabel = "Kaggle Username"
    ),
    WANDB(
        id = "wandb",
        title = "Weights & Biases",
        subtitle = "Track loss curves, LR schedules, and eval runs",
        tokenLabel = "W&B API Key",
        extraLabel = "Project Name"
    ),
    CUSTOM_MCP(
        id = "custom_mcp",
        title = "Custom MCP / Webhook",
        subtitle = "Any HTTP tool server, automation webhook, or custom endpoint",
        tokenLabel = "Auth Token (optional)",
        extraLabel = "Endpoint URL",
        urlHint = "https://example.com/mcp",
        supportsLiveTest = true
    )
}

data class ConnectorConfig(
    val type: ConnectorType,
    val enabled: Boolean = false,
    val token: String = "",
    val extraValue: String = "",
    val status: String = "Not connected",
    val isTesting: Boolean = false
)

class ConnectorClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun testConnector(cfg: ConnectorConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (cfg.type) {
                ConnectorType.GITHUB -> {
                    require(cfg.token.isNotBlank()) { "Enter GitHub token first." }
                    val req = Request.Builder()
                        .url("https://api.github.com/user")
                        .addHeader("Authorization", "Bearer ${cfg.token.trim()}")
                        .addHeader("Accept", "application/vnd.github+json")
                        .get()
                        .build()
                    http.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) error("HTTP ${resp.code}: ${body.take(140)}")
                        val login = JSONObject(body).optString("login").ifBlank { "OK" }
                        "Connected as @$login"
                    }
                }
                ConnectorType.HUGGINGFACE -> {
                    require(cfg.token.isNotBlank()) { "Enter Hugging Face token first." }
                    val req = Request.Builder()
                        .url("https://huggingface.co/api/whoami-v2")
                        .addHeader("Authorization", "Bearer ${cfg.token.trim()}")
                        .get()
                        .build()
                    http.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) error("HTTP ${resp.code}: ${body.take(140)}")
                        val name = JSONObject(body).optString("name").ifBlank { "OK" }
                        "Connected as $name"
                    }
                }
                ConnectorType.COLAB_TUNNEL, ConnectorType.CUSTOM_MCP -> {
                    val url = cfg.extraValue.trim()
                    require(url.startsWith("http://") || url.startsWith("https://")) { "Enter a valid http(s):// URL." }
                    val reqBuilder = Request.Builder().url(url).get()
                    if (cfg.token.isNotBlank()) {
                        reqBuilder.addHeader("Authorization", "Bearer ${cfg.token.trim()}")
                    }
                    http.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.code in 200..499) "Reachable (HTTP ${resp.code})"
                        else error("Server error HTTP ${resp.code}")
                    }
                }
                else -> "Saved locally (syncs to Drive when connected)"
            }
        }
    }
}
