package ir.yardarspro.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;

public class PdfPreviewActivity extends Activity {
    public static final String EXTRA_PATH = "pdf_path";
    public static final String EXTRA_NAME = "pdf_name";
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private ImageView image;
    private TextView pageLabel;
    private int pageIndex = 0;
    private Bitmap currentBitmap;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(245, 246, 250));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(12, 10, 12, 10);
        bar.setBackgroundColor(Color.WHITE);
        TextView title = new TextView(this);
        title.setText(getIntent().getStringExtra(EXTRA_NAME) == null ? "نمایش PDF" : getIntent().getStringExtra(EXTRA_NAME));
        title.setTextColor(Color.BLACK);
        title.setTextSize(15);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button previous = new Button(this); previous.setText("قبلی");
        Button next = new Button(this); next.setText("بعدی");
        bar.addView(previous); bar.addView(next);
        pageLabel = new TextView(this);
        pageLabel.setTextColor(Color.DKGRAY);
        pageLabel.setGravity(Gravity.CENTER);
        pageLabel.setPadding(8, 6, 8, 6);
        ScrollView scroll = new ScrollView(this);
        image = new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(8, 8, 8, 8);
        scroll.addView(image, new ScrollView.LayoutParams(-1, -2));
        root.addView(bar);
        root.addView(pageLabel);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        previous.setOnClickListener(v -> showPage(pageIndex - 1));
        next.setOnClickListener(v -> showPage(pageIndex + 1));
        try {
            File file = new File(getIntent().getStringExtra(EXTRA_PATH));
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(descriptor);
            if (renderer.getPageCount() == 0) throw new IOException("PDF خالی است");
            showPage(0);
        } catch (Exception e) {
            Toast.makeText(this, "نمایش PDF ممکن نیست: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void showPage(int index) {
        if (renderer == null || index < 0 || index >= renderer.getPageCount()) return;
        try (PdfRenderer.Page page = renderer.openPage(index)) {
            int targetWidth = Math.max(600, getResources().getDisplayMetrics().widthPixels - 24);
            float scale = Math.min(3.0f, (float) targetWidth / page.getWidth());
            int width = Math.max(1, (int) (page.getWidth() * scale));
            int height = Math.max(1, (int) (page.getHeight() * scale));
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            if (currentBitmap != null && !currentBitmap.isRecycled()) currentBitmap.recycle();
            currentBitmap = bitmap;
            image.setImageBitmap(bitmap);
            pageIndex = index;
            pageLabel.setText("صفحه " + (pageIndex + 1) + " از " + renderer.getPageCount());
        } catch (Exception e) {
            Toast.makeText(this, "خطا در نمایش صفحه PDF", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onDestroy() {
        if (currentBitmap != null && !currentBitmap.isRecycled()) currentBitmap.recycle();
        if (renderer != null) renderer.close();
        if (descriptor != null) try { descriptor.close(); } catch (IOException ignored) {}
        super.onDestroy();
    }
}