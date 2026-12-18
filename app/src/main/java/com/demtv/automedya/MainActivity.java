package com.demtv.automedya;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private ActivityResultLauncher<String[]> openM3uLauncher;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        openM3uLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    try {
                        InputStream is = getContentResolver().openInputStream(uri);
                        if (is != null) {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                            StringBuilder sb = new StringBuilder();
                            String line;
                            while ((line = reader.readLine()) != null) {
                                sb.append(line).append("\n");
                            }
                            reader.close();
                            final String escaped = JSONObject.quote(sb.toString());
                            webView.post(() -> webView.evaluateJavascript("window.onNativeM3uLoaded(" + escaped + ");", null));
                        }
                    } catch (Exception e) {
                        final String errEscaped = JSONObject.quote(e.getMessage() != null ? e.getMessage() : "Dosya hatasi");
                        webView.post(() -> webView.evaluateJavascript("alert('Dosya okunamadi: ' + " + errEscaped + ");", null));
                    }
                }
            }
        );

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String url = request.getUrl().toString();
                    if (url.contains("tamirciustam.com") || url.startsWith("https://github.com")) {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        return true;
                    }
                }
                return false;
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        webView.loadUrl("file:///android_asset/index.html");
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            webView.evaluateJavascript("window.nextChannel();", null);
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            webView.evaluateJavascript("window.prevChannel();", null);
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            webView.evaluateJavascript("window.togglePlay();", null);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void pickM3uFile() {
            runOnUiThread(() -> openM3uLauncher.launch(new String[]{"*/*"}));
        }

        @JavascriptInterface
        public void fetchUrlText(final String urlStr) {
            new Thread(() -> {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("User-Agent", "DemTV-AndroidAuto/14.0");
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line).append("\n");
                    }
                    reader.close();
                    final String escaped = JSONObject.quote(sb.toString());
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeM3uLoaded(" + escaped + ");", null));
                } catch (Exception e) {
                    final String errEscaped = JSONObject.quote(e.getMessage() != null ? e.getMessage() : "Baglanti hatasi");
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeM3uError(" + errEscaped + ");", null));
                }
            }).start();
        }

        @JavascriptInterface
        public void askGoogleGemini(final String prompt) {
            runOnUiThread(() -> {
                try {
                    Intent geminiIntent = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
                    if (geminiIntent != null) {
                        geminiIntent.setAction(Intent.ACTION_SEND);
                        geminiIntent.setType("text/plain");
                        geminiIntent.putExtra(Intent.EXTRA_TEXT, prompt);
                        startActivity(geminiIntent);
                    } else {
                        Intent webIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app?q=" + Uri.encode(prompt)));
                        startActivity(webIntent);
                    }
                } catch (Exception e) {
                    Intent fallback = new Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com"));
                    startActivity(fallback);
                }
            });
        }

        @JavascriptInterface
        public void openExternalUrl(final String url) {
            runOnUiThread(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        }

        @JavascriptInterface
        public void checkGitHubUpdate(final String repoSlug) {
            new Thread(() -> {
                try {
                    String apiUrl = "https://api.github.com/repos/" + repoSlug + "/releases/latest";
                    HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                    reader.close();
                    final String escaped = JSONObject.quote(sb.toString());
                    runOnUiThread(() -> webView.evaluateJavascript("window.onUpdateCheckResult(" + escaped + ");", null));
                } catch (Exception e) {
                    runOnUiThread(() -> webView.evaluateJavascript("window.onUpdateCheckResult(null);", null));
                }
            }).start();
        }
    }
}
