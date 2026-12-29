package ir.yardarspro.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.util.Base64;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 4102;
    private static final int SAVE_FILE_REQUEST = 4103;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private byte[] pendingSaveBytes;
    private String pendingSaveMime = "application/octet-stream";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(false);
        webView.addJavascriptInterface(new AndroidBridge(), "YDPAndroid");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent;
                try {
                    intent = params.createIntent();
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                } catch (Exception e) {
                    intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                try { startActivityForResult(intent, FILE_CHOOSER_REQUEST); }
                catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "فایل‌منیجر در دسترس نیست", Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });
        if (state == null) webView.loadUrl("file:///android_asset/index.html");
        else webView.restoreState(state);
    }

    private class AndroidBridge {
        @JavascriptInterface public void showToast(String message) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface public void openPdf(String fileName, String base64) {
            try {
                if (base64 == null || base64.length() > 56000000) {
                    showToast("حجم فایل PDF بیش از حد مجاز است.");
                    return;
                }
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (bytes.length < 5 || bytes.length > 40 * 1024 * 1024) {
                    showToast("فایل PDF خالی یا بزرگ‌تر از ۴۰ مگابایت است.");
                    return;
                }
                File file = new File(getCacheDir(), "ydp_preview.pdf");
                try (FileOutputStream out = new FileOutputStream(file)) { out.write(bytes); }
                runOnUiThread(() -> {
                    Intent intent = new Intent(MainActivity.this, PdfPreviewActivity.class);
                    intent.putExtra(PdfPreviewActivity.EXTRA_PATH, file.getAbsolutePath());
                    intent.putExtra(PdfPreviewActivity.EXTRA_NAME, fileName == null ? "سند PDF" : fileName);
                    startActivity(intent);
                });
            } catch (Exception e) {
                showToast("باز کردن PDF ناموفق بود: " + e.getMessage());
            }
        }

        @JavascriptInterface public void save(String fileName, String mime, String base64) {
            try {
                if (base64 == null || base64.length() > 56000000) {
                    showToast("فایل برای ذخیره بیش از حد بزرگ است.");
                    return;
                }
                pendingSaveBytes = Base64.decode(base64, Base64.DEFAULT);
                pendingSaveMime = (mime == null || mime.isEmpty()) ? "application/octet-stream" : mime;
                runOnUiThread(() -> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(pendingSaveMime);
                    intent.putExtra(Intent.EXTRA_TITLE, (fileName == null || fileName.isEmpty()) ? "YarDarsPro-file" : fileName);
                    try { startActivityForResult(intent, SAVE_FILE_REQUEST); }
                    catch (ActivityNotFoundException e) { pendingSaveBytes = null; showToast("ذخیره‌ساز فایل در دسترس نیست."); }
                });
            } catch (Exception e) { showToast("آماده‌سازی فایل برای ذخیره ناموفق بود."); }
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) results[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) results = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(results);
            fileCallback = null;
        } else if (requestCode == SAVE_FILE_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingSaveBytes != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out != null) { out.write(pendingSaveBytes); out.flush(); Toast.makeText(this, "فایل ذخیره شد.", Toast.LENGTH_SHORT).show(); }
                } catch (Exception e) { Toast.makeText(this, "ذخیره فایل ناموفق بود.", Toast.LENGTH_LONG).show(); }
            }
            pendingSaveBytes = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (webView != null) { webView.removeJavascriptInterface("YDPAndroid"); webView.destroy(); }
        super.onDestroy();
    }
}