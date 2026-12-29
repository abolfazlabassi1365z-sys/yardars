package ir.yardarspro.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 4102;
    private static final int SAVE_FILE_REQUEST = 4103;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private byte[] pendingSaveBytes;
    private String pendingSaveMime = "application/octet-stream";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(false);
        webView.addJavascriptInterface(new AndroidBridge(), "YDPAndroid");
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("appassets.androidplatform.net".equals(uri.getHost()) && uri.getPath() != null && uri.getPath().startsWith("/assets/")) {
                    String path = Uri.decode(uri.getPath().substring("/assets/".length()));
                    if (path.contains("..") || path.startsWith("/")) return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    try {
                        InputStream stream = getAssets().open(path);
                        String mime = mimeType(path);
                        String encoding = mime.startsWith("text/") || mime.contains("json") || mime.contains("javascript") ? "UTF-8" : null;
                        return new WebResourceResponse(mime, encoding, stream);
                    } catch (Exception ignored) {
                        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }
        });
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
        if (state == null) webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
        else webView.restoreState(state);
    }

    private String mimeType(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json") || p.endsWith(".webmanifest")) return "application/json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".wasm")) return "application/wasm";
        return "application/octet-stream";
    }

    private class AndroidBridge {
        @JavascriptInterface public void showToast(String message) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface public String extractPdfText(String base64) {
            try {
                if (base64 == null || base64.length() > 70000000) return "__YDP_ERROR__حجم PDF بیش از حد مجاز است.";
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (bytes.length < 5 || bytes.length > 50 * 1024 * 1024) return "__YDP_ERROR__حجم PDF باید کمتر از ۵۰ مگابایت باشد.";
                try (PDDocument document = PDDocument.load(new ByteArrayInputStream(bytes))) {
                    if (document.getNumberOfPages() > 400) return "__YDP_ERROR__هر فایل PDF حداکثر ۴۰۰ صفحه می‌تواند داشته باشد.";
                    String extracted = new PDFTextStripper().getText(document);
                    if (extracted == null || extracted.trim().length() < 80) return "__YDP_ERROR__متن قابل استخراج پیدا نشد؛ احتمالاً PDF اسکن‌شده است.";
                    return extracted.length() > 180000 ? extracted.substring(0, 180000) : extracted;
                }
            } catch (Exception e) {
                return "__YDP_ERROR__خواندن PDF ناموفق بود؛ فایل خراب، رمزدار یا ناسازگار است.";
            }
        }

        @JavascriptInterface public void openPdf(String fileName, String base64) {
            try {
                if (base64 == null || base64.length() > 56000000) { showToast("حجم فایل PDF بیش از حد مجاز است."); return; }
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (bytes.length < 5 || bytes.length > 40 * 1024 * 1024) { showToast("فایل PDF خالی یا بزرگ‌تر از ۴۰ مگابایت است."); return; }
                File file = new File(getCacheDir(), "ydp_preview.pdf");
                try (FileOutputStream out = new FileOutputStream(file)) { out.write(bytes); }
                runOnUiThread(() -> {
                    Intent intent = new Intent(MainActivity.this, PdfPreviewActivity.class);
                    intent.putExtra(PdfPreviewActivity.EXTRA_PATH, file.getAbsolutePath());
                    intent.putExtra(PdfPreviewActivity.EXTRA_NAME, fileName == null ? "سند PDF" : fileName);
                    startActivity(intent);
                });
            } catch (Exception e) { showToast("باز کردن PDF ناموفق بود."); }
        }

        @JavascriptInterface public void save(String fileName, String mime, String base64) {
            try {
                if (base64 == null || base64.length() > 56000000) { showToast("فایل برای ذخیره بیش از حد بزرگ است."); return; }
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

        @JavascriptInterface public void printHtml(String title, String html) {
            if (html == null || html.length() > 3000000) { showToast("محتوای چاپ بیش از حد مجاز است."); return; }
            runOnUiThread(() -> startPrint(title, html));
        }
    }

    private void startPrint(String title, String html) {
        if (android.os.Build.VERSION.SDK_INT < 19) { Toast.makeText(this, "چاپ در این نسخه اندروید پشتیبانی نمی‌شود.", Toast.LENGTH_LONG).show(); return; }
        WebView printView = new WebView(this);
        printView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                PrintManager manager = (PrintManager) getSystemService(PRINT_SERVICE);
                if (manager == null) { Toast.makeText(MainActivity.this, "سرویس چاپ در دسترس نیست.", Toast.LENGTH_LONG).show(); return; }
                PrintAttributes attributes = new PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setResolution(new PrintAttributes.Resolution("ydp", "YarDarsPro", 300, 300))
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build();
                manager.print(title == null ? "YarDarsPro" : title, printView.createPrintDocumentAdapter(title), attributes);
            }
        });
        printView.loadDataWithBaseURL("https://appassets.androidplatform.net/assets/", html, "text/html", "UTF-8", null);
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