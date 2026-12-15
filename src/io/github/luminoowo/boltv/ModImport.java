package io.github.luminoowo.boltv;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Adds a user mod from a .zip file or a folder picked with the system file picker: its mod.json,
 * mod.css and mod.js (at the top or in one folder inside) are copied to Mods.userDir(). Nothing else
 * is read. A mod with the same id is replaced.
 */
final class ModImport {
    static final String[] FILES = {"mod.json", "mod.css", "mod.js"};
    static final int MAX_FILE = 1024 * 1024;

    /** The result: the mod's id, or an error message. */
    static final class Result {
        String id, name, error;
        boolean replaced;
    }

    static Result fromZip(Context c, Uri uri) {
        Map<String, byte[]> got = new HashMap<String, byte[]>();
        String folder = null;
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            ZipInputStream z = new ZipInputStream(in);
            ZipEntry e;
            int entries = 0;
            while ((e = z.getNextEntry()) != null && ++entries < 2000) {
                if (e.isDirectory()) continue;
                String path = e.getName().replace('\\', '/');
                if (path.startsWith("__MACOSX/") || path.contains("../")) continue;
                int slash = path.lastIndexOf('/');
                String name = path.substring(slash + 1), dir = slash < 0 ? "" : path.substring(0, slash);
                if (!isModFile(name) || dir.indexOf('/') >= 0) continue; // the top or one folder deep
                if (got.containsKey(name)) continue;
                byte[] b = read(z);
                if (b == null) return error(c, R.string.mi_too_big);
                got.put(name, b);
                if (name.equals("mod.json")) folder = dir;
            }
            z.close();
        } catch (Exception ex) {
            return error(c, R.string.mi_unreadable);
        }
        String fallback = folder != null && folder.length() > 0 ? folder : stripExt(displayName(c, uri));
        return write(c, got, fallback);
    }

    static Result fromTree(Context c, Uri tree) {
        Map<String, byte[]> got = new HashMap<String, byte[]>();
        ContentResolver cr = c.getContentResolver();
        String folderName = null;
        try {
            String docId = DocumentsContract.getTreeDocumentId(tree);
            Uri self = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
            folderName = displayName(c, self);
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
            Cursor q = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (q != null) {
                while (q.moveToNext()) {
                    String name = q.getString(1);
                    if (!isModFile(name)) continue;
                    InputStream in = cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, q.getString(0)));
                    byte[] b = read(in);
                    in.close();
                    if (b == null) { q.close(); return error(c, R.string.mi_too_big); }
                    got.put(name, b);
                }
                q.close();
            }
        } catch (Exception ex) {
            return error(c, R.string.mi_unreadable);
        }
        return write(c, got, folderName);
    }

    static Result write(Context c, Map<String, byte[]> got, String fallbackId) {
        byte[] json = got.get("mod.json");
        if (json == null) return error(c, R.string.mi_no_json);
        JSONObject o;
        try { o = new JSONObject(new String(json, "UTF-8")); } catch (Exception e) { return error(c, R.string.mi_bad_json); }
        if (!got.containsKey("mod.css") && !got.containsKey("mod.js")) return error(c, R.string.mi_empty);
        String id = idFrom(o.optString("id", ""));
        if (id == null) id = idFrom(fallbackId);
        if (id == null) id = idFrom(o.optString("name", ""));
        if (id == null) return error(c, R.string.mi_no_id);
        File dir = new File(Mods.userDir(c), id);
        Result r = new Result();
        r.id = id;
        r.name = o.optString("name", id);
        r.replaced = dir.isDirectory();
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return error(c, R.string.mi_unreadable);
            for (String f : FILES) {
                File out = new File(dir, f);
                byte[] b = got.get(f);
                if (b == null) { out.delete(); continue; }
                FileOutputStream w = new FileOutputStream(out);
                w.write(b);
                w.close();
            }
        } catch (Exception e) {
            return error(c, R.string.mi_unreadable);
        }
        return r;
    }

    /** Deletes a user mod's folder (id without the "user-" prefix). */
    static boolean remove(Context c, String id) {
        File dir = new File(Mods.userDir(c), id);
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        return dir.delete();
    }

    static boolean isModFile(String n) {
        for (String f : FILES) if (f.equals(n)) return true;
        return false;
    }

    /** lowercase letters, digits and '-', as Mods expects; null if nothing is left */
    static String idFrom(String s) {
        if (s == null) return null;
        String id = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]+", "-").replaceAll("^-+|-+$", "");
        if (id.length() > 41) id = id.substring(0, 41).replaceAll("-+$", "");
        return id.matches("[a-z0-9][a-z0-9-]{0,40}") ? id : null;
    }

    static String stripExt(String n) {
        if (n == null) return null;
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    static String displayName(Context c, Uri uri) {
        try {
            Cursor q = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (q != null) {
                try { if (q.moveToFirst()) return q.getString(0); } finally { q.close(); }
            }
        } catch (Exception ignored) { }
        return null;
    }

    static byte[] read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_FILE) return null;
        }
        return out.toByteArray();
    }

    static Result error(Context c, int res) {
        Result r = new Result();
        r.error = c.getString(res);
        return r;
    }
}
