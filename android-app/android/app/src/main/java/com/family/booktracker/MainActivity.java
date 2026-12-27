package com.family.booktracker;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.HapticFeedbackConstants;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.webkit.WebViewAssetLoader;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final String START = "https://" + HOST + "/assets/index.html";
    static final int REQ_FILE = 41, REQ_PHOTO = 42, REQ_NOTIF = 43;
    static final String CH_SESSION = "session";
    static java.lang.ref.WeakReference<MainActivity> live;
    WebView web;
    ValueCallback<Uri[]> fileCb;
    String photoCb;
    File photoFile;
    String pendingRoute;
    boolean loaded;
    float density;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newFixedThreadPool(3);

    static File blobs(android.content.Context c) { File f = new File(c.getFilesDir(), "blobs"); f.mkdirs(); return f; }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        density = getResources().getDisplayMetrics().density;
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        web = new WebView(this);
        web.setBackgroundColor(0xFF07080B);
        setContentView(web);

        final File blobDir = blobs(this);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .addPathHandler("/_blob/", path -> {
                    try {
                        if (!path.matches("[a-z0-9]{4,60}")) return null;
                        File f = new File(blobDir, path);
                        if (!f.exists()) return null;
                        byte[] b = Files.readAllBytes(f.toPath());
                        WebResourceResponse r = new WebResourceResponse(sniff(b), null, new ByteArrayInputStream(b));
                        java.util.Map<String, String> h = new java.util.HashMap<>();
                        h.put("Cache-Control", "max-age=31536000");
                        h.put("Access-Control-Allow-Origin", "*");
                        r.setResponseHeaders(h);
                        return r;
                    } catch (Exception e) { return null; }
                })
                .build();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "BT");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return loader.shouldInterceptRequest(r.getUrl()); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
            @Override public void onPageFinished(WebView v, String url) { loaded = true; pushInsets(); pushAccent(); deliverRoute(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                String[] accept = p.getAcceptTypes();
                boolean images = accept != null && accept.length > 0 && accept[0].startsWith("image");
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(images ? "image/*" : "*/*");
                try { startActivityForResult(Intent.createChooser(i, null), REQ_FILE); } catch (Exception e) { fileCb = null; return false; }
                return true;
            }
        });
        ViewCompat.setOnApplyWindowInsetsListener(web, (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            lastTop = b.top; lastBottom = b.bottom; pushInsets();
            return insets;
        });
        createChannels();
        handleIntent(getIntent());
        if (state != null) web.restoreState(state); else web.loadUrl(START);
    }

    int lastTop, lastBottom;
    void pushInsets() { if (!loaded) return; js("window.__insets&&window.__insets(" + Math.round(lastTop / density) + "," + Math.round(lastBottom / density) + ")"); }
    void pushAccent() {
        if (Build.VERSION.SDK_INT < 31) return;
        int c = getResources().getColor(android.R.color.system_accent1_300, getTheme());
        js("window.__accent&&window.__accent('" + String.format("#%06X", 0xFFFFFF & c) + "')");
    }
    void js(String code) { ui.post(() -> web.evaluateJavascript(code, null)); }
    static String q(String s) { return JSONObject.quote(s == null ? "" : s); }
    void callback(String id, String value) { if (id != null) js("window.BTcb&&window.BTcb(" + q(id) + "," + q(value) + ")"); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleIntent(i); deliverRoute(); }
    void handleIntent(Intent i) {
        if (i == null) return;
        String r = i.getStringExtra("route");
        if (r == null && i.getData() != null && "booktracker".equals(i.getData().getScheme())) r = i.getData().getHost();
        if (r != null) pendingRoute = r;
    }
    void deliverRoute() {
        if (!loaded || pendingRoute == null) return;
        String r = pendingRoute; pendingRoute = null;
        if (r.startsWith("session:")) js("window.__sessionAction&&window.__sessionAction(" + q(r.substring(8)) + ")");
        else js("window.__route&&window.__route(" + q(r) + ")");
    }

    static String sniff(byte[] b) {
        if (b.length > 12 && b[0] == (byte) 0x89 && b[1] == 'P') return "image/png";
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W') return "image/webp";
        if (b.length > 6 && b[0] == 'G' && b[1] == 'I') return "image/gif";
        return "image/jpeg";
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE && fileCb != null) {
            Uri[] r = null;
            if (res == RESULT_OK && data != null && data.getData() != null) r = new Uri[]{data.getData()};
            fileCb.onReceiveValue(r); fileCb = null; return;
        }
        if (req == REQ_PHOTO) {
            final String cb = photoCb; photoCb = null;
            if (res != RESULT_OK || photoFile == null || !photoFile.exists()) { callback(cb, ""); return; }
            io.execute(() -> recognise(photoFile, cb));
            return;
        }
        super.onActivityResult(req, res, data);
    }

    /* read the text in a photographed page, line by line */
    void recognise(File f, String cb) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1; while (Math.max(o.outWidth, o.outHeight) / sample > 2000) sample *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int rot = 0;
            try { int ori = new ExifInterface(f.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                rot = ori == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : ori == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : ori == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0; } catch (Exception ignored) { }
            if (rot != 0) { Matrix m = new Matrix(); m.postRotate(rot); bm = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true); }
            final Bitmap img = bm;
            String id = "o" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
            try (FileOutputStream out = new FileOutputStream(new File(blobs(this), id))) { img.compress(Bitmap.CompressFormat.JPEG, 82, out); }
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(img, 0))
                .addOnSuccessListener(text -> {
                    try {
                        JSONArray lines = new JSONArray();
                        for (Text.TextBlock b : text.getTextBlocks()) for (Text.Line l : b.getLines()) {
                            Rect r = l.getBoundingBox(); if (r == null) continue;
                            lines.put(new JSONObject().put("t", l.getText()).put("x", r.left).put("y", r.top).put("w", r.width()).put("h", r.height()));
                        }
                        callback(cb, new JSONObject().put("image", id).put("w", img.getWidth()).put("h", img.getHeight()).put("lines", lines).toString());
                    } catch (Exception e) { callback(cb, ""); }
                })
                .addOnFailureListener(e -> callback(cb, new JSONObject().toString()));
        } catch (Exception e) { callback(cb, ""); }
        finally { f.delete(); }
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }
    @Override protected void onPause() { super.onPause(); live = null; web.evaluateJavascript("window.saveDB&&saveDB(true)", null); }
    @Override protected void onResume() { super.onResume(); live = new java.lang.ref.WeakReference<>(this); if (loaded) { pushAccent(); js("window.__syncSession&&window.__syncSession();window.render&&render()"); } }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        web.evaluateJavascript("!!(window.__onBack&&window.__onBack())", v -> { if (!"true".equals(v)) { if (web.canGoBack()) web.goBack(); else finish(); } });
    }

    void toast(String m) { ui.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    void createChannels() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel s = new NotificationChannel(CH_SESSION, "Reading session", NotificationManager.IMPORTANCE_LOW);
        s.setShowBadge(false);
        nm.createNotificationChannel(s);
        ReminderReceiver.channel(this);
    }
    PendingIntent openWith(String route, int code) {
        Intent i = new Intent(this, MainActivity.class).putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Everything the app's screens can ask Android to do. */
    class Bridge {
        final File db = new File(getFilesDir(), "library.json"), tmp = new File(getFilesDir(), "library.json.tmp"), bak = new File(getFilesDir(), "library.json.bak");

        @JavascriptInterface public synchronized String loadDb() {
            for (File f : new File[]{db, bak}) try { if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); } catch (Exception ignored) { }
            return "";
        }
        @JavascriptInterface public synchronized void saveDb(String json) {
            try {
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(json.getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
                if (db.exists()) { bak.delete(); db.renameTo(bak); }
                tmp.renameTo(db);
            } catch (Exception e) { toast("Couldn't save your library."); }
        }
        @JavascriptInterface public String putBlob(String id, String b64) {
            try { if (!id.matches("[a-z0-9]{4,60}")) return "bad id";
                try (FileOutputStream o = new FileOutputStream(new File(blobs(MainActivity.this), id))) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
                return "ok"; } catch (Exception e) { return String.valueOf(e.getMessage()); }
        }
        /* save an online cover on the phone so it works offline */
        @JavascriptInterface public void fetchCover(String url, String cb) {
            io.execute(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setInstanceFollowRedirects(true); c.setConnectTimeout(12000); c.setReadTimeout(20000); c.setRequestProperty("User-Agent", "MyBookTracker/2.0");
                    if (c.getResponseCode() != 200) { callback(cb, ""); return; }
                    byte[] data; try (InputStream in = c.getInputStream()) { data = readAll(in); }
                    if (data.length < 1500) { callback(cb, ""); return; }
                    String id = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
                    try (FileOutputStream o = new FileOutputStream(new File(blobs(MainActivity.this), id))) { o.write(data); }
                    callback(cb, id);
                } catch (Exception e) { callback(cb, ""); }
            });
        }
        @JavascriptInterface public String saveFile(String name, String b64, String mime) {
            try {
                String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, safe); v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (u == null) return "no access";
                    try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(bytes); }
                    toast("Saved to Downloads: " + safe);
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS); if (dir == null) return "no storage"; dir.mkdirs();
                    File f = new File(dir, safe); try (FileOutputStream o = new FileOutputStream(f)) { o.write(bytes); }
                    toast("Saved: " + f.getAbsolutePath());
                }
                return "ok";
            } catch (Exception e) { return String.valueOf(e.getMessage()); }
        }
        @JavascriptInterface public void shareImage(String b64, String name) {
            try {
                File f = new File(getCacheDir(), name.replaceAll("[^A-Za-z0-9._-]", "_"));
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
                Uri u = FileProvider.getUriForFile(MainActivity.this, "com.family.booktracker.files", f);
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ui.post(() -> startActivity(Intent.createChooser(i, null)));
            } catch (Exception e) { toast("Couldn't share the image."); }
        }
        @JavascriptInterface public void haptic(String kind) {
            ui.post(() -> {
                int k = "success".equals(kind) && Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM
                      : "long".equals(kind) ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.CLOCK_TICK;
                web.performHapticFeedback(k);
            });
        }
        @JavascriptInterface public void setLightBars(boolean light) {
            ui.post(() -> {
                WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), web);
                c.setAppearanceLightStatusBars(light); c.setAppearanceLightNavigationBars(light);
                web.setBackgroundColor(light ? 0xFFF4EEE3 : 0xFF07080B);
            });
        }
        @JavascriptInterface public void scanBarcode(String cb) {
            ui.post(() -> {
                GmsBarcodeScannerOptions o = new GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A).enableAutoZoom().build();
                GmsBarcodeScanning.getClient(MainActivity.this, o).startScan()
                    .addOnSuccessListener(b -> callback(cb, b.getRawValue() == null ? "" : b.getRawValue()))
                    .addOnCanceledListener(() -> callback(cb, ""))
                    .addOnFailureListener(e -> { toast("The scanner isn't available right now."); callback(cb, ""); });
            });
        }
        @JavascriptInterface public void captureText(String cb) {
            ui.post(() -> {
                try {
                    photoFile = new File(getCacheDir(), "page.jpg"); photoFile.delete();
                    Uri u = FileProvider.getUriForFile(MainActivity.this, "com.family.booktracker.files", photoFile);
                    Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, u).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    photoCb = cb;
                    startActivityForResult(i, REQ_PHOTO);
                } catch (Exception e) { toast("Couldn't open the camera."); callback(cb, ""); }
            });
        }
        /* live reading timer in the notifications and on the lock screen (buttons work without opening the app) */
        @JavascriptInterface public void sessionNotif(String json) { Session.fromApp(MainActivity.this, json); }
        @JavascriptInterface public void sessionNotifEnd() { Session.clear(MainActivity.this); }
        /** what the notification buttons changed since the app last looked ("" if nothing) */
        @JavascriptInterface public String takeSession() {
            SesState s = Session.load(MainActivity.this); if (s == null || !s.changed) return "";
            try {
                String out = new JSONObject().put("book", s.book).put("page", s.page).put("acc", s.acc).put("t0", s.t0).put("run", s.run)
                    .put("lastAct", s.lastAct).put("ended", s.ended).toString();
                if (s.ended != 0) { getSharedPreferences("bt", MODE_PRIVATE).edit().remove("ses").commit(); getSystemService(NotificationManager.class).cancel(Session.ID_DONE); }
                else { s.changed = false; Session.save(MainActivity.this, s); }
                return out;
            } catch (Exception e) { return ""; }
        }
        /* weekly backup: one file in Downloads/My Book Tracker, replaced each time */
        @JavascriptInterface public String autoBackup(String json) {
            try {
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8); String name = "my-book-tracker-backup.json";
                if (Build.VERSION.SDK_INT >= 29) {
                    android.content.SharedPreferences p = getSharedPreferences("bt", MODE_PRIVATE);
                    String saved = p.getString("backupUri", "");
                    if (!saved.isEmpty()) {
                        try (OutputStream o = getContentResolver().openOutputStream(Uri.parse(saved), "wt")) { if (o != null) { o.write(bytes); return "ok"; } }
                        catch (Exception gone) { p.edit().remove("backupUri").apply(); }
                    }
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name); v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                    v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/My Book Tracker");
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (u == null) return "Downloads isn't available";
                    try (OutputStream o = getContentResolver().openOutputStream(u)) { if (o == null) return "Couldn't write the file"; o.write(bytes); }
                    p.edit().putString("backupUri", u.toString()).apply();
                } else {
                    File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "My Book Tracker"); if (!dir.mkdirs() && !dir.isDirectory()) return "No storage";
                    try (FileOutputStream o = new FileOutputStream(new File(dir, name))) { o.write(bytes); }
                }
                return "ok";
            } catch (Exception e) { return String.valueOf(e.getMessage()); }
        }
        @JavascriptInterface public void askNotifications() {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                ui.post(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
        }
        @JavascriptInterface public void updateWidgets(String json) {
            getSharedPreferences("bt", MODE_PRIVATE).edit().putString("widget", json).putString("widgetDay", new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date())).apply();
            Widgets.refresh(MainActivity.this);
            ReminderReceiver.schedule(MainActivity.this);
        }
        @JavascriptInterface public void ready() {
            ui.post(() -> { deliverRoute(); if (!getSharedPreferences("bt", MODE_PRIVATE).getBoolean("askedNotif", false)) { getSharedPreferences("bt", MODE_PRIVATE).edit().putBoolean("askedNotif", true).apply(); askNotifications(); } });
        }
    }
    boolean canNotify() { return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED; }
    static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); if (o.size() > 8_000_000) break; }
        return o.toByteArray();
    }
}
