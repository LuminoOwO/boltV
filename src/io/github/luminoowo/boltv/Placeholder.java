// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;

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
    WebView forWeb;
    int token;
    boolean gridMode;

    Placeholder(MainActivity act) {
        a = act;
        view = new FrameLayout(a);
        view.setBackgroundColor(a.nativePageColor());
        view.setVisibility(View.GONE);
        view.setClickable(true); // the page under it is still invisible: no taps on it
        photo = new ImageView(a) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                setMeasuredDimension(width, width * 4 / 3); // the item page's photo is 3:4
            }
        };
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackgroundColor(a.nativeGapColor());
        view.addView(photo, new FrameLayout.LayoutParams(-1, -2));
        grid = new Grid(a, a.nativeGapColor());
        grid.setVisibility(View.GONE);
        view.addView(grid, new FrameLayout.LayoutParams(-1, -1));
    }

    void applyTheme() {
        view.setBackgroundColor(a.nativePageColor());
        photo.setBackgroundColor(a.nativeGapColor());
        grid.setColor(a.nativeGapColor());
    }

    /** The outline of a catalog page: search field, title, filter, two columns of cards. */
    static final class Grid extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        Grid(Context c, int color) { super(c); p.setColor(color); }
        void setColor(int color) { p.setColor(color); invalidate(); }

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

    /** A list page (search results, a category) is loading in w: its outline until it shows. */
    void grid(WebView w) {
        if (w.getAlpha() >= 1f) return;
        gridMode = true;
        start(w, null);
    }

    /** The item page in w is loading: show the card's photo until it is there. */
    void show(WebView w, final String url) {
        if (w.getAlpha() >= 1f) return; // already showing (it was prepared while the finger rested)
        gridMode = false;
        start(w, url);
    }

    void start(WebView w, final String url) {
        forWeb = w;
        grid.setVisibility(gridMode ? View.VISIBLE : View.GONE);
        photo.setVisibility(gridMode ? View.GONE : View.VISIBLE);
        final int my = ++token;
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
                view.setTranslationX(a.content.getWidth() * 0.25f);
                view.animate().translationX(0).setDuration(180).start(); // as the page slides in
            }
        };
        if (url == null) start.run(); else a.ui.postDelayed(start, 80);
        a.ui.postDelayed(new Runnable() { @Override public void run() { if (my == token) hide(); } }, 6000);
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

    /** The page w is shown: once its first photo has loaded too (at most ~2 s), fade out. */
    void revealed(final WebView w) {
        if (w != forWeb) return;
        if (view.getVisibility() != View.VISIBLE) { hide(); return; } // the page came first: not needed
        forWeb = null;
        if (gridMode) fade(token);
        else waitForPhoto(w, token, 0);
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
