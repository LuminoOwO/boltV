// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Vinted's photos (images*.vinted.net), loaded by the app instead of the WebView so they stay out
 * of the WebView's own cache, which keeps everything until it is full. Modes (setting "image_cache"):
 *   session  (default) photos are kept while the app runs and deleted when it closes
 *            (whatever a crash left behind goes on the next start);
 *   keep     photos stay between sessions, up to a size limit, oldest used first out;
 *   off      nothing is stored; every photo comes from the network.
 */
final class ImageCache {
    static final String MODE = "image_cache", LIMIT = "image_cache_mb";
    static final int DEFAULT_MB = 250;

    final Context c;
    final SharedPreferences prefs;
    final File session, keep;

    ImageCache(Context c) {
        // Keep enough connections to the photo server alive for the download pool (default 5)
        System.setProperty("http.maxConnections", "16");
        this.c = c.getApplicationContext();
        prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        session = new File(c.getCacheDir(), "img-session");
        keep = new File(c.getCacheDir(), "img-keep");
    }

    String mode() {
        return prefs.getString(MODE, "session");
    }

    static boolean isPhoto(Uri u) {
        String h = u.getHost();
        return "https".equals(u.getScheme()) && h != null
                && h.toLowerCase(Locale.ROOT).matches("images\\d*\\.vinted\\.net");
    }

    /** Called at start: removes what an earlier session left and keeps the kept photos within their limit. */
    void startSession() {
        new Thread(new Runnable() {
            @Override public void run() {
                clear(session);
                if (!mode().equals("keep")) clear(keep);
                else trim(keep, prefs.getInt(LIMIT, DEFAULT_MB) * 1024L * 1024L);
            }
        }).start();
    }

    /** Called when the app closes. */
    void endSession() {
        new Thread(new Runnable() {
            @Override public void run() { clear(session); }
        }).start();
    }

    void clearAll() {
        new Thread(new Runnable() {
            @Override public void run() { clear(session); clear(keep); }
        }).start();
    }

    /** Bytes used by stored photos. Worker thread. */
    long size() {
        return size(session) + size(keep);
    }

    // ---------- Loading ----------

    /** For the WebView: the photo from the store or the network; null lets the WebView load it. */
    WebResourceResponse intercept(WebResourceRequest req) {
        Uri u = req.getUrl();
        if (!"GET".equals(req.getMethod()) || !isPhoto(u)) return null;
        // Answer at once and download in the app's own pool: the WebView reads intercepted bodies
        // on only a few threads, so streaming from the network there queues the photos one after
        // another (measured: 6x slower than the WebView's own loading).
        Map<String, String> h = new HashMap<String, String>();
        h.put("Access-Control-Allow-Origin", "*");
        h.put("Cache-Control", "no-store"); // the WebView must not keep a copy of its own
        final String url = u.toString();
        final Map<String, String> headers = req.getRequestHeaders();
        final java.util.concurrent.Future<byte[]> body = pool.submit(new java.util.concurrent.Callable<byte[]>() {
            @Override public byte[] call() throws Exception { return bytes(url, headers); }
        });
        return new WebResourceResponse(mimeOf(url), null, 200, "OK", h, new Waiting(body));
    }

    final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(16);

    /** The photo's bytes once the download is done; an error shows as a broken image. */
    static final class Waiting extends InputStream {
        final java.util.concurrent.Future<byte[]> body;
        java.io.ByteArrayInputStream in;

        Waiting(java.util.concurrent.Future<byte[]> body) { this.body = body; }

        InputStream in() throws IOException {
            if (in == null) {
                byte[] b;
                try { b = body.get(30, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception e) { b = null; }
                if (b == null) throw new IOException("photo not available");
                in = new java.io.ByteArrayInputStream(b);
            }
            return in;
        }

        @Override public int read() throws IOException { return in().read(); }
        @Override public int read(byte[] b, int off, int len) throws IOException { return in().read(b, off, len); }
        @Override public int available() throws IOException { return in == null ? 0 : in.available(); }
        @Override public void close() { body.cancel(false); }
    }

    /** A photo's bytes from the store, else from the network (and then stored). Worker thread. */
    byte[] bytes(String url, Map<String, String> headers) throws IOException {
        Result r = open(url, headers);
        if (r == null) return null;
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(64 * 1024);
        byte[] buf = new byte[16384];
        int n;
        try {
            while ((n = r.in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            r.in.close();
        }
        return out.toByteArray();
    }

    static final class Result {
        String mime;
        InputStream in;
    }

    /** Opens a photo: stored copy first, else the network (stored on the way through). Worker thread. */
    Result open(String url, Map<String, String> headers) throws IOException {
        String mode = mode();
        String name = key(url);
        Result r = new Result();
        // a saved favourite's photo (the Offline favourites mod) comes from its own store
        if (FavStore.on(c)) {
            File fav = FavStore.get(c).photo(url);
            if (fav != null) {
                if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "favourite photo from the store: " + fav.getName());
                r.mime = mimeOf(fav.getName());
                r.in = new FileInputStream(fav);
                return r;
            }
        }
        if (!mode.equals("off")) {
            for (File dir : new File[]{session, keep}) {
                File f = new File(dir, name);
                if (f.isFile() && f.length() > 0) {
                    f.setLastModified(System.currentTimeMillis());
                    r.mime = mimeOf(url);
                    r.in = new FileInputStream(f);
                    return r;
                }
            }
        }
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                String k = e.getKey();
                if (k.equalsIgnoreCase("User-Agent") || k.equalsIgnoreCase("Accept") || k.equalsIgnoreCase("Referer")
                        || k.equalsIgnoreCase("Accept-Language")) con.setRequestProperty(k, e.getValue());
            }
        }
        if (con.getResponseCode() != 200) {
            con.disconnect();
            return null;
        }
        String type = con.getContentType();
        r.mime = type != null ? type.split(";")[0].trim() : mimeOf(url);
        InputStream in = con.getInputStream();
        if (mode.equals("off")) {
            r.in = in;
        } else {
            File dir = mode.equals("keep") ? keep : session;
            dir.mkdirs();
            r.in = new Tee(in, new File(dir, name), con.getContentLength());
        }
        return r;
    }

    /** Passes the photo through and stores it; the file appears only once it is complete. */
    static final class Tee extends FilterInputStream {
        final File target, part;
        final long expected;
        OutputStream out;
        long written;
        boolean ended;

        Tee(InputStream in, File target, long expected) {
            super(in);
            this.target = target;
            this.expected = expected;
            part = new File(target.getPath() + ".part" + Thread.currentThread().getId());
            try { out = new FileOutputStream(part); } catch (IOException e) { out = null; }
        }

        @Override public int read() throws IOException {
            byte[] b = new byte[1];
            int n = read(b, 0, 1);
            return n < 0 ? -1 : b[0] & 0xFF;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n < 0) ended = true;
            else if (out != null) {
                try { out.write(b, off, n); written += n; } catch (IOException e) { drop(); }
            }
            return n;
        }

        void drop() {
            try { if (out != null) out.close(); } catch (IOException ignored) { }
            out = null;
            part.delete();
        }

        @Override public void close() throws IOException {
            super.close();
            if (out == null) return;
            try { out.close(); } catch (IOException ignored) { }
            out = null;
            if (ended && written > 0 && (expected < 0 || written == expected)) {
                if (!part.renameTo(target)) part.delete();
            } else {
                part.delete();
            }
        }
    }

    // ---------- Files ----------

    static String key(String url) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(url.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(url.hashCode());
        }
    }

    static String mimeOf(String url) {
        String p = url.toLowerCase(Locale.ROOT);
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    static void clear(File dir) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    static long size(File dir) {
        long n = 0;
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) n += f.length();
        return n;
    }

    /** Deletes the least recently used files until dir fits in max bytes. */
    static void trim(File dir, long max) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        long total = 0;
        for (File f : fs) total += f.length();
        if (total <= max) return;
        Arrays.sort(fs, new Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(a.lastModified(), b.lastModified()); }
        });
        for (File f : fs) {
            if (total <= max) break;
            total -= f.length();
            f.delete();
        }
    }
}
