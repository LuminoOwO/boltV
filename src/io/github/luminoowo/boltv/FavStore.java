// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The "Offline favourites" mod (assets/mods/fav-offline): your favourites with their details and
 * photos, kept on the phone in their own folder with their own size limit (apart from the photo cache).
 * The mod's script fetches the favourites list and item pages the way the site does, slowly; this keeps
 * what it found. Stored photos are served to the WebView (ImageCache.open), so favourites open at once.
 *   files/favs/items.json   every favourite: the list's summary plus the item page's details
 *   files/favs/img/<key>    photos, by their path without the signature query
 */
final class FavStore {
    static final String MOD = "fav-offline";
    static final int DEFAULT_MB = 500;

    private static FavStore instance;

    static synchronized FavStore get(Context c) {
        if (instance == null) instance = new FavStore(c.getApplicationContext());
        return instance;
    }

    final Context c;
    final File dir, img, index;
    JSONObject items; // id -> record
    final ExecutorService photos = Executors.newSingleThreadExecutor();
    final Set<String> queued = new HashSet<String>();

    private FavStore(Context c) {
        this.c = c;
        dir = new File(c.getFilesDir(), "favs");
        img = new File(dir, "img");
        index = new File(dir, "items.json");
    }

    static JSONObject settings(Context c) {
        return Mods.ifOn(c, Notifier.settings(c), MOD);
    }

    private static volatile boolean onNow;
    private static volatile long onAt;

    /** Whether the mod is on. Asked for every photo the WebView loads, so the answer is kept a few seconds. */
    static boolean on(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (onAt == 0 || now - onAt > 3000) { onNow = settings(c) != null; onAt = now; }
        return onNow;
    }

    long limit() {
        JSONObject s = settings(c);
        int mb = DEFAULT_MB;
        if (s != null) try { mb = Integer.parseInt(s.optString("storage", String.valueOf(DEFAULT_MB))); } catch (NumberFormatException ignored) { }
        return mb * 1000L * 1000L; // as Android shows sizes (500 MB, not 524)
    }

    boolean allPhotos() {
        JSONObject s = settings(c);
        return s != null && "all".equals(s.optString("photos", "main"));
    }

    // ---------- Records ----------

    synchronized JSONObject items() {
        if (items == null) {
            try {
                items = index.isFile() ? new JSONObject(ImageCacheFiles.read(index)) : new JSONObject();
            } catch (Exception e) {
                items = new JSONObject();
            }
        }
        return items;
    }

    synchronized void save() {
        try {
            dir.mkdirs();
            File part = new File(dir, "items.json.part");
            OutputStream o = new FileOutputStream(part);
            try { o.write(items().toString().getBytes("UTF-8")); } finally { o.close(); }
            if (!part.renameTo(index)) part.delete();
        } catch (IOException e) {
            android.util.Log.w(MainActivity.TAG, "favourites not saved: " + e);
        }
    }

    /** All records as a JSON array, in the list's order (newest favourite first). */
    synchronized String index() {
        JSONArray a = new JSONArray();
        JSONObject all = items();
        java.util.List<JSONObject> l = new java.util.ArrayList<JSONObject>();
        Iterator<String> it = all.keys();
        while (it.hasNext()) { JSONObject r = all.optJSONObject(it.next()); if (r != null) l.add(r); }
        java.util.Collections.sort(l, new java.util.Comparator<JSONObject>() {
            @Override public int compare(JSONObject x, JSONObject y) { return x.optInt("pos") - y.optInt("pos"); }
        });
        for (JSONObject r : l) a.put(r);
        return a.toString();
    }

    /**
     * The favourites list as the site gave it (summaries). complete: the whole list, so anything not
     * in it is no longer a favourite and goes. Returns the ids that still need their details.
     */
    synchronized String sync(String json, boolean complete) {
        JSONArray need = new JSONArray();
        try {
            JSONArray list = new JSONArray(json);
            JSONObject all = items(), seen = new JSONObject();
            long now = System.currentTimeMillis();
            for (int i = 0; i < list.length(); i++) {
                JSONObject s = list.getJSONObject(i);
                String id = s.optString("id");
                if (id.length() == 0) continue;
                JSONObject r = all.optJSONObject(id);
                if (r == null) { r = new JSONObject(); all.put(id, r); }
                Iterator<String> k = s.keys();
                while (k.hasNext()) { String key = k.next(); r.put(key, s.get(key)); }
                r.put("list_at", now);
                seen.put(id, true);
                JSONObject det = r.optJSONObject("details");
                // details once, then again after a week (the seller may change them); gone ones never
                if (!r.optBoolean("gone") && (det == null || now - r.optLong("details_at") > 7L * 24 * 3600 * 1000)) need.put(id);
                // photos not stored yet (the limit was raised, a download failed): queued again
                java.util.List<String> ph = photosOf(r);
                for (int p = 0; p < ph.size(); p++) {
                    if (p > 1 && !allPhotos()) break; // the list's main photo and the item page's first
                    fetchPhoto(ph.get(p));
                }
            }
            if (complete) {
                JSONArray drop = new JSONArray();
                Iterator<String> k = all.keys();
                while (k.hasNext()) { String id = k.next(); if (!seen.has(id)) drop.put(id); }
                for (int i = 0; i < drop.length(); i++) remove(drop.getString(i));
                // files no favourite uses any more
                Set<String> keep = photoKeys();
                File[] fs = img.listFiles();
                for (int i = 0; fs != null && i < fs.length; i++) {
                    String n = fs[i].getName(), base = n.indexOf('.') > 0 ? n.substring(0, n.indexOf('.')) : n;
                    if (!keep.contains(base) && !queued.contains(n)) fs[i].delete();
                }
            }
            save();
        } catch (Exception e) {
            android.util.Log.w(MainActivity.TAG, "favourites list not read: " + e);
        }
        return need.toString();
    }

    /** Whether a favourite is still stored (the mod checks before fetching its page). */
    synchronized boolean has(String id) {
        return items().has(id);
    }

    /** An item page's details (description, photos, category, colour...), or {"gone":true}. */
    synchronized void details(String id, String json) {
        try {
            JSONObject d = new JSONObject(json), r = items().optJSONObject(id);
            if (r == null) return; // no longer a favourite
            if (d.optBoolean("gone")) {
                r.put("gone", true);
            } else {
                r.put("details", d);
                r.remove("gone");
            }
            r.put("details_at", System.currentTimeMillis());
            save();
            JSONArray ph = d.optJSONArray("photos");
            for (int i = 0; ph != null && i < ph.length(); i++) {
                if (i > 0 && !allPhotos()) break;
                fetchPhoto(ph.optString(i));
            }
        } catch (Exception e) {
            android.util.Log.w(MainActivity.TAG, "favourite details not read: " + e);
        }
    }

    synchronized void remove(String id) {
        JSONObject r = items().optJSONObject(id);
        items().remove(id);
        if (r == null) return;
        Set<String> keep = photoKeys(); // a photo another favourite also uses stays
        for (String u : photosOf(r)) {
            String k = key(u);
            File f = k == null || keep.contains(k) ? null : photo(u);
            if (f != null) f.delete();
        }
    }

    synchronized void clear() {
        items = new JSONObject();
        File[] fs = img.listFiles();
        for (int i = 0; fs != null && i < fs.length; i++) fs[i].delete();
        index.delete();
    }

    static java.util.List<String> photosOf(JSONObject r) {
        java.util.List<String> l = new java.util.ArrayList<String>();
        if (r.optString("photo").length() > 0) l.add(r.optString("photo"));
        JSONObject d = r.optJSONObject("details");
        JSONArray ph = d == null ? null : d.optJSONArray("photos");
        for (int i = 0; ph != null && i < ph.length(); i++) l.add(ph.optString(i));
        return l;
    }

    Set<String> photoKeys() {
        Set<String> s = new HashSet<String>();
        Iterator<String> it = items().keys();
        while (it.hasNext()) {
            JSONObject r = items().optJSONObject(it.next());
            if (r != null) for (String u : photosOf(r)) { String k = key(u); if (k != null) s.add(k); }
        }
        return s;
    }

    /** Counts for the mod page: favourites, those with details, bytes. Worker thread. */
    synchronized int[] counts() {
        int n = 0, full = 0;
        Iterator<String> it = items().keys();
        while (it.hasNext()) {
            JSONObject r = items().optJSONObject(it.next());
            if (r == null) continue;
            n++;
            if (r.has("details") || r.optBoolean("gone")) full++;
        }
        return new int[]{n, full};
    }

    long bytes() {
        long b = index.length();
        File[] fs = img.listFiles();
        for (int i = 0; fs != null && i < fs.length; i++) b += fs[i].length();
        return b;
    }

    // ---------- Photos ----------

    // A photo comes in several sizes and formats (.../310x430/abc.jpeg, .../f800/abc.webp): one stored
    // copy, the largest the list or item page gave, serves them all
    static final java.util.regex.Pattern SIZED = java.util.regex.Pattern.compile("^/(?:t|tc)/([^/]+)/[^/]+/([^/.]+)\\.(\\w+)$");
    static final String[] EXTS = {".webp", ".jpeg", ".jpg", ".png", ""};

    /** A photo's name in the store, without its format: the same for all its sizes. null if not Vinted's. */
    static String key(String url) {
        try {
            Uri u = Uri.parse(url);
            String p = u.getPath();
            if (!ImageCache.isPhoto(u) || p == null) return null;
            java.util.regex.Matcher m = SIZED.matcher(p);
            return m.matches() ? ImageCache.key(m.group(1) + "/" + m.group(2)) : ImageCache.key(p);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The file name to store a photo under: its key and its format. */
    static String fileName(String url) {
        String k = key(url);
        if (k == null) return null;
        java.util.regex.Matcher m = SIZED.matcher(Uri.parse(url).getPath());
        return m.matches() ? k + "." + m.group(3).toLowerCase(java.util.Locale.ROOT) : k;
    }

    /** The stored copy of a photo (in any size or format), or null. */
    File photo(String url) {
        String k = key(url);
        if (k == null) return null;
        for (String e : EXTS) {
            File f = new File(img, k + e);
            if (f.isFile() && f.length() > 0) return f;
        }
        return null;
    }

    /** Downloads a photo into the store, one at a time and within the size limit. */
    void fetchPhoto(final String url) {
        final String k = fileName(url);
        if (k == null || photo(url) != null) return;
        synchronized (queued) { if (!queued.add(k)) return; }
        photos.submit(new Runnable() {
            @Override public void run() {
                try {
                    if (photo(url) != null) return; // another size of it came first
                    if (bytes() > limit()) return; // full: the rest stays online
                    download(url, new File(img, k));
                    Thread.sleep(300); // the photo server is a CDN, but no need to hurry
                } catch (Exception ignored) {
                } finally {
                    synchronized (queued) { queued.remove(k); }
                }
            }
        });
    }

    static void download(String url, File to) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        try {
            if (con.getResponseCode() != 200) return;
            to.getParentFile().mkdirs();
            File part = new File(to.getPath() + ".part");
            InputStream in = con.getInputStream();
            OutputStream out = new FileOutputStream(part);
            byte[] buf = new byte[16384];
            int n;
            try {
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
                in.close();
            }
            if (!part.renameTo(to)) part.delete();
        } finally {
            con.disconnect();
        }
    }

    /** Small file helper (kept apart so ImageCache stays as it is). */
    static final class ImageCacheFiles {
        static String read(File f) throws IOException {
            InputStream in = new FileInputStream(f);
            try { return Mods.read(in); } finally { in.close(); }
        }
    }
}
