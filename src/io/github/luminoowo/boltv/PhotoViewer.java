// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen photo viewer for item photos, like the official app's: black, a "Close" pill at the
 * top, photos side by side (swipe), pinch or double-tap to zoom, swipe down to close.
 */
final class PhotoViewer {
    final MainActivity a;
    final FrameLayout view;
    final Pager pager;
    final TextView close, counter;
    final android.widget.ImageView save;
    /** The page the photos are from (names the saved files), and the save mod's settings while it is on. */
    String page;
    org.json.JSONObject saveSettings;
    boolean saving;
    final ProgressBar spinner;
    final ExecutorService pool = Executors.newFixedThreadPool(2);
    List<String> urls = new ArrayList<String>();
    Bitmap[] bitmaps = new Bitmap[0];
    /** Smaller versions shown until a photo's own has loaded (the card's photo, from the cover). */
    Bitmap[] lows = new Bitmap[0];
    /** Opened from the cover before the page was there: its photos replace the card's (more()). */
    boolean fromCover;
    int generation;
    int savedStatus, savedNav;

    PhotoViewer(MainActivity act) {
        a = act;
        view = new FrameLayout(a);
        view.setBackgroundColor(Color.BLACK);
        view.setVisibility(View.GONE);
        view.setClickable(true);
        pager = new Pager(a);
        view.addView(pager, new FrameLayout.LayoutParams(-1, -1));

        spinner = new ProgressBar(a);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0x99FFFFFF));
        view.addView(spinner, new FrameLayout.LayoutParams(a.dp(36), a.dp(36), Gravity.CENTER));

        close = new TextView(a);
        close.setText(R.string.close_viewer);
        close.setTextColor(Color.WHITE);
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        close.setGravity(Gravity.CENTER);
        close.setPadding(a.dp(14), 0, a.dp(14), 0);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0x33000000);
        pill.setStroke(a.dp(1), Color.WHITE);
        pill.setCornerRadius(a.dp(4));
        close.setBackground(pill);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, a.dp(32), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cl.topMargin = a.dp(12);
        view.addView(close, cl);

        save = new android.widget.ImageView(a);
        save.setImageResource(R.drawable.ic_v_save);
        save.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        save.setContentDescription(a.getString(R.string.save_photo));
        GradientDrawable round = new GradientDrawable();
        round.setColor(0x33000000);
        round.setShape(GradientDrawable.OVAL);
        save.setBackground(round);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveMenu(); }
        });
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(a.dp(40), a.dp(40), Gravity.TOP | Gravity.END);
        sl.topMargin = a.dp(8);
        sl.rightMargin = a.dp(10);
        view.addView(save, sl);

        counter = new TextView(a);
        counter.setTextColor(0xCCFFFFFF);
        counter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        nl.bottomMargin = a.dp(24);
        view.addView(counter, nl);
    }

    View view() { return view; }

    boolean visible() { return view.getVisibility() == View.VISIBLE; }

    /** json: an array of photo URLs (images*.vinted.net only); index: the one tapped. */
    void show(String json, int index) {
        List<String> list = new ArrayList<String>();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length() && list.size() < 40; i++) {
                String u = arr.optString(i);
                if (ImageCache.isPhoto(android.net.Uri.parse(u)) && !list.contains(u)) list.add(u);
            }
        } catch (Exception e) {
            return;
        }
        if (list.isEmpty()) return;
        saveSettings = PhotoSave.settings(a);
        save.setVisibility(saveSettings != null ? View.VISIBLE : View.GONE);
        generation++;
        urls = list;
        bitmaps = new Bitmap[list.size()];
        lows = new Bitmap[0];
        fromCover = false;
        pager.reset(Math.max(0, Math.min(index, list.size() - 1)));
        view.setAlpha(0f);
        view.setTranslationY(0);
        view.setVisibility(View.VISIBLE);
        view.animate().alpha(1f).setDuration(150).start();
        Window w = a.getWindow();
        savedStatus = w.getStatusBarColor();
        savedNav = w.getNavigationBarColor();
        w.setStatusBarColor(Color.BLACK);
        w.setNavigationBarColor(Color.BLACK);
        w.getDecorView().setSystemUiVisibility(0); // light icons on black
        update();
        load(pager.index);
    }

    /** The cover's photo tapped while the page loads: it full screen at once, the card's copy until more(). */
    void showCover(String url, Bitmap low) {
        show(new JSONArray().put(url).toString(), 0);
        if (!visible() || !urls.contains(url)) return;
        fromCover = true;
        lows = new Bitmap[]{low};
        update();
        pager.invalidate();
    }

    /**
     * The page is there: its photos (full size, all of them) replace the cover's one. The first stays
     * on screen as it was until its full-size copy has loaded; the others can be swiped to.
     */
    void more(String json, String from) {
        if (!visible() || !fromCover) return;
        List<String> list = new ArrayList<String>();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length() && list.size() < 40; i++) {
                String u = arr.optString(i);
                if (ImageCache.isPhoto(android.net.Uri.parse(u)) && !list.contains(u)) list.add(u);
            }
        } catch (Exception e) {
            return;
        }
        if (list.isEmpty()) return;
        fromCover = false;
        Bitmap low = bitmaps.length > 0 && bitmaps[0] != null ? bitmaps[0] : (lows.length > 0 ? lows[0] : null);
        generation++;
        page = from;
        urls = list;
        bitmaps = new Bitmap[list.size()];
        lows = new Bitmap[]{low};
        if (pager.index != 0) pager.reset(0);
        update();
        pager.invalidate();
    }

    Bitmap at(int i) {
        if (i < 0) return null;
        if (i < bitmaps.length && bitmaps[i] != null) return bitmaps[i];
        return i < lows.length ? lows[i] : null;
    }

    void close() {
        if (!visible()) return;
        generation++;
        view.animate().alpha(0f).setDuration(150).withEndAction(new Runnable() {
            @Override public void run() {
                view.setVisibility(View.GONE);
                view.setTranslationY(0);
                bitmaps = new Bitmap[0];
                lows = new Bitmap[0];
                pager.invalidate();
            }
        }).start();
        Window w = a.getWindow();
        w.setStatusBarColor(savedStatus);
        w.setNavigationBarColor(savedNav);
        a.applySystemBars();
    }

    /** The save button: this photo, or all of them (asked when there are several). */
    void saveMenu() {
        if (saveSettings == null || saving) return;
        final int cur = pager.index, n = urls.size();
        if (n <= 1) { saveRange(0, n); return; }
        new android.app.AlertDialog.Builder(a)
                .setItems(new CharSequence[]{a.getString(R.string.save_this), a.getString(R.string.save_all, n)},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                if (w == 0) saveRange(cur, cur + 1); else saveRange(0, n);
                            }
                        })
                .show();
    }

    void saveRange(final int from, final int to) {
        saving = true;
        final List<String> list = new ArrayList<String>(urls);
        final org.json.JSONObject set = saveSettings;
        final String from_page = page;
        if (to - from > 1) android.widget.Toast.makeText(a, R.string.saving, android.widget.Toast.LENGTH_SHORT).show();
        pool.execute(new Runnable() {
            @Override public void run() {
                PhotoSave.save(a, set, list, from, to, from_page, new PhotoSave.Done() {
                    @Override public void done(final int saved, final String where, final boolean fellBack) {
                        a.ui.post(new Runnable() {
                            @Override public void run() {
                                saving = false;
                                String msg = saved == 0 ? a.getString(R.string.save_failed)
                                        : a.getResources().getQuantityString(R.plurals.saved, saved, saved, where);
                                if (fellBack && saved > 0) msg += "\n" + a.getString(R.string.save_folder_gone);
                                android.widget.Toast.makeText(a, msg, android.widget.Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                });
            }
        });
    }

    void update() {
        counter.setText(urls.size() > 1 ? (pager.index + 1) + " / " + urls.size() : "");
        spinner.setVisibility(bitmaps.length > 0 && at(pager.index) == null ? View.VISIBLE : View.GONE);
        for (int i = pager.index - 1; i <= pager.index + 1; i++) load(i);
    }

    void load(final int i) {
        if (i < 0 || i >= bitmaps.length || bitmaps[i] != null) return;
        final int gen = generation;
        final String url = urls.get(i);
        final int max = Math.max(view.getWidth(), view.getHeight()) > 0 ? Math.max(view.getWidth(), view.getHeight()) : 2400;
        pool.execute(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    ImageCache.Result r = a.images.open(url, null);
                    if (r != null) b = decode(r.in, max);
                } catch (Exception ignored) { }
                final Bitmap bmp = b;
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        if (gen != generation || bmp == null || i >= bitmaps.length) return;
                        bitmaps[i] = bmp;
                        if (i == pager.index) spinner.setVisibility(View.GONE);
                        pager.invalidate();
                    }
                });
            }
        });
    }

    static Bitmap decode(InputStream in, int max) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        byte[] data = out.toByteArray();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    /** Draws the photos itself: page offset while swiping, zoom and pan of the current one. */
    final class Pager extends View {
        int index;
        float offset;      // horizontal swipe offset in px (negative: towards the next photo)
        float dismiss;     // vertical swipe-down offset in px
        float scale = 1f, tx, ty;
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Matrix m = new Matrix();
        final ScaleGestureDetector scaler;
        final GestureDetector gestures;
        boolean dragging, vertical, decided;
        ValueAnimator anim;

        Pager(Context c) {
            super(c);
            scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    zoomBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                    return true;
                }
            });
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }

                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (scale > 1.05f) animateZoom(1f, getWidth() / 2f, getHeight() / 2f);
                    else animateZoom(2.5f, e.getX(), e.getY());
                    return true;
                }

                @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                    if (scaler.isInProgress() || e2.getPointerCount() > 1) return true;
                    if (scale > 1.01f) {
                        tx -= dx;
                        ty -= dy;
                        clampPan();
                        invalidate();
                        return true;
                    }
                    if (!decided) {
                        decided = true;
                        vertical = Math.abs(dy) > Math.abs(dx) && dy < 0;
                    }
                    dragging = true;
                    if (vertical) {
                        dismiss = Math.max(0, dismiss - dy);
                        view.setTranslationY(dismiss);
                        view.getBackground().setAlpha((int) (255 * Math.max(0.2f, 1f - dismiss / (getHeight() * 0.6f))));
                    } else {
                        offset -= dx;
                        if ((index == 0 && offset > 0) || (index == urls.size() - 1 && offset < 0)) offset -= -dx * 0.6f; // resist at the ends
                        invalidate();
                    }
                    return true;
                }

                @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                    if (scale > 1.01f || !dragging) return false;
                    if (vertical) {
                        if (vy > 1500) { close(); return true; }
                        return false;
                    }
                    if (vx < -1200 && index < urls.size() - 1) { settle(-getWidth(), 1); return true; }
                    if (vx > 1200 && index > 0) { settle(getWidth(), -1); return true; }
                    return false;
                }
            });
            gestures.setIsLongpressEnabled(false);
        }

        void reset(int i) {
            if (anim != null) anim.cancel();
            index = i;
            offset = 0;
            dismiss = 0;
            scale = 1f;
            tx = ty = 0;
            view.getBackground().setAlpha(255);
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (anim != null) anim.cancel();
                decided = false;
                dragging = false;
            }
            scaler.onTouchEvent(e);
            boolean flung = false;
            if (!scaler.isInProgress()) flung = gestures.onTouchEvent(e);
            int act = e.getActionMasked();
            if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) && dragging && !flung) {
                dragging = false;
                if (vertical) {
                    if (dismiss > getHeight() * 0.2f) close();
                    else springBack();
                } else if (offset < -getWidth() / 3f && index < urls.size() - 1) settle(-getWidth(), 1);
                else if (offset > getWidth() / 3f && index > 0) settle(getWidth(), -1);
                else settle(0, 0);
            }
            if (act == MotionEvent.ACTION_UP && scale < 1f) animateZoom(1f, getWidth() / 2f, getHeight() / 2f);
            return true;
        }

        void springBack() {
            final float from = dismiss;
            ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
            va.setDuration(180);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator v) {
                    dismiss = from * (float) v.getAnimatedValue();
                    view.setTranslationY(dismiss);
                    view.getBackground().setAlpha((int) (255 * Math.max(0.2f, 1f - dismiss / (getHeight() * 0.6f))));
                }
            });
            anim = va;
            va.start();
        }

        /** Animates the swipe offset to target, then moves the index by step. */
        void settle(final float target, final int step) {
            final float from = offset;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(220);
            va.setInterpolator(new DecelerateInterpolator());
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator v) {
                    offset = from + (target - from) * (float) v.getAnimatedValue();
                    invalidate();
                }
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationCancel(android.animation.Animator x) { cancelled = true; }
                @Override public void onAnimationEnd(android.animation.Animator x) {
                    if (cancelled) return;
                    index += step;
                    offset = 0;
                    invalidate();
                    update();
                }
            });
            anim = va;
            va.start();
        }

        void zoomBy(float f, float fx, float fy) {
            float ns = Math.max(0.8f, Math.min(5f, scale * f));
            f = ns / scale;
            // keep the focus point under the fingers (coordinates relative to the centre)
            float cx = fx - getWidth() / 2f, cy = fy - getHeight() / 2f;
            tx = cx - (cx - tx) * f;
            ty = cy - (cy - ty) * f;
            scale = ns;
            clampPan();
            invalidate();
        }

        void animateZoom(final float target, final float fx, final float fy) {
            final float from = scale;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(200);
            va.setInterpolator(new DecelerateInterpolator());
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                float last = from;
                @Override public void onAnimationUpdate(ValueAnimator v) {
                    float s = from + (target - from) * (float) v.getAnimatedValue();
                    zoomBy(s / last, fx, fy);
                    last = s;
                    if (target == 1f && (float) v.getAnimatedValue() >= 1f) { tx = ty = 0; scale = 1f; invalidate(); }
                }
            });
            anim = va;
            va.start();
        }

        /** The photo's size on screen at scale 1 (fitted). */
        RectF fit(Bitmap b) {
            float s = Math.min(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight());
            float w = b.getWidth() * s, h = b.getHeight() * s;
            return new RectF((getWidth() - w) / 2f, (getHeight() - h) / 2f, (getWidth() + w) / 2f, (getHeight() + h) / 2f);
        }

        void clampPan() {
            Bitmap b = at(index);
            if (b == null) { tx = ty = 0; return; }
            RectF r = fit(b);
            float mx = Math.max(0, (r.width() * scale - getWidth()) / 2f);
            float my = Math.max(0, (r.height() * scale - getHeight()) / 2f);
            tx = Math.max(-mx, Math.min(mx, tx));
            ty = Math.max(-my, Math.min(my, ty));
        }

        @Override protected void onDraw(Canvas c) {
            for (int k = -1; k <= 1; k++) {
                int i = index + k;
                Bitmap b = i < bitmaps.length ? at(i) : null;
                if (b == null) continue;
                RectF r = fit(b);
                m.reset();
                m.postScale(r.width() / b.getWidth(), r.height() / b.getHeight());
                m.postTranslate(r.left, r.top);
                if (k == 0) {
                    m.postScale(scale, scale, getWidth() / 2f, getHeight() / 2f);
                    m.postTranslate(tx, ty);
                }
                m.postTranslate(offset + k * getWidth(), 0);
                c.drawBitmap(b, m, paint);
            }
        }
    }
}
