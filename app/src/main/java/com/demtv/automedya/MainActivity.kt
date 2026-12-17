package com.demtv.automedya

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowManager
import android.webkit.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    private val pickM3uFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            readM3uFromUri(uri)
        } else {
            sendEventToWeb("onM3uError", "Dosya seçimi iptal edildi.")
        }
    }

    inner class AndroidBridge {

        @JavascriptInterface
        fun openM3uFilePicker() {
            runOnUiThread {
                try {
                    pickM3uFileLauncher.launch(arrayOf("*/*"))
                } catch (e: Exception) {
                    sendEventToWeb("onM3uError", "Dosya seçici açılamadı: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun fetchM3uUrl(urlStr: String) {
            Thread {
                try {
                    val trimmed = urlStr.trim()
                    if (trimmed.endsWith(".m3u8", true) || trimmed.endsWith(".ts", true) || trimmed.endsWith(".mp4", true) || trimmed.endsWith(".mkv", true)) {
                        val singleContent = "#EXTM3U\n#EXTINF:-1,Özel Yayın\n$trimmed"
                        sendM3uContentToWeb(singleContent, "Canlı Bağlantı")
                        return@Thread
                    }
                    val url = URL(trimmed)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 20000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) DemTV/4.0")
                        instanceFollowRedirects = true
                    }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val content = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                        sendM3uContentToWeb(content, "URL Listesi")
                    } else {
                        sendEventToWeb("onM3uError", "Sunucu hatası (HTTP $code)")
                    }
                } catch (e: Exception) {
                    sendEventToWeb("onM3uError", "Bağlantı hatası: ${e.localizedMessage ?: "Sunucuya erişilemedi"}")
                }
            }.start()
        }

        @JavascriptInterface
        fun playWithExoPlayer(urlsJson: String, namesJson: String, index: Int) {
            try {
                val uArr = JSONArray(urlsJson)
                val nArr = JSONArray(namesJson)
                val urlsList = ArrayList<String>()
                val namesList = ArrayList<String>()
                for (i in 0 until uArr.length()) {
                    urlsList.add(uArr.getString(i))
                    namesList.add(nArr.optString(i, "Kanal ${i + 1}"))
                }
                val intent = Intent(this@MainActivity, PlayerActivity::class.java).apply {
                    putStringArrayListExtra("STREAM_URLS", urlsList)
                    putStringArrayListExtra("STREAM_NAMES", namesList)
                    putExtra("CURRENT_INDEX", index)
                }
                startActivity(intent)
            } catch (e: Exception) {
                sendEventToWeb("onM3uError", "Oynatıcı başlatılamadı: ${e.message}")
            }
        }

        @JavascriptInterface
        fun openYouTubeApp() {
            runOnUiThread {
                try {
                    val ytIntent = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    if (ytIntent != null) {
                        ytIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(ytIntent)
                    } else {
                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com"))
                        startActivity(webIntent)
                    }
                } catch (e: Exception) {
                    sendEventToWeb("onM3uError", "YouTube açılamadı.")
                }
            }
        }
    }

    private fun readM3uFromUri(uri: Uri) {
        Thread {
            try {
                var fileName = "Yerel Dosya"
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1 && cursor.moveToFirst()) {
                        fileName = cursor.getString(idx)
                    }
                }
                val inputStream = contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    sendEventToWeb("onM3uError", "Dosya okunamadı.")
                    return@Thread
                }
                val content = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { it.readText() }
                sendM3uContentToWeb(content, fileName)
            } catch (e: Exception) {
                sendEventToWeb("onM3uError", "Dosya okuma hatası: ${e.localizedMessage}")
            }
        }.start()
    }

    private fun sendM3uContentToWeb(rawText: String, sourceName: String) {
        val escapedText = JSONArray().put(rawText).toString()
        val escapedSource = JSONArray().put(sourceName).toString()
        runOnUiThread {
            webView.evaluateJavascript("window.receiveNativeM3u($escapedText[0], $escapedSource[0]);", null)
        }
    }

    private fun sendEventToWeb(fnName: String, message: String) {
        val escapedMsg = JSONArray().put(message).toString()
        runOnUiThread {
            webView.evaluateJavascript("window.$fnName($escapedMsg[0]);", null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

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

        webView.addJavascriptInterface(AndroidBridge(), "AndroidNative")
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()

        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
