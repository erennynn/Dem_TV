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

    private val openM3uDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { stream ->
                    val content = BufferedReader(InputStreamReader(stream)).readText()
                    val jsonSafe = JSONObject.quote(content)
                    runOnUiThread {
                        webView.evaluateJavascript("window.onNativeM3uLoaded($jsonSafe);", null)
                    }
                }
            } catch (e: Exception) {
                val errSafe = JSONObject.quote(e.message ?: "Dosya okunamadi")
                runOnUiThread {
                    webView.evaluateJavascript("window.onNativeM3uError($errSafe);", null)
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

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()

        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun hideSystemUI() {
        @Suppress("DEPRECATION")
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    webView.evaluateJavascript("window.handleHardwareMediaKey('next');", null)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    webView.evaluateJavascript("window.handleHardwareMediaKey('prev');", null)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    webView.evaluateJavascript("window.handleHardwareMediaKey('playpause');", null)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun openFilePicker() {
            runOnUiThread {
                try {
                    openM3uDocumentLauncher.launch(arrayOf("*/*"))
                } catch (e: Exception) {
                    val errSafe = JSONObject.quote(e.message ?: "Dosya secici acilamadi")
                    webView.evaluateJavascript("window.onNativeM3uError($errSafe);", null)
                }
            }
        }

        @JavascriptInterface
        fun fetchM3uUrl(urlStr: String) {
            Thread {
                try {
                    val url = URL(urlStr)
                    val conn = url.openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 15000
                    conn.setRequestProperty("User-Agent", "DemTV-AndroidAuto/6.0")
                    val content = BufferedReader(InputStreamReader(conn.inputStream)).readText()
                    val jsonSafe = JSONObject.quote(content)
                    runOnUiThread {
                        webView.evaluateJavascript("window.onNativeM3uLoaded($jsonSafe);", null)
                    }
                } catch (e: Exception) {
                    val errSafe = JSONObject.quote(e.message ?: "Link indirilemedi")
                    runOnUiThread {
                        webView.evaluateJavascript("window.onNativeM3uError($errSafe);", null)
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun openExoPlayer(streamUrl: String, title: String) {
            runOnUiThread {
                val intent = Intent(this@MainActivity, PlayerActivity::class.java).apply {
                    putExtra("STREAM_URL", streamUrl)
                    putExtra("STREAM_TITLE", title)
                }
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun checkGitHubUpdate(repoApiUrl: String, currentVersion: String) {
            Thread {
                try {
                    val url = URL(repoApiUrl)
                    val conn = url.openConnection() as HttpURLConnection
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                    conn.setRequestProperty("User-Agent", "DemTV-Updater")
                    val code = conn.responseCode
                    if (code == 200) {
                        val resp = BufferedReader(InputStreamReader(conn.inputStream)).readText()
                        val json = JSONObject(resp)
                        val latestTag = json.optString("tag_name", currentVersion)
                        val htmlUrl = json.optString("html_url", "")
                        val safeTag = JSONObject.quote(latestTag)
                        val safeUrl = JSONObject.quote(htmlUrl)
                        runOnUiThread {
                            webView.evaluateJavascript("window.onUpdateCheckResult(true, $safeTag, $safeUrl);", null)
                        }
                    } else {
                        runOnUiThread {
                            webView.evaluateJavascript("window.onUpdateCheckResult(false, '', '');", null)
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        webView.evaluateJavascript("window.onUpdateCheckResult(false, '', '');", null)
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun openExternalBrowser(urlStr: String) {
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlStr)))
                } catch (_: Exception) {}
            }
        }
    }
}
