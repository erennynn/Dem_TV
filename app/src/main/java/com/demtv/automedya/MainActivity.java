package com.demtv.automedya;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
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
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private SpeechRecognizer speechRecognizer;

    private final ActivityResultLauncher<String> micPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            if (isGranted) {
                startListeningVoice();
            } else {
                webView.evaluateJavascript("window.onVoiceStatus('Mikrofon izni verilmedi');", null);
            }
        });

    private final ActivityResultLauncher<String[]> openM3uLauncher =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) {
                try (InputStream is = getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(new InputStreamReader(is))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line).append("\n");
                    }
                    String quoted = JSONObject.quote(sb.toString());
                    webView.post(() -> webView.evaluateJavascript("window.onNativeM3uLoaded(" + quoted + ");", null));
                } catch (Exception e) {
                    String err = JSONObject.quote(String.valueOf(e.getMessage()));
                    webView.post(() -> webView.evaluateJavascript("window.onNativeM3uError(" + err + ");", null));
                }
            }
        });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        webView = new WebView(this);
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.contains("tamirciustam.com") || url.startsWith("https://github.com")) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    return true;
                }
                return false;
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        webView.loadUrl("file:///android_asset/index.html");
    }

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

    private void startListeningVoice() {
        runOnUiThread(() -> {
            if (speechRecognizer != null) {
                speechRecognizer.destroy();
            }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");

            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    webView.evaluateJavascript("window.onVoiceStatus('Dinliyorum...');", null);
                }
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override
                public void onEndOfSpeech() {
                    webView.evaluateJavascript("window.onVoiceStatus('İşleniyor...');", null);
                }
                @Override
                public void onError(int error) {
                    webView.evaluateJavascript("window.onVoiceStatus('');", null);
                }
                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        String cmd = JSONObject.quote(matches.get(0));
                        webView.evaluateJavascript("window.onVoiceCommand(" + cmd + ");", null);
                    }
                    webView.evaluateJavascript("window.onVoiceStatus('');", null);
                }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            speechRecognizer.startListening(intent);
        });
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
        public void startVoiceAssistant() {
            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                startListeningVoice();
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        }

        @JavascriptInterface
        public void pickM3uFile() {
            runOnUiThread(() -> openM3uLauncher.launch(new String[]{"*/*"}));
        }

        @JavascriptInterface
        public void fetchUrlText(String urlStr) {
            new Thread(() -> {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("User-Agent", "DemTV-AndroidAuto/18.0");
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append("\n");
                    }
                    String quoted = JSONObject.quote(sb.toString());
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeM3uLoaded(" + quoted + ");", null));
                } catch (Exception e) {
                    String err = JSONObject.quote(String.valueOf(e.getMessage()));
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeM3uError(" + err + ");", null));
                }
            }).start();
        }

        @JavascriptInterface
        public void checkGitHubUpdate(boolean autoInstall) {
            new Thread(() -> {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/erennynn/Dem_TV/releases/latest").openConnection();
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                    String jsonStr = sb.toString();
                    String quoted = JSONObject.quote(jsonStr);
                    runOnUiThread(() -> webView.evaluateJavascript("window.onUpdateCheckResult(" + quoted + ", " + autoInstall + ");", null));
                } catch (Exception e) {
                    runOnUiThread(() -> webView.evaluateJavascript("window.onUpdateCheckResult(null, " + autoInstall + ");", null));
                }
            }).start();
        }

        @JavascriptInterface
        public void downloadAndInstallApk(String apkUrl) {
            new Thread(() -> {
                try {
                    runOnUiThread(() -> webView.evaluateJavascript("window.onDownloadStatus('Yeni sürüm otomatik indiriliyor...');", null));
                    HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                    conn.setInstanceFollowRedirects(true);
                    File apkFile = new File(getCacheDir(), "DemTV_update.apk");
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream out = new FileOutputStream(apkFile)) {
                        byte[] buf = new byte[8192];
                        int len;
                        while ((len = in.read(buf)) != -1) {
                            out.write(buf, 0, len);
                        }
                    }
                    runOnUiThread(() -> {
                        webView.evaluateJavascript("window.onDownloadStatus('Yükleme ekranı açılıyor...');", null);
                        Uri apkUri = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", apkFile);
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(install);
                    });
                } catch (Exception e) {
                    String err = JSONObject.quote(String.valueOf(e.getMessage()));
                    runOnUiThread(() -> webView.evaluateJavascript("window.onDownloadStatus('İndirme hatası: ' + " + err + ");", null));
                }
            }).start();
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            runOnUiThread(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        }
    }
}
