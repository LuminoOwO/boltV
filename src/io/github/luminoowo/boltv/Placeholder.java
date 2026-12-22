// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.HashMap;

/**
 * What a page looks like before it has loaded, shown at once on a tap so there is no blank page
 * while the site answers; it fades out when the page shows. An item page: the tapped card's photo
 * where the page's photo will be (until that has loaded too). A list of items: the grid's outline.
 */
final class Placeholder {
    final MainActivity a;
    final FrameLayout view;
    final ImageView photo;
    final Grid grid;
    final Card card;
    WebView forWeb;
    int token;
    boolean gridMode;
    /** For the page under the cover: shown (styled), and built (the site took it over, mods ran). */
    boolean pageShown, pageBuilt;

    Placeholder(MainActivity act) {
        a = act;
        view = new FrameLayout(a);
        view.setBackgroundColor(a.getColor(R.color.page_bg));
        view.setVisibility(View.GONE);
        view.setClickable(true); // the page under it is still invisible: no taps on it
        photo = new ImageView(a) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                setMeasuredDimension(width, width * 4 / 3); // the item page's photo is 3:4
            }
        };
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackgroundColor(a.getColor(R.color.gap));
        view.addView(photo, new FrameLayout.LayoutParams(-1, -2));
        grid = new Grid(a, a.getColor(R.color.gap));
        grid.setVisibility(View.GONE);
        view.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        card = new Card(a);
        card.setVisibility(View.GONE);
        view.addView(card, new FrameLayout.LayoutParams(-1, -1));
    }

    /**
     * The item page's first screen as the tapped card knows it, where the page will show it: Back and
     * More over the photo, then title, size · condition · brand, the prices, and the buy buttons at the
     * bottom. In the site's own CSS pixels (= dp) and colours (inject.js sends them along).
     */
    static final class Card extends View {
        JSONObject info;
        final android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        final float dp;
        final android.graphics.drawable.Drawable back;

        Card(Context c) {
            super(c);
            dp = c.getResources().getDisplayMetrics().density;
            back = c.getDrawable(R.drawable.ic_back).mutate();
            back.setTint(Color.WHITE);
        }

        static int color(String css, int fallback) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)").matcher(css == null ? "" : css);
            return m.find() ? Color.rgb(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))) : fallback;
        }

        /** Draws text with its top at y (dp); returns its width in px. */
        float text(Canvas c, String s, float x, float y, float size, int weight, int col) {
            tp.setTextSize(size * dp);
            tp.setTypeface(Ui.font(getContext(), weight));
            tp.setColor(col);
            Paint.FontMetrics fm = tp.getFontMetrics();
            float lh = size * 1.375f * dp; // the site's 16/22 and 14/18 lines, near enough
            c.drawText(s, x * dp, y * dp + (lh - (fm.descent - fm.ascent)) / 2 - fm.ascent, tp);
            return tp.measureText(s);
        }

        @Override protected void onDraw(Canvas c) {
            if (info == null) return;
            float w = getWidth() / dp, h = getHeight() / dp, photoH = w * 4 / 3;
            int text = color(info.optString("text"), Color.BLACK), muted = color(info.optString("muted"), Color.GRAY);
            int accent = color(info.optString("accent"), Color.MAGENTA), bg = color(info.optString("bg"), Color.WHITE);
            // Back and More over the photo (item-page mod: a 56 px bar, 48 px buttons 4 px in)
            p.setShadowLayer(2 * dp, 0, 0, 0x73000000);
            back.setBounds((int) (16 * dp), (int) (16 * dp), (int) (40 * dp), (int) (40 * dp));
            back.draw(c);
            p.setColor(Color.WHITE);
            for (int i = -1; i <= 1; i++) c.drawCircle((w - 28) * dp, (28 + i * 7) * dp, 1.75f * dp, p);
            p.clearShadowLayer();
            // title (two lines at most), then "size · condition · brand" (the brand in the accent)
            float y = photoH + 85;
            tp.setTextSize(16 * dp);
            tp.setTypeface(Ui.font(getContext(), Ui.MEDIUM));
            tp.setColor(text);
            String title = info.optString("title");
            android.text.StaticLayout tl = android.text.StaticLayout.Builder.obtain(title, 0, title.length(), tp, (int) ((w - 32) * dp))
                    .setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END)
                    .setLineSpacing(22 * dp - tp.getFontSpacing(), 1f).build();
            c.save();
            c.translate(16 * dp, y * dp + (22 * dp - tp.getFontSpacing()) / 2);
            tl.draw(c);
            c.restore();
            y += 22 * tl.getLineCount();
            String sub = info.optString("sub"), brand = info.optString("brand");
            float x = 16;
            if (sub.length() > 0) x += text(c, sub + (brand.length() > 0 ? " · " : ""), x, y, 16, Ui.REGULAR, muted) / dp;
            if (brand.length() > 0) text(c, brand, x, y, 16, Ui.REGULAR, accent);
            // prices: the item's price small, what you pay below it in the accent
            y += 22 + 12;
            if (info.optString("price").length() > 0) text(c, info.optString("price"), 16, y, 14, Ui.REGULAR, muted);
            String total = info.optString("total");
            if (total.length() > 0) {
                float tw = text(c, total, 16, y + 18, 16, Ui.REGULAR, accent) / dp;
                if (info.optString("incl").length() > 0) text(c, info.optString("incl"), 16 + tw + 6, y + 20, 14, Ui.REGULAR, accent);
            }
            // the buy buttons in their bar at the bottom
            float top = h - 108;
            p.setColor(bg);
            c.drawRect(0, top * dp, w * dp, h * dp, p);
            float bw = (w - 40) / 2;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp);
            p.setColor(accent);
            r.set(16.5f * dp, (top + 17.5f) * dp, (16 + bw - .5f) * dp, (top + 60.5f) * dp);
            c.drawRoundRect(r, 6 * dp, 6 * dp, p);
            p.setStyle(Paint.Style.FILL);
            r.set((24 + bw) * dp, (top + 17) * dp, (w - 16) * dp, (top + 61) * dp);
            c.drawRoundRect(r, 6 * dp, 6 * dp, p);
            centred(c, info.optString("offer"), 16 + bw / 2, top + 28, accent);
            centred(c, info.optString("buy"), 24 + bw + bw / 2, top + 28, bg);
            // "Vinted protects every purchase", underlined, under the buttons (item-page mod)
            String pr = info.optString("protects");
            if (pr.length() > 0) {
                tp.setUnderlineText(true);
                tp.setTextSize(12 * dp);
                tp.setTypeface(Ui.font(getContext(), Ui.REGULAR));
                float tw = tp.measureText(pr) / dp;
                text(c, pr, w / 2 - tw / 2, top + 72, 12, Ui.REGULAR, accent);
                tp.setUnderlineText(false);
            }
        }

        void centred(Canvas c, String s, float cx, float y, int col) {
            if (s.length() == 0) return;
            tp.setTextSize(16 * dp);
            tp.setTypeface(Ui.font(getContext(), Ui.MEDIUM));
            float tw = tp.measureText(s) / dp;
            text(c, s, cx - tw / 2, y, 16, Ui.MEDIUM, col);
        }
    }

    /** The outline of a catalog page: search field, title, filter, two columns of cards. */
    static final class Grid extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        Grid(Context c, int color) { super(c); p.setColor(color); }

        void box(Canvas c, float k, float x, float y, float w, float h, float rad) {
            r.set(x * k, y * k, (x + w) * k, (y + h) * k);
            c.drawRoundRect(r, rad * k, rad * k, p);
        }

        @Override protected void onDraw(Canvas c) {
            // in the site's own CSS pixels at its 454 px wide layout, scaled to this view
            float k = getWidth() / 454f, cw = 218, ch = 413;
            box(c, k, 10, 10, 434, 40, 8);
            box(c, k, 10, 88, 150, 24, 4);
            float[] chips = {108, 60, 68, 96, 80};
            for (int i = 0, x = 18; i < chips.length; x += chips[i++] + 8) box(c, k, x, 126, chips[i], 35, 17.5f);
            box(c, k, 10, 192, 90, 14, 4);
            for (int row = 0; 250 + row * ch < getHeight() / k; row++) {
                for (int col = 0; col < 2; col++) {
                    float x = 10 + col * cw, y = 250 + row * ch;
                    box(c, k, x, y, 210, 315, 4);
                    box(c, k, x, y + 327, 120, 12, 4);
                    box(c, k, x, y + 347, 80, 12, 4);
                    box(c, k, x, y + 371, 60, 14, 4);
                }
            }
        }
    }

    /** A list page (search results, a category) is loading in w: its outline until it is built. */
    void grid(WebView w) {
        if (a.built(w)) return;
        gridMode = true;
        start(w, null, null);
    }

    /** Any other page is loading in w: a plain page until it is built, never the site half done. */
    void cover(WebView w) {
        if (a.built(w)) return;
        gridMode = false;
        start(w, null, null);
    }

    /** A tab's page, shown before it is built (its first load): covered in place, no slide. */
    void coverTab(WebView w) {
        if (a.built(w) || w == forWeb) return;
        gridMode = false;
        slide = false;
        start(w, null, null);
        slide = true;
    }

    boolean slide = true;

    /** The item page in w is loading: the card's photo and texts until it is built. */
    void show(WebView w, final String url, JSONObject info) {
        if (a.built(w)) return; // already built (it was prepared while the finger rested)
        gridMode = false;
        start(w, url, info);
    }

    void start(WebView w, final String url, JSONObject info) {
        forWeb = w;
        // a page prepared while the finger rested may be showing already: then only its build is awaited
        pageShown = w.getAlpha() >= 1f;
        pageBuilt = false;
        grid.setVisibility(gridMode ? View.VISIBLE : View.GONE);
        photo.setVisibility(url != null ? View.VISIBLE : View.GONE);
        card.info = info;
        card.setVisibility(info != null ? View.VISIBLE : View.GONE);
        card.invalidate();
        final int my = ++token;
        final boolean slideNow = slide;
        photo.setImageDrawable(null);
        view.animate().cancel();
        // The photo is in the image cache (the card shows it): wait a moment for it, so the first frame
        // already has it and not a bare background
        final Runnable start = new Runnable() {
            boolean done;
            @Override public void run() {
                if (done || my != token) return;
                done = true;
                view.setAlpha(1f);
                view.setVisibility(View.VISIBLE);
                if (slideNow) {
                    view.setTranslationX(a.content.getWidth() * 0.25f);
                    view.animate().translationX(0).setDuration(180).start(); // as the page slides in
                } else view.setTranslationX(0f);
            }
        };
        if (url == null) start.run(); else a.ui.postDelayed(start, 80);
        a.ui.postDelayed(new Runnable() { @Override public void run() { if (my == token) hide(); } }, 8000);
        if (pageShown) capBuild(my);
        if (url == null) return;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    ImageCache.Result r = a.images.open(url, new HashMap<String, String>());
                    InputStream in = r.in;
                    b = BitmapFactory.decodeStream(in);
                    in.close();
                } catch (Exception ignored) { }
                final Bitmap bmp = b;
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        if (my != token) return;
                        if (bmp != null) photo.setImageBitmap(bmp);
                        a.ui.removeCallbacks(start);
                        start.run();
                    }
                });
            }
        }).start();
    }

    /** The page w is shown (styled). It stays covered until it is built too, at most 3 s more. */
    void revealed(final WebView w) {
        if (w != forWeb || pageShown) return;
        pageShown = true;
        capBuild(token);
        maybeFade();
    }

    /** The site has taken the page in w over and the mods have run on it (inject.js). */
    void built(WebView w) {
        if (w != forWeb) return;
        pageBuilt = true;
        maybeFade();
    }

    /** A page that never says it is built (the site changed, a slow phone) is shown after 3 s anyway. */
    void capBuild(final int my) {
        a.ui.postDelayed(new Runnable() {
            @Override public void run() { if (my == token && forWeb != null) { pageBuilt = true; maybeFade(); } }
        }, 3000);
    }

    void maybeFade() {
        if (forWeb == null || !pageShown || !pageBuilt) return;
        WebView w = forWeb;
        forWeb = null;
        if (view.getVisibility() != View.VISIBLE) { hide(); return; } // the page came first: not needed
        if (photo.getVisibility() == View.VISIBLE) waitForPhoto(w, token, 0);
        else fade(token);
    }

    /** 1 once the page's first photo has loaded and sits where the placeholder shows it (top, full width). */
    static final String PHOTO_JS = "(function(){var i=[].find.call(document.images,function(i){var r=i.getBoundingClientRect();"
            + "return Math.abs(r.top)<4&&r.width>innerWidth*.9});return i&&i.complete&&i.naturalWidth>0?1:0})()";

    void waitForPhoto(final WebView w, final int my, final int n) {
        w.evaluateJavascript(PHOTO_JS, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                if (my != token) return;
                if ("1".equals(v) || n >= 20) { fade(my); return; }
                a.ui.postDelayed(new Runnable() { @Override public void run() { waitForPhoto(w, my, n + 1); } }, 100);
            }
        });
    }

    void fade(final int my) {
        view.animate().alpha(0f).setDuration(120).withEndAction(new Runnable() {
            @Override public void run() { if (my == token) hide(); }
        }).start();
    }

    void hide() {
        token++;
        forWeb = null;
        view.animate().cancel();
        view.setVisibility(View.GONE);
        photo.setImageDrawable(null);
    }
}
