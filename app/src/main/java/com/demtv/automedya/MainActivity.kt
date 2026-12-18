package com.demtv.automedya

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    private val openM3uLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = contentResolver.openInputStream(uri)
                if (inputStream != null) {
                    val content = BufferedReader(InputStreamReader(inputStream)).use { it.readText() }
                    val escaped = JSONObject.quote(content)
                    webView.post {
                        webView.evaluateJavascript("window.onNativeM3uLoaded($escaped);", null)
                    }
                }
            } catch (e: Exception) {
                val errEscaped = JSONObject.quote(e.message ?: "Bilinmeyen hata")
                webView.post {
                    webView.evaluateJavascript("alert('Dosya okunamadi: ' + $errEscaped);", null)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()

        webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true
        webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.contains("tamirciustam.com") || url.startsWith("https://github.com")) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    return true
                }
                return false
            }
        }
        webView.webChromeClient = WebChromeClient()
        webView.loadUrl("file:///android_asset/index.html")
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            webView.evaluateJavascript("window.nextChannel();", null)
            return true
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            webView.evaluateJavascript("window.prevChannel();", null)
            return true
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            webView.evaluateJavascript("window.togglePlay();", null)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun pickM3uFile() {
            runOnUiThread {
                openM3uLauncher.launch(arrayOf("*/*"))
            }
        }

        @JavascriptInterface
        fun fetchUrlText(urlStr: String) {
            Thread {
                try {
                    val conn = URL(urlStr).openConnection() as HttpURLConnection
                    conn.connectTimeout = 10000
                    conn.readTimeout = 15000
                    conn.setRequestProperty("User-Agent", "DemTV-AndroidAuto/11.0")
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val escaped = JSONObject.quote(text)
                    runOnUiThread {
                        webView.evaluateJavascript("window.onNativeM3uLoaded($escaped);", null)
                    }
                } catch (e: Exception) {
                    val errEscaped = JSONObject.quote(e.message ?: "Baglanti hatasi")
                    runOnUiThread {
                        webView.evaluateJavascript("window.onNativeM3uError($errEscaped);", null)
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun askGoogleGemini(prompt: String) {
            runOnUiThread {
                try {
                    val geminiIntent = packageManager.getLaunchIntentForPackage("com.google.android.apps.bard")
                    if (geminiIntent != null) {
                        geminiIntent.action = Intent.ACTION_SEND
                        geminiIntent.type = "text/plain"
                        geminiIntent.putExtra(Intent.EXTRA_TEXT, prompt)
                        startActivity(geminiIntent)
                    } else {
                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app?q=" + Uri.encode(prompt)))
                        startActivity(webIntent)
                    }
                } catch (e: Exception) {
                    val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com"))
                    startActivity(fallback)
                }
            }
        }

        @JavascriptInterface
        fun openExternalUrl(url: String) {
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }

        @JavascriptInterface
        fun checkGitHubUpdate(repoSlug: String) {
            Thread {
                try {
                    val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
                    val conn = URL(apiUrl).openConnection() as HttpURLConnection
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                    val json = conn.inputStream.bufferedReader().use { it.readText() }
                    val escaped = JSONObject.quote(json)
                    runOnUiThread {
                        webView.evaluateJavascript("window.onUpdateCheckResult($escaped);", null)
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        webView.evaluateJavascript("window.onUpdateCheckResult(null);", null)
                    }
                }
            }.start()
        }
    }
}
