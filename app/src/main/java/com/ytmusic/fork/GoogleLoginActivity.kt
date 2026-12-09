package com.ytmusic.fork

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Clean, official-style dark OAuth screen for Google / YouTube Music sign-in & account switching.
 * Opens Google's official Material 3 AccountChooser directly (no legacy Android 4.0 AccountManager dialog),
 * styled like an official Chrome Custom Tab with dark theme, lock badge, smooth loading veil, and
 * automatic SAPISID + visitorData cookie capture for full 2-way YouTube Music sync.
 */
class GoogleLoginActivity : ComponentActivity() {

    private var webViewRef: WebView? = null
    private var completed = false
    private var forceChooserMode = false
    private var userInteractedWithChooser = false

    private var loadProgress by mutableIntStateOf(0)
    private var hasPaintedFirstPage by mutableStateOf(false)
    private var currentHost by mutableStateOf("accounts.google.com")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        forceChooserMode = intent.getBooleanExtra(EXTRA_FORCE_CHOOSER, false)

        val darkSurface = AndroidColor.parseColor("#131316")
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkSurface),
            navigationBarStyle = SystemBarStyle.dark(darkSurface)
        )

        setContent {
            val bgDark = Color(0xFF0E0E11)
            val barDark = Color(0xFF141418)
            val googleBlue = Color(0xFF8AB4F8)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgDark)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Sleek Chrome-Custom-Tab / Official OAuth Top Bar
                Surface(
                    color = barDark,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = if (forceChooserMode) "Смена аккаунта Google" else "Вход через Google",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF81C995),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = currentHost,
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Обновить",
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = googleBlue,
                        trackColor = Color.White.copy(alpha = 0.08f)
                    )
                } else {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }

                // WebView container with smooth dark loading veil (zero white flash!)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(bgDark)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            createAuthWebView(ctx).also { wv ->
                                webViewRef = wv
                                val targetUrl = if (forceChooserMode) {
                                    "$GOOGLE_MUSIC_LOGIN_URL&prompt=select_account"
                                } else {
                                    GOOGLE_MUSIC_LOGIN_URL
                                }
                                wv.loadUrl(targetUrl)
                            }
                        }
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !hasPaintedFirstPage,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(bgDark),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.dp,
                                    color = googleBlue
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Подключаемся к Google…",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun createAuthWebView(context: Context): WebView {
        return WebView(context).apply {
            setBackgroundColor(AndroidColor.parseColor("#0E0E11"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isAlgorithmicDarkeningAllowed = true
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    forceDark = WebSettings.FORCE_DARK_ON
                }
                // Keep native WebView UA intact so User-Agent matches Sec-CH-UA Client Hints
                // (spoofing UA causes Google's "browser may not be secure" mismatch check).
            }

            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                    if (newProgress >= 45) {
                        hasPaintedFirstPage = true
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val scheme = request.url?.scheme?.lowercase().orEmpty()
                    if (scheme != "https" && scheme != "http") return true
                    val host = request.url?.host?.lowercase().orEmpty()
                    if (host.isNotBlank()) currentHost = host
                    if (host.contains("accounts.google")) {
                        userInteractedWithChooser = true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    url?.let {
                        val host = runCatching { android.net.Uri.parse(it).host }.getOrNull()
                        if (!host.isNullOrBlank()) currentHost = host
                    }
                    if (url?.contains("accounts.google.") == true) {
                        userInteractedWithChooser = true
                    }
                    checkForAuthCookies(view, url)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    hasPaintedFirstPage = true
                    CookieManager.getInstance().flush()
                    checkForAuthCookies(view, url)
                }
            }
        }
    }

    private fun checkForAuthCookies(view: WebView, url: String?) {
        if (completed || url.isNullOrBlank()) return
        if (!url.startsWith("https://music.youtube.com")) return

        if (forceChooserMode && !userInteractedWithChooser) return

        val cm = CookieManager.getInstance()
        val cookies = cm.getCookie("https://music.youtube.com").orEmpty()
        val hasSapisid = cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=")
        if (!hasSapisid) return

        completed = true
        cm.flush()

        view.evaluateJavascript(
            "(function(){try{return JSON.stringify({v:window.ytcfg&&ytcfg.get('VISITOR_DATA')||'',d:window.ytcfg&&ytcfg.get('DATASYNC_ID')||''});}catch(e){return '{}';}})();"
        ) { raw ->
            var visitor: String? = null
            var syncId: String? = null
            try {
                val unquoted = raw?.trim()?.removeSurrounding("\"")?.replace("\\\"", "\"")
                if (!unquoted.isNullOrBlank()) {
                    val obj = org.json.JSONObject(unquoted)
                    visitor = obj.optString("v").takeIf { it.isNotBlank() }
                    syncId = obj.optString("d").takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
            }
            val app = application as YtmApplication
            app.authManager.saveSession(
                cookies = cookies,
                visitorData = visitor,
                dataSyncId = syncId
            )
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun onDestroy() {
        webViewRef?.stopLoading()
        webViewRef?.destroy()
        webViewRef = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_FORCE_CHOOSER = "force_chooser"
        const val EXTRA_PICK_SYSTEM_ACCOUNT = "pick_system_account"

        private const val GOOGLE_MUSIC_LOGIN_URL =
            "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

        fun createIntent(
            context: Context,
            forceChooser: Boolean = false,
            pickSystemAccount: Boolean = false
        ): Intent = Intent(context, GoogleLoginActivity::class.java).apply {
            putExtra(EXTRA_FORCE_CHOOSER, forceChooser)
            putExtra(EXTRA_PICK_SYSTEM_ACCOUNT, pickSystemAccount)
        }
    }
}
