// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Optional update check (off by default): at most once a day, asks GitHub for the latest boltV
 * release. Nothing but that one request; no IDs are sent.
 */
final class Updates {
    static final String PREF = "update_check";
    static final String LATEST = "https://api.github.com/repos/LuminoOwO/boltV/releases/latest";
    static final long DAY_MS = 24 * 60 * 60 * 1000L;

    private Updates() { }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** The newer release's version, if the last check found one. */
    static String available(Context c) {
        String v = prefs(c).getString("update_latest", null);
        return v != null && newer(v, BuildConfig.VERSION_NAME) ? v : null;
    }

    /** Checks if on and due (or now, if forced); a toast tells about a newer release once. */
    static void check(final Context ctx, boolean force) {
        final Context c = ctx.getApplicationContext();
        final SharedPreferences p = prefs(c);
        if (!p.getBoolean(PREF, false)) return;
        if (!force && System.currentTimeMillis() - p.getLong("update_at", 0) < DAY_MS) return;
        p.edit().putLong("update_at", System.currentTimeMillis()).apply();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(LATEST).openConnection();
                    con.setConnectTimeout(15000);
                    con.setReadTimeout(15000);
                    con.setRequestProperty("Accept", "application/vnd.github+json");
                    con.setRequestProperty("User-Agent", "boltV");
                    if (con.getResponseCode() != 200) return;
                    InputStream in = con.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    in.close();
                    String tag = new JSONObject(out.toString("UTF-8")).optString("tag_name", "");
                    final String v = tag.startsWith("v") ? tag.substring(1) : tag;
                    if (!v.matches("\\d+\\.\\d+\\.\\d+")) return;
                    p.edit().putString("update_latest", v).apply();
                    if (newer(v, BuildConfig.VERSION_NAME) && !v.equals(p.getString("update_told", ""))) {
                        p.edit().putString("update_told", v).apply();
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override public void run() {
                                Toast.makeText(c, c.getString(R.string.update_toast, v), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                } catch (Exception ignored) { }
            }
        }).start();
    }

    /** True if release a is newer than the running version b ("1.2.0-dev.31" is older than 1.2.0). */
    static boolean newer(String a, String b) {
        int[] x = parse(a), y = parse(b);
        for (int i = 0; i < 3; i++) if (x[i] != y[i]) return x[i] > y[i];
        return b.contains("-") && !a.contains("-");
    }

    static int[] parse(String v) {
        int[] r = new int[3];
        String[] p = v.split("-")[0].split("\\.");
        for (int i = 0; i < 3 && i < p.length; i++) {
            try { r[i] = Integer.parseInt(p[i]); } catch (NumberFormatException ignored) { }
        }
        return r;
    }
}
