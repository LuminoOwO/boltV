package io.github.luminoowo.vintedlite;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {

    static final String BASE = "https://www.vinted.fr";
    static final int REQ_FILE = 1;
    static final int REQ_LOCATION = 2;

    static final int[] TAB_ICONS = {R.drawable.ic_home, R.drawable.ic_search, R.drawable.ic_sell, R.drawable.ic_inbox, R.drawable.ic_profile};
    static final int[] TAB_LABELS = {R.string.tab_home, R.string.tab_search, R.string.tab_sell, R.string.tab_inbox, R.string.tab_profile};
    static final String[] TAB_PATHS = {"/", "/catalog", "/items/new", "/inbox", null};

    // Finds the link to the signed-in user's own profile (/member/<id>...) on the current page
    static final String JS_FIND_PROFILE =
            "(function(){var a=document.querySelectorAll('a[href*=\"/member/\"]');"
            + "for(var i=0;i<a.length;i++){var h=a[i].getAttribute('href');"
            + "if(/^(https?:\\/\\/[^\\/]+)?\\/member\\/\\d+/.test(h))return h;}return '';})()";

    WebView web;
    ProgressBar progress;
    final ImageView[] tabIcons = new ImageView[5];
    final TextView[] tabTexts = new TextView[5];
    int accent, inactive;

    String injectJs;
    final Set<String> blocked = new HashSet<String>();

    ValueCallback<Uri[]> fileCallback;
    Uri cameraUri;
    GeolocationPermissions.Callback geoCallback;
    String geoOrigin;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        accent = getColor(R.color.accent);
        inactive = getColor(R.color.nav_inactive);
        loadAssets();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        FrameLayout content = new FrameLayout(this);
        web = new WebView(this);
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(false);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setVisibility(View.GONE);
        content.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(getColor(R.color.divider));
        root.addView(divider, new LinearLayout.LayoutParams(-1, 1));
        root.addView(buildNav(), new LinearLayout.LayoutParams(-1, dp(56)));

        setContentView(root);
        setupWebView();

        if (saved == null || web.restoreState(saved) == null) {
            Uri data = getIntent().getData();
            web.loadUrl(isVinted(data) ? data.toString() : BASE + "/");
        }
    }

    // ---------- Assets ----------

    void loadAssets() {
        String css = readAsset("inject.css");
        String js = readAsset("inject.js");
        injectJs = js.replace("__CSS__", jsString(css));
        for (String line : readAsset("blocklist.txt").split("\n")) {
            line = line.trim();
            if (line.length() > 0 && !line.startsWith("#")) blocked.add(line);
        }
    }

    String readAsset(String name) {
        try {
            InputStream in = getAssets().open(name);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            r.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String jsString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': break;
                default: sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    // ---------- Bottom navigation ----------

    View buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(getColor(R.color.bar_bg));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(this);
            icon.setImageResource(TAB_ICONS[i]);
            item.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

            TextView label = new TextView(this);
            label.setText(TAB_LABELS[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));

            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openTab(idx); }
            });
            if (i == 0) {
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) { web.reload(); return true; }
                });
            }
            tabIcons[i] = icon;
            tabTexts[i] = label;
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        highlight(0);
        return nav;
    }

    void openTab(int i) {
        if (TAB_PATHS[i] != null) {
            web.loadUrl(BASE + TAB_PATHS[i]);
            return;
        }
        web.evaluateJavascript(JS_FIND_PROFILE, new ValueCallback<String>() {
            @Override public void onReceiveValue(String res) {
                String path = res == null ? "" : res.replace("\"", "").replace("\\/", "/");
                if (path.length() == 0) web.loadUrl(BASE + "/settings/profile");
                else web.loadUrl(path.startsWith("http") ? path : BASE + path);
            }
        });
    }

    void highlight(int sel) {
        for (int i = 0; i < 5; i++) {
            int c = i == sel ? accent : inactive;
            tabIcons[i].setImageTintList(ColorStateList.valueOf(c));
            tabTexts[i].setTextColor(c);
        }
    }

    void updateTabFor(String url) {
        Uri u = Uri.parse(url);
        if (!isVinted(u)) return;
        String p = u.getPath() == null ? "/" : u.getPath();
        int sel = -1;
        if (p.equals("/") || p.length() == 0) sel = 0;
        else if (p.startsWith("/catalog")) sel = 1;
        else if (p.startsWith("/items/new")) sel = 2;
        else if (p.startsWith("/inbox")) sel = 3;
        else if (p.startsWith("/member") || p.startsWith("/settings")) sel = 4;
        highlight(sel);
    }

    // ---------- WebView ----------

    void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (android.os.Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(true);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        // Debug build: lets the WebView be inspected via chrome://inspect
        WebView.setWebContentsDebuggingEnabled(true);

        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String disposition, String mime, long len) {
                download(url, ua, disposition, mime);
            }
        });
    }

    boolean isBlocked(String host) {
        if (host == null) return false;
        String h = host.toLowerCase();
        while (true) {
            if (blocked.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0) return false;
            h = h.substring(dot + 1);
        }
    }

    static boolean isVinted(Uri u) {
        if (u == null || u.getHost() == null) return false;
        String h = u.getHost();
        return h.equals("vinted.fr") || h.endsWith(".vinted.fr");
    }

    class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
            Uri u = req.getUrl();
            String scheme = u.getScheme() == null ? "" : u.getScheme();
            if (scheme.equals("http") || scheme.equals("https")) {
                String host = u.getHost() == null ? "" : u.getHost();
                if (host.equals("play.google.com") || host.equals("apps.apple.com")) return true;
                return false;
            }
            if (scheme.equals("intent")) {
                try {
                    Intent it = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME);
                    String fallback = it.getStringExtra("browser_fallback_url");
                    if (!"fr.vinted".equals(it.getPackage())) {
                        it.addCategory(Intent.CATEGORY_BROWSABLE);
                        it.setComponent(null);
                        it.setSelector(null);
                        try { startActivity(it); return true; } catch (ActivityNotFoundException ignored) { }
                    }
                    if (fallback != null) v.loadUrl(fallback);
                } catch (Exception ignored) { }
                return true;
            }
            if (scheme.equals("vinted") || scheme.equals("market")) return true;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception ignored) { }
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
            if (isBlocked(req.getUrl().getHost())) {
                return new WebResourceResponse("text/plain", "utf-8", 204, "No Content",
                        null, new ByteArrayInputStream(new byte[0]));
            }
            return null;
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap favicon) {
            progress.setVisibility(View.VISIBLE);
        }

        @Override
        public void onPageCommitVisible(WebView v, String url) {
            if (isVinted(Uri.parse(url))) v.evaluateJavascript(injectJs, null);
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            progress.setVisibility(View.GONE);
            if (isVinted(Uri.parse(url))) v.evaluateJavascript(injectJs, null);
            CookieManager.getInstance().flush();
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            updateTabFor(url);
            // The site is a single-page app: re-inject on client-side navigations too
            if (isVinted(Uri.parse(url))) v.evaluateJavascript(injectJs, null);
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
            if (!req.isForMainFrame()) return;
            String url = req.getUrl().toString().replace("\"", "%22");
            String html = "<html><head><meta name=viewport content='width=device-width'>"
                    + "<style>body{font-family:sans-serif;text-align:center;padding:30vh 24px 0;color:#555}"
                    + "a{display:inline-block;margin-top:16px;padding:12px 20px;border-radius:8px;"
                    + "background:#0B8A94;color:#fff;text-decoration:none}</style></head><body>"
                    + "<h3>No connection</h3><p>Check your internet connection.</p>"
                    + "<a href=\"" + url + "\">Try again</a></body></html>";
            v.loadDataWithBaseURL(null, html, "text/html", "utf-8", url);
        }
    }

    class Chrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView v, int p) {
            progress.setProgress(p);
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = cb;
            cameraUri = null;

            boolean images = false;
            String[] types = params.getAcceptTypes();
            if (types == null || types.length == 0) images = true;
            else for (String t : types) {
                if (t == null || t.length() == 0 || t.startsWith("image") || t.equals("*/*")) images = true;
            }

            Intent camera = null;
            if (images) {
                cameraUri = newCameraUri();
                if (cameraUri != null) {
                    camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                    camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                    camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }

            Intent target;
            if (params.isCaptureEnabled() && camera != null) {
                target = camera;
            } else {
                Intent pick = params.createIntent();
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE)
                    pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                target = Intent.createChooser(pick, getString(R.string.pick_photos));
                if (camera != null) target.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
            }
            try {
                startActivityForResult(target, REQ_FILE);
                return true;
            } catch (Exception e) {
                fileCallback = null;
                deleteCameraUri();
                return false;
            }
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                cb.invoke(origin, true, false);
                return;
            }
            geoCallback = cb;
            geoOrigin = origin;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            request.deny();
        }
    }

    // ---------- Camera / upload ----------

    Uri newCameraUri() {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "vinted_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Vinted Lite");
            return getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        } catch (Exception e) {
            return null;
        }
    }

    void deleteCameraUri() {
        if (cameraUri != null) {
            try { getContentResolver().delete(cameraUri, null, null); } catch (Exception ignored) { }
            cameraUri = null;
        }
    }

    boolean hasContent(Uri u) {
        try {
            ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(u, "r");
            if (fd == null) return false;
            long size = fd.getStatSize();
            fd.close();
            return size > 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        if (req != REQ_FILE) { super.onActivityResult(req, result, data); return; }
        if (fileCallback == null) return;
        Uri[] uris = null;
        if (result == RESULT_OK) {
            ArrayList<Uri> list = new ArrayList<Uri>();
            if (data != null) {
                ClipData clip = data.getClipData();
                if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) list.add(clip.getItemAt(i).getUri());
                else if (data.getData() != null) list.add(data.getData());
            }
            if (list.isEmpty() && cameraUri != null && hasContent(cameraUri)) {
                list.add(cameraUri);
                cameraUri = null; // keep the photo
            }
            if (!list.isEmpty()) uris = list.toArray(new Uri[0]);
        }
        deleteCameraUri();
        fileCallback.onReceiveValue(uris);
        fileCallback = null;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_LOCATION && geoCallback != null) {
            boolean ok = false;
            for (int r : results) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
            geoCallback.invoke(geoOrigin, ok, false);
            geoCallback = null;
        }
    }

    // ---------- Downloads (e.g. shipping labels) ----------

    void download(String url, String ua, String disposition, String mime) {
        if (!url.startsWith("http")) {
            Toast.makeText(this, R.string.download_unsupported, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String name = URLUtil.guessFileName(url, disposition, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setMimeType(mime);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) r.addRequestHeader("Cookie", cookies);
            r.addRequestHeader("User-Agent", ua);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.download_unsupported, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- Lifecycle ----------

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Uri data = intent.getData();
        if (isVinted(data)) web.loadUrl(data.toString());
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
