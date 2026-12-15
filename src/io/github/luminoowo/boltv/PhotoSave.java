// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * The "Save photos" mod (assets/mods/photo-save): saves item photos from the photo viewer, to
 * Pictures/boltV through the media store (no storage permission needed), or to a folder the user
 * picked with the system's folder picker.
 */
final class PhotoSave {
    static final String MOD = "photo-save";
    static final String DEFAULT_DIR = Environment.DIRECTORY_PICTURES + "/boltV";

    private PhotoSave() { }

    /** The mod's settings while it is on, else null. */
    static JSONObject settings(MainActivity a) {
        return Mods.ifOn(a, a.prefs, MOD);
    }

    /** "Pictures › Vinted" for a picked folder's tree URI. */
    static String folderName(String uri) {
        try {
            String id = DocumentsContract.getTreeDocumentId(Uri.parse(uri));
            int c = id.indexOf(':');
            String path = c >= 0 ? id.substring(c + 1) : id;
            if (path.length() == 0) return "Phone storage";
            return path.replace("/", " › ");
        } catch (Exception e) {
            return uri;
        }
    }

    /** "11215451626-thomann-mikrofon" from an item page's URL, else null. */
    static String itemName(String page) {
        if (page == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/items/(\\d+[a-z0-9-]*)").matcher(page);
        if (!m.find()) return null;
        String n = m.group(1);
        return n.length() > 80 ? n.substring(0, 80) : n;
    }

    interface Done { void done(int saved, String where, boolean fellBack); }

    /** Saves urls[from..to) (worker thread); numbers are the photo's place in the item, from 1. */
    static void save(MainActivity a, JSONObject set, List<String> urls, int from, int to, String page, Done done) {
        String item = itemName(page);
        String base = item != null ? item : "boltv-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(new java.util.Date());
        boolean perItem = set.optBoolean("per_item", false);
        String sub = perItem ? base : null;
        String tree = set.optString("folder", "");
        boolean fellBack = false;
        Uri parent = null;
        if (tree.length() > 0) {
            parent = treeDir(a.getContentResolver(), Uri.parse(tree), sub);
            if (parent == null) fellBack = true;
        }
        int saved = 0;
        for (int i = from; i < to; i++) {
            try {
                byte[] data = bytes(a, urls.get(i));
                if (data == null) continue;
                String mime = mime(data);
                if (mime.equals("image/webp")) { data = jpeg(data); mime = mime(data); } // JPEG: what every app opens
                String name = base + "-" + (i + 1) + "." + ext(mime);
                if (parent != null) {
                    if (!toTree(a.getContentResolver(), parent, mime, name, data)) { parent = null; fellBack = true; }
                    else { saved++; continue; }
                }
                if (toMediaStore(a.getContentResolver(), mime, name, sub, data)) saved++;
            } catch (Exception ignored) { }
        }
        String where = parent != null ? folderName(tree) + (sub != null ? " › " + sub : "")
                : "Pictures › boltV" + (sub != null ? " › " + sub : "");
        done.done(saved, where, fellBack);
    }

    static byte[] bytes(MainActivity a, String url) throws java.io.IOException {
        ImageCache.Result r = a.images.open(url, null);
        if (r == null || r.in == null) return null;
        InputStream in = r.in;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        try { while ((n = in.read(buf)) > 0) out.write(buf, 0, n); } finally { in.close(); }
        return out.size() > 0 ? out.toByteArray() : null;
    }

    static byte[] jpeg(byte[] webp) {
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeByteArray(webp, 0, webp.length);
        if (b == null) return webp;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, out);
        b.recycle();
        return out.toByteArray();
    }

    static String mime(byte[] d) {
        if (d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "image/webp";
        if (d.length > 4 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        return "image/jpeg";
    }

    static String ext(String mime) {
        return mime.equals("image/webp") ? "webp" : mime.equals("image/png") ? "png" : "jpg";
    }

    static boolean toMediaStore(ContentResolver cr, String mime, String name, String sub, byte[] data) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, mime);
        v.put(MediaStore.Images.Media.RELATIVE_PATH, DEFAULT_DIR + (sub != null ? "/" + sub : ""));
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri u = null;
        try {
            u = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return false;
            OutputStream out = cr.openOutputStream(u);
            if (out == null) throw new java.io.IOException("no stream");
            try { out.write(data); } finally { out.close(); }
            v.clear();
            v.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(u, v, null, null);
            return true;
        } catch (Exception e) {
            if (u != null) try { cr.delete(u, null, null); } catch (Exception ignored) { }
            return false;
        }
    }

    /** The picked folder (or its subfolder sub, made if missing) as a document URI; null if it can't be used. */
    static Uri treeDir(ContentResolver cr, Uri tree, String sub) {
        try {
            Uri dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Cursor probe = cr.query(dir, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID}, null, null, null);
            if (probe == null) return null;
            probe.close();
            if (sub == null) return dir;
            Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(dir));
            Cursor c = cr.query(kids, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
            if (c != null) {
                try {
                    while (c.moveToNext()) {
                        if (sub.equals(c.getString(1)) && DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))
                            return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
                    }
                } finally { c.close(); }
            }
            return DocumentsContract.createDocument(cr, dir, DocumentsContract.Document.MIME_TYPE_DIR, sub);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean toTree(ContentResolver cr, Uri dir, String mime, String name, byte[] data) {
        try {
            Uri f = DocumentsContract.createDocument(cr, dir, mime, name);
            if (f == null) return false;
            OutputStream out = cr.openOutputStream(f);
            if (out == null) return false;
            try { out.write(data); } finally { out.close(); }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
