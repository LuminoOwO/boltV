// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

/**
 * Loading outlines (the Animations mod, Animations.java): a page's outline while it loads, where its
 * photos, lines of text, fields and buttons were the last time it was shown (inject.js measures them
 * once the page is built), in grey, with a shine moving over them. A page never seen yet has none,
 * except lists of items: those get a plain grid (also with outlines off, then without the shine).
 */
final class Skeleton extends View {
    /** One shape, in the page's CSS pixels: i photo, t line of text, b filled box, o bordered box, l divider. */
    static final class Shape {
        final char type;
        final float x, y, w, h, r;
        Shape(char type, float x, float y, float w, float h, float r) {
            this.type = type; this.x = x; this.y = y; this.w = w; this.h = h; this.r = r;
        }
    }

    final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    final Matrix m = new Matrix();
    final boolean dark;
    Shape[] shapes = new Shape[0];
    float cssw = 448;
    LinearGradient grad;
    int gradFor;
    long t0;

    Skeleton(Context c, int color, boolean dark) {
        super(c);
        this.dark = dark;
        base.setColor(color);
        line.setColor(color);
        line.setStyle(Paint.Style.STROKE);
    }

    boolean shining;

    /** Shows these shapes (null: none), the shine (if wanted) starting over. */
    void set(Shape[] s, float width, boolean shine) {
        shapes = s == null ? new Shape[0] : s;
        shining = shine;
        cssw = width > 200 && width < 2000 ? width : 448;
        t0 = SystemClock.uptimeMillis();
        invalidate();
    }

    boolean empty() { return shapes.length == 0; }

    static final long PERIOD = 1400;

    @Override protected void onDraw(Canvas c) {
        if (shapes.length == 0) return;
        float k = getWidth() / cssw;
        int w = getWidth();
        // the shine: a soft light band, slanted, crossing the screen left to right
        if (grad == null || gradFor != w) {
            int hi = dark ? 0x1CFFFFFF : 0xB3FFFFFF;
            float band = w * 0.45f;
            grad = new LinearGradient(0, 0, band, band * 0.35f, new int[]{0, hi, 0}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            gradFor = w;
            shine.setShader(grad);
        }
        float phase = ((SystemClock.uptimeMillis() - t0) % PERIOD) / (float) PERIOD;
        float band = w * 0.45f;
        m.setTranslate(-band + phase * (w + band * 2) - band * 0.3f, 0);
        grad.setLocalMatrix(m);
        line.setStrokeWidth(Math.max(1f, k));
        for (Shape s : shapes) {
            rf.set(s.x * k, s.y * k, (s.x + s.w) * k, (s.y + s.h) * k);
            if (rf.top > getHeight()) continue;
            float r = s.r * k;
            switch (s.type) {
                case 'o':
                    rf.inset(k / 2, k / 2);
                    c.drawRoundRect(rf, r, r, line);
                    break;
                case 'l':
                    c.drawRect(rf, base);
                    break;
                case 'b':
                    base.setAlpha(110);
                    c.drawRoundRect(rf, r, r, base);
                    base.setAlpha(255);
                    if (shining) c.drawRoundRect(rf, r, r, shine);
                    break;
                default:
                    c.drawRoundRect(rf, r, r, base);
                    if (shining) c.drawRoundRect(rf, r, r, shine);
            }
        }
        if (shining && isShown()) postInvalidateOnAnimation();
    }

    // ---- What was measured, per kind of page ----

    /** The kind of page an address shows: pages of one kind look alike (as inject.js names them). */
    static String kind(String url) {
        if (url == null) return null;
        String p = Uri.parse(url).getPath();
        if (p == null || p.equals("/") || p.isEmpty()) return "home";
        if (p.startsWith("/items/new")) return "sell";
        if (p.matches("/items/\\d+.*")) return "item";
        if (p.equals("/catalog") || p.equals("/catalog/")) return "search";
        if (p.startsWith("/catalog")) return "catalog";
        if (p.matches("/inbox/\\d+.*")) return "chat";
        if (p.startsWith("/inbox")) return "inbox";
        if (p.startsWith("/member/notifications")) return "notifications";
        if (p.matches("/member/\\d+.*")) return "member";
        if (p.startsWith("/settings")) return "settings";
        // any other page: its address without the numbers, at most three levels deep
        String[] seg = p.replaceAll("\\d+", "#").split("/");
        StringBuilder b = new StringBuilder("p:");
        for (int i = 1; i < seg.length && i <= 3; i++) b.append('/').append(seg[i]);
        return b.toString();
    }

    static SharedPreferences store(Context c) { return c.getSharedPreferences("outlines", Context.MODE_PRIVATE); }

    /** Remembers the outline inject.js measured on a page at url. */
    static void save(MainActivity c, String url, String json) {
        String kind = kind(url);
        JSONObject set = Animations.settings(c);
        if (set == null || !set.optBoolean("outline", true) || kind == null || json == null || json.length() > 40000) return;
        // kinds of page remembered at most (a few KB each); the one seen longest ago goes first
        int keep = 40;
        try { keep = Math.max(1, Integer.parseInt(set.optString("pages", "40"))); } catch (Exception ignored) { }
        try {
            JSONObject o = new JSONObject(json);
            if (o.optJSONArray("s") == null) return;
            o.put("at", System.currentTimeMillis());
            SharedPreferences sp = store(c);
            SharedPreferences.Editor e = sp.edit().putString(kind, o.toString());
            Map<String, ?> all = sp.getAll();
            for (int n = all.size() - (all.containsKey(kind) ? 1 : 0); n >= keep; n--) {
                String oldest = null;
                long at = Long.MAX_VALUE;
                for (Map.Entry<String, ?> en : all.entrySet()) {
                    long t = new JSONObject(String.valueOf(en.getValue())).optLong("at");
                    if (t < at) { at = t; oldest = en.getKey(); }
                }
                if (oldest == null) break;
                e.remove(oldest);
                all.remove(oldest);
            }
            e.apply();
        } catch (Exception ignored) { }
    }

    /** The outline last measured on this kind of page, or null; its width in CSS px goes in w[0]. */
    static Shape[] load(Context c, String url, float[] w) {
        String kind = kind(url);
        if (kind == null) return null;
        try {
            JSONObject o = new JSONObject(store(c).getString(kind, "{}"));
            JSONArray s = o.optJSONArray("s");
            if (s == null || s.length() == 0) return null;
            Shape[] out = new Shape[s.length()];
            for (int i = 0; i < out.length; i++) {
                JSONArray a = s.getJSONArray(i);
                String t = a.getString(0);
                out[i] = new Shape(t.isEmpty() ? 'i' : t.charAt(0), (float) a.getDouble(1), (float) a.getDouble(2),
                        (float) a.getDouble(3), (float) a.getDouble(4), (float) a.optDouble(5, 0));
            }
            w[0] = (float) o.optDouble("w", 448);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** A list of items never seen yet: search field, chips, two columns of cards (the site's layout). */
    static Shape[] grid(float cssw, float cssh) {
        java.util.ArrayList<Shape> l = new java.util.ArrayList<Shape>();
        float pad = 10, gap = 8, cw = (cssw - pad * 2 - gap) / 2, ph = cw * 1.5f;
        l.add(new Shape('b', pad, 10, cssw - pad * 2, 40, 8));
        float[] chips = {44, 72, 52, 84, 56};
        float x = pad;
        for (float cwid : chips) { l.add(new Shape('b', x, 62, cwid, 32, 16)); x += cwid + 8; }
        for (float y = 110; y < cssh; y += ph + 96) {
            for (int col = 0; col < 2; col++) {
                float cx = pad + col * (cw + gap);
                l.add(new Shape('i', cx, y, cw, ph, 4));
                l.add(new Shape('t', cx, y + ph + 10, cw * 0.55f, 10, 5));
                l.add(new Shape('t', cx, y + ph + 28, cw * 0.4f, 10, 5));
                l.add(new Shape('t', cx, y + ph + 50, cw * 0.3f, 12, 6));
            }
        }
        return l.toArray(new Shape[0]);
    }
}
