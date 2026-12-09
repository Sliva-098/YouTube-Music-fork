package com.ytmusic.fork

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Dedicated OAuth screen for Google / YouTube Music sign-in & account switching.
 * - Supports Android's native system Google account email picker (AccountManager.newChooseAccountIntent)
 *   to pre-fill Email into Google AccountChooser without manual typing.
 * - Supports 1-tap switching among previously signed-in Google sessions via AccountChooser.
 * - Captures YouTube Music cookies (SAPISID) + visitorData so likes, playlists, and recommendations
 *   stay 100% synced with official YouTube Music on PC & mobile.
 */
class GoogleLoginActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var completed = false
    private var forceChooserMode = false
    private var userInteractedWithChooser = false

    private val systemAccountPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val chosenEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        loadGoogleChooser(prefillEmail = chosenEmail)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        forceChooserMode = intent.getBooleanExtra(EXTRA_FORCE_CHOOSER, false)
        val launchSystemPicker = intent.getBooleanExtra(EXTRA_PICK_SYSTEM_ACCOUNT, false)

        val darkBg = Color.parseColor("#030303")
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkBg),
            navigationBarStyle = SystemBarStyle.dark(darkBg)
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(darkBg)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            val padH = dp(12)
            val padV = dp(10)
            setPadding(padH, padV, padH, padV)
        }

        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Закрыть"
            setOnClickListener { finish() }
        }

        val titleView = TextView(this).apply {
            text = if (forceChooserMode) "Выбор Google Аккаунта" else "Вход в Google Аккаунт"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val pickAccountBtn = TextView(this).apply {
            text = "Аккаунты"
            setTextColor(Color.parseColor("#8AB4F8"))
            textSize = 14f
            setPadding(dp(10), dp(6), dp(6), dp(6))
            setOnClickListener { launchNativeGoogleAccountPicker() }
        }

        topBar.addView(closeBtn)
        topBar.addView(titleView)
        topBar.addView(pickAccountBtn)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3))
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                val cleanUa = WebSettings.getDefaultUserAgent(this@GoogleLoginActivity)
                    .replace("; wv", "")
                    .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
                userAgentString = cleanUa
            }

            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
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
                    if (host.contains("accounts.google")) {
                        userInteractedWithChooser = true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (url?.contains("accounts.google.") == true) {
                        userInteractedWithChooser = true
                    }
                    checkForAuthCookies(view, url)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    checkForAuthCookies(view, url)
                }
            }
        }

        root.addView(topBar)
        root.addView(progressBar)
        root.addView(webView)

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setContentView(root)

        if (launchSystemPicker) {
            launchNativeGoogleAccountPicker()
        } else {
            loadGoogleChooser(prefillEmail = null)
        }
    }

    private fun launchNativeGoogleAccountPicker() {
        try {
            val pickIntent = AccountManager.newChooseAccountIntent(
                null,
                null,
                arrayOf("com.google"),
                null,
                null,
                null,
                null
            )
            systemAccountPickerLauncher.launch(pickIntent)
        } catch (_: Exception) {
            loadGoogleChooser(prefillEmail = null)
        }
    }

    private fun loadGoogleChooser(prefillEmail: String?) {
        val base = Uri.parse(GOOGLE_ACCOUNT_CHOOSER_URL).buildUpon()
        if (!prefillEmail.isNullOrBlank()) {
            base.appendQueryParameter("Email", prefillEmail)
        }
        webView.loadUrl(base.build().toString())
    }

    private fun checkForAuthCookies(view: WebView, url: String?) {
        if (completed || url.isNullOrBlank()) return
        if (!url.startsWith("https://music.youtube.com")) return

        // In forced account-switch mode, make sure we actually visited AccountChooser before capturing.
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
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_FORCE_CHOOSER = "force_chooser"
        const val EXTRA_PICK_SYSTEM_ACCOUNT = "pick_system_account"

        private const val GOOGLE_ACCOUNT_CHOOSER_URL =
            "https://accounts.google.com/AccountChooser?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

        fun createIntent(
            context: android.content.Context,
            forceChooser: Boolean = false,
            pickSystemAccount: Boolean = false
        ): Intent = Intent(context, GoogleLoginActivity::class.java).apply {
            putExtra(EXTRA_FORCE_CHOOSER, forceChooser)
            putExtra(EXTRA_PICK_SYSTEM_ACCOUNT, pickSystemAccount)
        }
    }
}
