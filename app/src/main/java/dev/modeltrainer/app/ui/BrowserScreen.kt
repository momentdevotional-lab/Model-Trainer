package dev.modeltrainer.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

private val BLOCKED_TRACKER_HOSTS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "google-analytics.com",
    "googletagmanager.com",
    "facebook.net",
    "scorecardresearch.com",
    "taboola.com",
    "outbrain.com",
    "adnxs.com",
    "criteo.com",
    "hotjar.com",
    "mixpanel.com",
    "segment.io",
    "sentry.io",
    "adsrvr.org"
)

private val QUICK_LINKS = listOf(
    "Colab" to "https://colab.research.google.com",
    "Drive" to "https://drive.google.com",
    "HuggingFace" to "https://huggingface.co",
    "GitHub" to "https://github.com",
    "NVIDIA" to "https://build.nvidia.com",
    "Groq" to "https://console.groq.com",
    "Cloudflare" to "https://dash.cloudflare.com"
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    initialUrl: String,
    reloadTrigger: Int,
    onSendUrlToTrainer: (String) -> Unit,
    onTokenDetected: (String) -> Unit
) {
    var address by remember { mutableStateOf(initialUrl) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var shieldsOn by remember { mutableStateOf(true) }
    var blockedCount by remember { mutableIntStateOf(0) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        return when {
            t.startsWith("https://") -> t
            t.startsWith("http://") -> t.replaceFirst("http://", "https://")
            t.contains(".") && !t.contains(" ") -> "https://$t"
            else -> "https://duckduckgo.com/?q=${Uri.encode(t)}"
        }
    }

    LaunchedEffect(reloadTrigger) {
        if (reloadTrigger > 0) {
            val target = normalizeUrl(initialUrl)
            address = target
            currentUrl = target
            webViewRef?.loadUrl(target)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(top = 6.dp)
    ) {
        // Shield Status + Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = "Shields",
                    tint = if (shieldsOn) EmeraldOk else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (shieldsOn) "SHIELD ON · $blockedCount blocked" else "SHIELD OFF",
                    color = if (shieldsOn) EmeraldOk else TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Row {
                IconButton(onClick = { shieldsOn = !shieldsOn }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Toggle Shield", tint = if (shieldsOn) CyanPrimary else TextMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onSendUrlToTrainer(currentUrl) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Send to Trainer", tint = AmberWarn, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        webViewRef?.apply {
                            clearHistory()
                            clearCache(true)
                        }
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        blockedCount = 0
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Wipe Browser Data", tint = RoseErr, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Address Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { webViewRef?.goForward() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.ArrowForward, contentDescription = "Forward", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    val dest = normalizeUrl(address)
                    address = dest
                    currentUrl = dest
                    webViewRef?.loadUrl(dest)
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SlateSurface,
                    unfocusedContainerColor = SlateSurface
                ),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            )
            IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = CyanPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Quick Links
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_LINKS.forEach { (label, url) ->
                SuggestionChip(
                    onClick = {
                        address = url
                        currentUrl = url
                        webViewRef?.loadUrl(url)
                    },
                    label = { Text(label, fontSize = 10.sp, color = TextPrimary) }
                )
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = CyanPrimary,
                trackColor = SlateCard
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            modifier = Modifier.fillMaxSize().weight(1f)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            safeBrowsingEnabled = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            mediaPlaybackRequiresUserGesture = true
                            setSupportMultipleWindows(false)
                            userAgentString = settings.userAgentString + " ModelTrainerSecure/3.0"
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    address = url
                                    if (url.contains("access_token=")) {
                                        val frag = url.substringAfter("access_token=").substringBefore("&")
                                        if (frag.length > 20) {
                                            onTokenDetected(frag)
                                        }
                                    }
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                if (shieldsOn) {
                                    val host = request?.url?.host?.lowercase().orEmpty()
                                    if (BLOCKED_TRACKER_HOSTS.any { host.contains(it) }) {
                                        blockedCount++
                                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val u = request?.url?.toString().orEmpty()
                                if (u.startsWith("http://")) {
                                    view?.loadUrl(u.replaceFirst("http://", "https://"))
                                    return true
                                }
                                return false
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Strict TLS: block invalid certificates like Chrome/Brave
                                handler?.cancel()
                            }
                        }
                        loadUrl(initialUrl)
                    }
                }
            )
        }
    }
}
