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
    /** The page as it last looked, while the same page loads again (the site moved on to a new document). */
    final ImageView still;
    final Skeleton skel;
    final Card card;
    WebView forWeb;
    int token;
    /** The tapped card's photo (address, and the picture once read), while the cover is for an item. */
    String photoUrl;
    Bitmap photoBmp;
    boolean gridMode;
    /** The cover is the page's picture from last time (Fast inbox): the live page waits for its content. */
    boolean shotMode;
    /** For the page under the cover: shown (styled), and built (the site took it over, mods ran). */
    boolean pageShown, pageBuilt;

    Placeholder(MainActivity act) {
        a = act;
        view = new FrameLayout(a);
        view.setBackgroundColor(a.col(R.color.page_bg));
        view.setVisibility(View.GONE);
        view.setClickable(true); // the page under it is still invisible: no taps on it
        photo = new ImageView(a) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                setMeasuredDimension(width, width * 4 / 3); // the item page's photo is 3:4
            }
        };
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackgroundColor(a.col(R.color.gap));
        // full screen at once, before the page is there (its own photos replace it once it is)
        photo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (photoUrl != null) a.viewer.showCover(photoUrl, photoBmp); }
        });
        // the page's outline under everything else: the photo, the card's texts and a still go over it
        skel = new Skeleton(a, a.col(R.color.skeleton), a.dark);
        view.addView(skel, new FrameLayout.LayoutParams(-1, -1));
        view.addView(photo, new FrameLayout.LayoutParams(-1, -2));
        still = new ImageView(a);
        still.setScaleType(ImageView.ScaleType.FIT_START);
        still.setVisibility(View.GONE);
        view.addView(still, new FrameLayout.LayoutParams(-1, -1));
        card = new Card(a);
        card.setVisibility(View.GONE);
        view.addView(card, new FrameLayout.LayoutParams(-1, -1));
    }

    /**
     * The item page's first screen as the tapped card knows it, where the page will show it: Back and
     * More over the photo, the favourites button on it, then title, size · condition · brand, the
     * prices, and the buy buttons at the bottom. Drawn in the page's own CSS pixels (the last item
     * page sent its width, so the scale is the page's even with zoomed or wide pages), sizes and
     * colours, as measured on the page: the same layout as an item without banners above the title.
     */
    static final class Card extends View {
        JSONObject info;
        final android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        final float dp;
        float k;
        /** The page's text zoom (the phone's font size setting): its text and lines are that much bigger. */
        float zoom = 1f;
        final android.graphics.drawable.Drawable back, heart;

        Card(Context c) {
            super(c);
            dp = c.getResources().getDisplayMetrics().density;
            k = dp;
            back = c.getDrawable(R.drawable.ic_back).mutate();
            back.setTint(Color.WHITE);
            heart = c.getDrawable(R.drawable.ic_p_heart).mutate();
        }

        static int color(String css, int fallback) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)(?:,\\s*([\\d.]+))?").matcher(css == null ? "" : css);
            if (!m.find()) return fallback;
            int al = m.group(4) == null ? 255 : Math.round(Float.parseFloat(m.group(4)) * 255);
            return Color.argb(al, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        }

        void font(float size, int weight, int col) {
            tp.setTextSize(size * zoom * k);
            tp.setTypeface(Ui.font(getContext(), weight));
            tp.setColor(col);
        }

        /** Width of s in CSS px at this size and weight. */
        float width(String s, float size, int weight) {
            font(size, weight, 0);
            return tp.measureText(s) / k;
        }

        /** Draws s in a line box lh high with its top at y, as the browser does; returns its width (CSS px). */
        float text(Canvas c, String s, float x, float y, float size, float lh, int weight, int col) {
            font(size, weight, col);
            Paint.FontMetrics fm = tp.getFontMetrics();
            c.drawText(s, x * k, y * k + (lh * zoom * k - (fm.descent - fm.ascent)) / 2 - fm.ascent, tp);
            return tp.measureText(s) / k;
        }

        static final int BODY = 375; // the site's regular text weight

        @Override protected void onDraw(Canvas c) {
            if (info == null) return;
            double cssw = info.optDouble("cssw", 0);
            k = cssw > 200 && cssw < 2000 ? (float) (getWidth() / cssw) : dp;
            float w = getWidth() / k, h = getHeight() / k, photoH = w * 4 / 3;
            int text = color(info.optString("text"), Color.BLACK), muted = color(info.optString("muted"), Color.GRAY);
            int accent = color(info.optString("accent"), Color.MAGENTA), bg = color(info.optString("bg"), Color.WHITE);
            // Back and More over the photo (item-page mod: a 56 px bar, 48 px buttons 4 px in)
            p.setShadowLayer(2 * k, 0, 0, 0x73000000);
            back.setBounds(Math.round(16 * k), Math.round(16 * k), Math.round(40 * k), Math.round(40 * k));
            back.draw(c);
            p.setColor(Color.WHITE);
            for (int i = -1; i <= 1; i++) c.drawCircle((w - 28) * k, (28 + i * 7) * k, 2 * k, p);
            p.clearShadowLayer();
            // the favourites button on the photo, bottom right: heart and count in a round box
            String favs = info.optString("favs");
            float fw = 9 + 24 + 9 + (favs.length() > 0 ? 4 + width(favs, 16, BODY) : 0);
            float fx = w - 16 - fw, fy = photoH - 58;
            r.set(fx * k, fy * k, (fx + fw) * k, (fy + 42) * k);
            p.setColor(color(info.optString("hbg"), bg));
            c.drawRoundRect(r, 21 * k, 21 * k, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(k);
            p.setColor(color(info.optString("hbd"), text));
            r.inset(k / 2, k / 2);
            c.drawRoundRect(r, 21 * k, 21 * k, p);
            p.setStyle(Paint.Style.FILL);
            int hcol = color(info.optString("hcol"), muted);
            heart.setTint(hcol);
            heart.setBounds(Math.round((fx + 9) * k), Math.round((fy + 9) * k), Math.round((fx + 33) * k), Math.round((fy + 33) * k));
            heart.draw(c);
            if (favs.length() > 0) text(c, favs, fx + 37, fy + (42 - 22 * zoom) / 2, 16, 22, BODY, hcol);
            // the banner the last item page had under the photo (its room and colour; its words come with the page)
            float gap = (float) Math.max(0, Math.min(200, info.optDouble("gap", 0)));
            if (gap > 0) {
                // a card with round top corners
                float rad = (float) Math.max(0, Math.min(24, info.optDouble("gaprad", 0)));
                p.setColor(color(info.optString("gapbg"), bg));
                c.save();
                c.clipRect(0, photoH * k, w * k, (photoH + gap) * k);
                r.set(0, photoH * k, w * k, (photoH + gap + rad) * k);
                c.drawRoundRect(r, rad * k, rad * k, p);
                c.restore();
            }
            // title (up to four lines), 16 px under the photo (or that banner)
            float y = photoH + gap + 16;
            font(16, Ui.MEDIUM, text);
            String title = info.optString("title");
            float lh = 22 * zoom * k;
            android.text.StaticLayout tl = android.text.StaticLayout.Builder.obtain(title, 0, title.length(), tp, (int) ((w - 32) * k))
                    .setMaxLines(4).setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false)
                    .setLineSpacing(lh - tp.getFontSpacing(), 1f).build();
            Paint.FontMetrics fm = tp.getFontMetrics();
            c.save();
            c.translate(16 * k, y * k + (lh - (fm.descent - fm.ascent)) / 2);
            tl.draw(c);
            c.restore();
            y += 22 * zoom * tl.getLineCount();
            // "size · condition · brand": the parts 4 px either side of the dots, the brand a link
            java.util.List<String> parts = new java.util.ArrayList<String>();
            for (String part : info.optString("sub").split("\\s+·\\s+")) if (part.trim().length() > 0) parts.add(part.trim());
            String brand = info.optString("brand");
            float x = 16;
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) x += 4 + text(c, "·", x + 4, y, 16, 22, BODY, muted) + 4;
                x += text(c, parts.get(i), x, y, 16, 22, BODY, muted);
            }
            // without a brand the card shows the title there (games): that isn't one
            if (brand.length() > 0 && !parts.contains(brand) && !brand.trim().equalsIgnoreCase(title.trim())) {
                if (!parts.isEmpty()) x += 4 + text(c, "·", x + 4, y, 16, 22, BODY, muted) + 4;
                tp.setUnderlineText(true);
                text(c, brand, x, y, 16, 22, BODY, accent);
                tp.setUnderlineText(false);
            }
            // the prices: the item's own, small, then what you pay in the accent with "incl. fee"
            y += 22 * zoom + 12;
            if (info.optString("price").length() > 0) text(c, info.optString("price"), 16, y, 14, 18, BODY, muted);
            String total = info.optString("total");
            if (info.optBoolean("one")) {
                // a mod's one price (Real price) stands where the two lines were, as the page will have it
                if (total.length() > 0) text(c, total, 16, y, 20, 28, BODY, color(info.optString("totalcol"), accent));
            } else if (total.length() > 0) {
                float tw = text(c, total, 16, y + 18 * zoom, 16, 22, BODY, accent);
                if (info.optString("incl").length() > 0) text(c, info.optString("incl"), 16 + tw + 4, y + 20 * zoom, 14, 18, BODY, accent);
            }
            // the buy buttons in their bar at the bottom, a faint line on top
            float top = h - 108;
            p.setColor(color(info.optString("barbg"), bg));
            c.drawRect(0, top * k, w * k, h * k, p);
            p.setColor(color(info.optString("barline"), 0x14808080));
            c.drawRect(0, top * k, w * k, top * k + Math.max(1f, k), p);
            float bw = (w - 40) / 2;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(k);
            p.setColor(accent);
            r.set(16.5f * k, (top + 17.5f) * k, (16 + bw - .5f) * k, (top + 60.5f) * k);
            c.drawRoundRect(r, 6 * k, 6 * k, p);
            p.setStyle(Paint.Style.FILL);
            r.set((24 + bw) * k, (top + 17) * k, (w - 16) * k, (top + 61) * k);
            c.drawRoundRect(r, 6 * k, 6 * k, p);
            centred(c, info.optString("offer"), 16 + bw / 2, top + 17 + (44 - 22 * zoom) / 2, accent);
            centred(c, info.optString("buy"), 24 + bw + bw / 2, top + 17 + (44 - 22 * zoom) / 2, bg);
            // "Vinted protects every purchase", underlined, under the buttons (item-page mod)
            String pr = info.optString("protects");
            if (pr.length() > 0) {
                tp.setUnderlineText(true);
                // the site's font is narrower at this size: as wide as the page had it
                float tw = width(pr, 12, 400), want = (float) info.optDouble("protw", 0);
                if (want > tw * 0.8f && want < tw * 1.1f) { tp.setTextScaleX(want / tw); tw = want; }
                text(c, pr, w / 2 - tw / 2, top + 77, 12, 15, 400, accent);
                tp.setUnderlineText(false);
                tp.setTextScaleX(1f);
            }
        }

        void centred(Canvas c, String s, float cx, float y, int col) {
            if (s.length() == 0) return;
            text(c, s, cx - width(s, 16, Ui.MEDIUM) / 2, y, 16, 22, Ui.MEDIUM, col);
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

    /**
     * The page shown in w starts loading a new document (the site went on to the same page again, a
     * sign-in renewed): its last look stays on screen, still, until the new one is built.
     */
    void freeze(WebView w) {
        if (w == forWeb || w.getWidth() == 0 || w.getHeight() == 0) return;
        Bitmap b;
        try {
            b = Bitmap.createBitmap(w.getWidth(), w.getHeight(), Bitmap.Config.RGB_565);
            Canvas c = new Canvas(b);
            c.translate(-w.getScrollX(), -w.getScrollY());
            w.draw(c);
        } catch (Throwable e) {
            return;
        }
        gridMode = false;
        slide = false;
        start(w, null, null);
        slide = true;
        // WebView often draws nothing into a bitmap (it draws on the GPU): then the page's outline shows
        if (blank(b)) { b.recycle(); return; }
        shotMode = false;
        still.setImageBitmap(b);
        still.setVisibility(View.VISIBLE);
    }

    /** Whether a snapshot is one colour all over (a grid of points is enough to tell). */
    static boolean blank(Bitmap b) {
        int first = b.getPixel(0, 0);
        for (int y = 0; y < 12; y++)
            for (int x = 0; x < 12; x++)
                if (b.getPixel((b.getWidth() - 1) * x / 11, (b.getHeight() - 1) * y / 11) != first) return false;
        return true;
    }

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
        // the outline this kind of page had last time (Animations mod; a list never seen: a plain
        // grid); not under a card
        JSONObject mod = Animations.settings(a);
        float[] cw = {448};
        Skeleton.Shape[] sh = info != null || mod == null || !mod.optBoolean("outline", true) ? null : Skeleton.load(a, a.urlOf(w), cw);
        if (sh == null && gridMode && info == null) {
            sh = Skeleton.grid(454, a.content.getHeight() / (a.content.getWidth() / 454f));
            cw[0] = 454;
        }
        skel.set(sh, cw[0], mod != null && mod.optBoolean("shine", true));
        skel.setVisibility(sh != null ? View.VISIBLE : View.GONE);
        still.setVisibility(View.GONE);
        still.setImageDrawable(null);
        // the Inbox, Notifications or a chat: as it looked last time (Fast inbox mod)
        Bitmap shot = info == null && url == null ? PageShots.load(a, a.urlOf(w)) : null;
        shotMode = shot != null;
        if (shotMode) {
            still.setImageBitmap(shot);
            still.setVisibility(View.VISIBLE);
            skel.setVisibility(View.GONE);
        }
        photo.setVisibility(url != null ? View.VISIBLE : View.GONE);
        card.info = info;
        card.zoom = Math.max(50, Math.min(300, w.getSettings().getTextZoom())) / 100f;
        photoUrl = url;
        photoBmp = null;
        card.setVisibility(info != null ? View.VISIBLE : View.GONE);
        card.invalidate();
        final int my = ++token;
        final boolean slideNow = slide && Animations.on(a, "slide");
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
                        if (bmp != null) { photo.setImageBitmap(bmp); photoBmp = bmp; }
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
        // the photos were opened full screen from the cover: the page's own, all of them, take over
        if (a.viewer.fromCover && w == a.visibleWeb()) {
            final String from = w.getUrl();
            w.evaluateJavascript("window.boltv&&boltv.photoList?boltv.photoList():'[]'", new android.webkit.ValueCallback<String>() {
                @Override public void onReceiveValue(String v) {
                    try { a.viewer.more(new org.json.JSONTokener(v).nextValue().toString(), from); } catch (Exception ignored) { }
                }
            });
        }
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
        if (photo.getVisibility() == View.VISIBLE) {
            // the card's photo goes under the page's own while that loads: the page can show at once
            if (photoUrl != null) w.evaluateJavascript("window.boltv&&boltv.thumb&&boltv.thumb(" + JSONObject.quote(photoUrl) + ")", null);
            waitForPhoto(w, token, 0);
        }
        else if (shotMode) waitForContent(w, token, 0);
        else fade(token);
    }

    /** 1 once the page's first photo has loaded and sits where the placeholder shows it (top, full width). */
    static final String PHOTO_JS = "(function(){var i=[].find.call(document.images,function(i){var r=i.getBoundingClientRect();"
            + "return Math.abs(r.top)<4&&r.width>innerWidth*.9});return i&&(i.complete&&i.naturalWidth>0||i.__boltvThumb)?1:0})()";

    void waitForPhoto(final WebView w, final int my, final int n) {
        w.evaluateJavascript(PHOTO_JS, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                if (my != token) return;
                if ("1".equals(v) || n >= 20) { fade(my); return; }
                a.ui.postDelayed(new Runnable() { @Override public void run() { waitForPhoto(w, my, n + 1); } }, 100);
            }
        });
    }

    /**
     * 1 once the page has its content: no loading placeholder or spinner of the site's left, and
     * nothing added or changed for 250 ms (a list or chat that arrives in parts).
     */
    static final String CONTENT_JS = "(function(){var d=document;if(!window.__boltvQuiet){window.__boltvQuiet=Date.now();"
            + "new MutationObserver(function(){window.__boltvQuiet=Date.now()}).observe(d.body||d.documentElement,{childList:true,subtree:true})}"
            + "var l=d.querySelectorAll('.react-loading-skeleton,[aria-busy=\"true\"],[class*=\"Loader__\"],[class*=\"Spinner\"]');"
            + "for(var i=0;i<l.length;i++)if(l[i].checkVisibility?l[i].checkVisibility():l[i].offsetParent)return 0;"
            + "return Date.now()-window.__boltvQuiet>250?1:0})()";

    /** The picture stays until the live page has its content (at most 3 s after it is built). */
    void waitForContent(final WebView w, final int my, final int n) {
        w.evaluateJavascript(CONTENT_JS, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                if (my != token) return;
                if ("1".equals(v) || n >= 30) { fade(my); return; }
                a.ui.postDelayed(new Runnable() { @Override public void run() { waitForContent(w, my, n + 1); } }, 100);
            }
        });
    }

    void fade(final int my) {
        // the outline gives way a little slower than a photo: the page comes up through it
        view.animate().alpha(0f).setDuration(skel.getVisibility() == View.VISIBLE && card.getVisibility() != View.VISIBLE ? 200 : 120).withEndAction(new Runnable() {
            @Override public void run() { if (my == token) hide(); }
        }).start();
    }

    void hide() {
        token++;
        forWeb = null;
        view.animate().cancel();
        view.setVisibility(View.GONE);
        photo.setImageDrawable(null);
        still.setImageDrawable(null);
        still.setVisibility(View.GONE);
        skel.set(null, 0, false);
        photoUrl = null;
        photoBmp = null;
        shotMode = false;
    }
}
