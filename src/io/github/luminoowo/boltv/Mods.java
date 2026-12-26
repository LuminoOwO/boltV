// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Mods: CSS/JS bundles injected into Vinted pages (format: docs/MODS.md).
 * Built-in mods ship in assets/mods/<id>/; user mods live in userDir(), same format, and stay off
 * until the user turns them on. The enabled state is stored as "mod_<id>" in the settings.
 */
final class Mods {
    private Mods() { }

    static final class Mod {
        String id, name, description, css = "", js = "";
        /** permanent: a built-in part of the app, always on and not listed under Mods. */
        boolean builtIn, defaultOn, permanent;
        /** Settings the mod declares (docs/MODS.md); null if it has none. */
        JSONArray settings;
        /** The whole mod.json, for data a built-in mod hands to the app (e.g. size ids). */
        JSONObject json;
    }

    /**
     * User mods: Android/data/<package>/files/mods/<id>/. Other apps cannot write there (Android 11+),
     * but adb and USB file access can, which is enough until the app gets an import screen.
     */
    static File userDir(Context c) {
        File ext = c.getExternalFilesDir(null);
        return new File(ext != null ? ext : c.getFilesDir(), "mods");
    }

    static List<Mod> all(Context c) {
        List<Mod> out = new ArrayList<Mod>();
        try {
            String[] ids = c.getAssets().list("mods");
            if (ids != null) {
                Arrays.sort(ids);
                for (String id : ids) {
                    Mod m = read(id, true, asset(c, "mods/" + id + "/mod.json"),
                            asset(c, "mods/" + id + "/mod.css"), asset(c, "mods/" + id + "/mod.js"));
                    if (m != null) out.add(m);
                }
            }
        } catch (Exception ignored) { }
        File[] dirs = userDir(c).listFiles();
        if (dirs != null) {
            Arrays.sort(dirs);
            for (File d : dirs) {
                if (!d.isDirectory() || !d.getName().matches("[a-z0-9][a-z0-9-]{0,40}")) continue;
                Mod m = read("user-" + d.getName(), false, file(new File(d, "mod.json")),
                        file(new File(d, "mod.css")), file(new File(d, "mod.js")));
                if (m != null) out.add(m);
            }
        }
        return out;
    }

    static Mod read(String id, boolean builtIn, String json, String css, String js) {
        if (json == null) return null;
        try {
            JSONObject o = new JSONObject(json);
            Mod m = new Mod();
            m.id = id;
            m.builtIn = builtIn;
            m.name = o.optString("name", id);
            m.description = o.optString("description", "");
            m.defaultOn = builtIn && o.optBoolean("enabled", true); // user mods start off
            m.permanent = builtIn && o.optBoolean("permanent", false);
            m.json = o;
            m.css = css == null ? "" : css;
            m.js = js == null ? "" : js;
            m.settings = o.optJSONArray("settings");
            if (m.settings != null && m.settings.length() == 0) m.settings = null;
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean enabled(SharedPreferences prefs, Mod m) {
        return m.permanent || prefs.getBoolean("mod_" + m.id, m.defaultOn);
    }

    /** A built-in mod by id, or null. */
    static Mod builtIn(Context c, String id) {
        return read(id, true, asset(c, "mods/" + id + "/mod.json"), asset(c, "mods/" + id + "/mod.css"), asset(c, "mods/" + id + "/mod.js"));
    }

    /** The settings of a built-in mod the app itself acts on, or null while it is off. */
    static JSONObject ifOn(Context c, SharedPreferences prefs, String id) {
        Mod m = builtIn(c, id);
        return m != null && enabled(prefs, m) ? values(prefs, m) : null;
    }

    /**
     * The mod's settings: the stored values over the defaults its settings declare. Keys of
     * fields inside a list are kept per list entry.
     */
    static JSONObject values(SharedPreferences prefs, Mod m) {
        JSONObject v = new JSONObject();
        try {
            if (m.settings != null) defaults(m.settings, v);
            String stored = prefs.getString("modset_" + m.id, null);
            if (stored != null) {
                JSONObject s = new JSONObject(stored);
                java.util.Iterator<String> it = s.keys();
                while (it.hasNext()) { String k = it.next(); v.put(k, s.get(k)); }
            }
        } catch (Exception ignored) { }
        return v;
    }

    static void defaults(JSONArray fields, JSONObject into) throws org.json.JSONException {
        for (int i = 0; i < fields.length(); i++) {
            JSONObject f = fields.getJSONObject(i);
            String key = f.optString("key", "");
            String type = f.optString("type");
            // a page only groups fields: their values are kept beside the others
            if (type.equals("page") && f.optJSONArray("fields") != null) { defaults(f.getJSONArray("fields"), into); continue; }
            if (key.length() == 0 || into.has(key)) continue;
            if (type.equals("switch")) into.put(key, f.optBoolean("default", false));
            else if (type.equals("choice")) into.put(key, f.optString("default", ""));
            else if (type.equals("multi")) into.put(key, f.has("default") ? f.getJSONArray("default") : new JSONArray());
            else if (type.equals("list") || type.equals("words")) into.put(key, f.has("default") ? f.getJSONArray("default") : new JSONArray());
        }
    }

    static void save(SharedPreferences prefs, Mod m, JSONObject values) {
        prefs.edit().putString("modset_" + m.id, values.toString()).apply();
    }

    /** CSS of all enabled mods, in order. */
    static String css(List<Mod> mods, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        for (Mod m : mods) {
            if (enabled(prefs, m) && m.css.length() > 0) sb.append("\n/* mod: ").append(m.id).append(" */\n").append(m.css);
        }
        return sb.toString();
    }

    /** JS of all enabled mods, each wrapped so one broken mod cannot stop the others. */
    static String js(List<Mod> mods, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        for (Mod m : mods) {
            if (!enabled(prefs, m) || m.js.trim().length() == 0) continue;
            // Each mod sees the shared API plus its own settings as boltv.settings
            String api = m.settings == null ? "api"
                    : "Object.assign(Object.create(api),{settings:" + values(prefs, m).toString() + "})";
            sb.append("try{(function(boltv){\n").append(m.js).append("\n})(").append(api)
                    .append(");}catch(e){console.error('boltV mod ").append(m.id).append(":',e);}\n");
        }
        return sb.toString();
    }

    static String asset(Context c, String path) {
        try {
            return read(c.getAssets().open(path));
        } catch (Exception e) {
            return null;
        }
    }

    static String file(File f) {
        try {
            return f.isFile() ? read(new FileInputStream(f)) : null;
        } catch (Exception e) {
            return null;
        }
    }

    static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
