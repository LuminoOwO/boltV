package io.github.luminoowo.boltv;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The site's scripts, styles, fonts and icons, kept by the app. Only files under the site's
 * /_next/static/immutable/ path: their names carry their content's hash, so a stored copy is never
 * out of date and needs no asking the server again. The WebView's own cache drops them when it is
 * full or after a while; from here they load at once, every time.
 *
 * A file not stored yet loads as usual, and a copy is fetched once in the background.
 */
final class SiteFiles {
    static final String LIMIT = "site_files_mb";
    static final int DEFAULT_MB = 100;
    static final String HOST = "marketplace-web-assets.vinted.com", PATH = "/_next/static/immutable/";

    final Context c;
    final SharedPreferences prefs;
    final File dir;
    final ExecutorService fetcher = Executors.newSingleThreadExecutor();
    final Set<String> fetching = Collections.synchronizedSet(new HashSet<String>());
    long used = -1; // bytes stored, counted once at the start

    SiteFiles(Context c) {
        this.c = c.getApplicationContext();
        prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        dir = new File(c.getCacheDir(), "site-files");
    }

    long limit() { return prefs.getInt(LIMIT, DEFAULT_MB) * 1000L * 1000L; }

    /** At the start: keeps the store within its limit (the files used least recently go first). */
    void start() {
        fetcher.execute(new Runnable() {
            @Override public void run() {
                ImageCache.trim(dir, limit());
                used = ImageCache.size(dir);
            }
        });
    }

    void clear() {
        fetcher.execute(new Runnable() {
            @Override public void run() { ImageCache.clear(dir); used = 0; }
        });
    }

    long size() { return ImageCache.size(dir); }

    static String mime(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".json")) return "application/json";
        return null;
    }

    /** For the WebView: the stored copy, or null to load it as usual (a copy is fetched on the side). */
    WebResourceResponse intercept(WebResourceRequest req) {
        Uri u = req.getUrl();
        String path = u.getPath();
        if (!"GET".equals(req.getMethod()) || !"https".equals(u.getScheme()) || !HOST.equals(u.getHost())
                || path == null || !path.startsWith(PATH) || u.getQuery() != null) return null;
        final String type = mime(path);
        if (type == null) return null;
        final String url = u.toString();
        final File f = new File(dir, ImageCache.key(url));
        if (f.isFile() && f.length() > 0) {
            try {
                InputStream in = new FileInputStream(f);
                f.setLastModified(System.currentTimeMillis());
                Map<String, String> h = new HashMap<String, String>();
                h.put("Access-Control-Allow-Origin", "*");
                h.put("Cache-Control", "public, max-age=31536000, immutable");
                return new WebResourceResponse(type, type.startsWith("font/") || type.startsWith("image/png")
                        || type.startsWith("image/webp") ? null : "utf-8", 200, "OK", h, in);
            } catch (Exception ignored) { }
        }
        if (fetching.add(url)) {
            final String agent = req.getRequestHeaders().get("User-Agent");
            fetcher.execute(new Runnable() {
                @Override public void run() {
                    try { fetch(url, agent, f); } catch (Exception ignored) { } finally { fetching.remove(url); }
                }
            });
        }
        return null;
    }

    void fetch(String url, String agent, File f) throws Exception {
        if (f.isFile()) return;
        if (used >= 0 && used > limit()) { ImageCache.trim(dir, limit() * 9 / 10); used = ImageCache.size(dir); }
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        if (agent != null) con.setRequestProperty("User-Agent", agent);
        try {
            if (con.getResponseCode() != 200) return;
            dir.mkdirs();
            File part = new File(dir, f.getName() + ".part");
            InputStream in = con.getInputStream();
            OutputStream out = new FileOutputStream(part);
            long n = 0;
            try {
                byte[] buf = new byte[16384];
                int r;
                while ((r = in.read(buf)) > 0) { out.write(buf, 0, r); n += r; }
            } finally {
                out.close();
                in.close();
            }
            int want = con.getContentLength(); // -1 when sent compressed or in chunks
            if (n == 0 || (want > 0 && con.getContentEncoding() == null && n != want) || !part.renameTo(f)) {
                part.delete();
                return;
            }
            if (used >= 0) used += n;
            if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "site file stored: " + url.substring(url.lastIndexOf('/') + 1) + " " + n);
        } finally {
            con.disconnect();
        }
    }
}
