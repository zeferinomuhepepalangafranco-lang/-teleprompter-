package ao.workdigital.foco;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import java.io.OutputStream;
import java.util.Base64;

public class MainActivity extends Activity {
    private static final int REQUEST_MEDIA_PERMISSIONS = 410;
    private static final int REQUEST_STARTUP_PERMISSIONS = 411;
    private WebView webView;
    private PermissionRequest pendingWebPermission;
    private Uri pendingVideoUri;
    private OutputStream pendingOutput;
    private boolean appLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);

        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.addJavascriptInterface(new AndroidFocoBridge(), "AndroidFoco");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> handleWebPermission(request));
            }
        });

        requestStartupPermissions();
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasAudioPermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestStartupPermissions() {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (!hasCameraPermission()) missing.add(Manifest.permission.CAMERA);
        if (!hasAudioPermission()) missing.add(Manifest.permission.RECORD_AUDIO);
        if (missing.isEmpty()) {
            loadFoco();
        } else {
            requestPermissions(missing.toArray(new String[0]), REQUEST_STARTUP_PERMISSIONS);
        }
    }

    private void loadFoco() {
        if (appLoaded || webView == null) return;
        appLoaded = true;
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    private boolean needsCamera(PermissionRequest request) {
        for (String resource : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) return true;
        }
        return false;
    }

    private boolean needsAudio(PermissionRequest request) {
        for (String resource : request.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) return true;
        }
        return false;
    }

    private void handleWebPermission(PermissionRequest request) {
        if (request == null) return;
        boolean cameraNeeded = needsCamera(request);
        boolean audioNeeded = needsAudio(request);
        boolean cameraGranted = !cameraNeeded || hasCameraPermission();
        boolean audioGranted = !audioNeeded || hasAudioPermission();
        if (cameraGranted && audioGranted) {
            request.grant(request.getResources());
            return;
        }
        if (pendingWebPermission != null) {
            request.deny();
            return;
        }
        pendingWebPermission = request;
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (cameraNeeded && !cameraGranted) missing.add(Manifest.permission.CAMERA);
        if (audioNeeded && !audioGranted) missing.add(Manifest.permission.RECORD_AUDIO);
        requestPermissions(missing.toArray(new String[0]), REQUEST_MEDIA_PERMISSIONS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_STARTUP_PERMISSIONS) {
            loadFoco();
            if (!hasCameraPermission() || !hasAudioPermission()) {
                Toast.makeText(this, "Permite Câmara e Microfone nas definições do Foco para gravar com som.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (requestCode == REQUEST_MEDIA_PERMISSIONS && pendingWebPermission != null) {
            PermissionRequest request = pendingWebPermission;
            pendingWebPermission = null;
            boolean cameraGranted = !needsCamera(request) || hasCameraPermission();
            boolean audioGranted = !needsAudio(request) || hasAudioPermission();
            if (cameraGranted && audioGranted) request.grant(request.getResources());
            else request.deny();
        }
    }

    private class AndroidFocoBridge {
        @JavascriptInterface
        public synchronized boolean beginSave(String fileName, String mimeType, long expectedSize) {
            try {
                abortSave();
                String safeName = fileName == null ? "foco-video.mp4" : fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
                if (!safeName.toLowerCase().endsWith(".mp4") && !safeName.toLowerCase().endsWith(".webm")) {
                    safeName += mimeType != null && mimeType.contains("mp4") ? ".mp4" : ".webm";
                }
                String type = (mimeType == null || mimeType.isEmpty()) ? "video/mp4" : mimeType;
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, type);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Foco");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                pendingVideoUri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
                if (pendingVideoUri == null) return false;
                pendingOutput = getContentResolver().openOutputStream(pendingVideoUri, "w");
                if (pendingOutput == null) { abortSave(); return false; }
                return true;
            } catch (Exception e) {
                abortSave();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean appendChunk(String base64Chunk) {
            try {
                if (pendingOutput == null || base64Chunk == null) return false;
                byte[] bytes = Base64.getDecoder().decode(base64Chunk);
                pendingOutput.write(bytes);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public synchronized String finishSave() {
            try {
                if (pendingOutput == null || pendingVideoUri == null) return null;
                pendingOutput.flush();
                pendingOutput.close();
                pendingOutput = null;
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(pendingVideoUri, done, null, null);
                String result = "Movies/Foco";
                pendingVideoUri = null;
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Vídeo guardado em Movies/Foco", Toast.LENGTH_LONG).show());
                return result;
            } catch (Exception e) {
                abortSave();
                return null;
            }
        }

        @JavascriptInterface
        public synchronized void abortSave() {
            try { if (pendingOutput != null) pendingOutput.close(); } catch (Exception ignored) {}
            pendingOutput = null;
            if (pendingVideoUri != null) {
                try { getContentResolver().delete(pendingVideoUri, null, null); } catch (Exception ignored) {}
            }
            pendingVideoUri = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.removeJavascriptInterface("AndroidFoco");
            webView.destroy();
        }
        super.onDestroy();
    }
}
