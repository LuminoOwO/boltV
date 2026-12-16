// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

/**
 * The look of the official app's native screens, shared by boltV's own pages: its font (Inter,
 * bundled from the Inter project under the SIL Open Font License, assets/fonts) and its toggle and
 * radio button, drawn here so they match it instead of Android's.
 */
final class Ui {
    private Ui() { }

    /** The weights the official app uses: body text, medium (titles, row labels) and semibold. */
    static final int REGULAR = 375, MEDIUM = 500, SEMIBOLD = 580;

    private static final android.util.SparseArray<Typeface> FONTS = new android.util.SparseArray<Typeface>();

    static Typeface font(Context c, int weight) {
        Typeface t = FONTS.get(weight);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/inter.ttf")
                    .setFontVariationSettings("'wght' " + weight).setWeight(weight).build();
        } catch (Exception e) {
            t = null;
        }
        if (t == null) t = Typeface.create(weight >= MEDIUM ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        FONTS.put(weight, t);
        return t;
    }

    /** Sets the font on t (weight as above). */
    static TextView font(TextView t, int weight) {
        t.setTypeface(font(t.getContext(), weight));
        return t;
    }

    /**
     * Inter on every text in a view tree that has no Inter yet: medium where the text was set
     * medium or bold, else regular. Call after building a screen.
     */
    static void apply(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Typeface cur = t.getTypeface();
            if (cur != null && FONTS.indexOfValue(cur) >= 0) return;
            boolean strong = cur != null && (cur.isBold() || cur.getWeight() >= 500
                    || cur.equals(Typeface.create("sans-serif-medium", Typeface.NORMAL)));
            t.setTypeface(font(t.getContext(), strong ? MEDIUM : REGULAR));
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /** The app's toggle: a pill in the accent (on) or grey (off) with a round hole for the thumb. */
    static final class Toggle extends View {
        boolean checked;
        float pos; // 0 = off (thumb left), 1 = on
        int onColor, offColor, holeColor;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        ValueAnimator anim;

        Toggle(Context c, int on, int off, int hole) {
            super(c);
            onColor = on; offColor = off; holeColor = hole;
            setClickable(false);
            setFocusable(false);
        }

        boolean isChecked() { return checked; }

        void setChecked(boolean on) {
            if (on == checked && anim == null) { pos = on ? 1 : 0; invalidate(); return; }
            checked = on;
            if (anim != null) anim.cancel();
            if (!isAttachedToWindow() || getWidth() == 0) { pos = on ? 1 : 0; invalidate(); return; }
            anim = ValueAnimator.ofFloat(pos, on ? 1 : 0);
            anim.setDuration(150);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) { pos = (float) a.getAnimatedValue(); invalidate(); }
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) { anim = null; }
            });
            anim.start();
        }

        @Override protected void onMeasure(int w, int h) {
            float d = getResources().getDisplayMetrics().density;
            setMeasuredDimension((int) (36 * d + 0.5f), (int) (24 * d + 0.5f));
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
            paint.setColor(blend(offColor, onColor, pos));
            r.set(0, 0, w, h);
            c.drawRoundRect(r, h / 2, h / 2, paint);
            float rad = h / 2 - 2 * d, cx = h / 2 + (w - h) * pos;
            paint.setColor(holeColor);
            c.drawCircle(cx, h / 2, rad, paint);
        }
    }

    /** The app's radio button: a grey ring, or a filled accent circle with a hole when chosen. */
    static final class Radio extends View {
        boolean checked;
        int onColor, offColor, holeColor;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Radio(Context c, int on, int off, int hole) {
            super(c);
            onColor = on; offColor = off; holeColor = hole;
        }

        void setChecked(boolean on) { checked = on; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            int s = (int) (24 * getResources().getDisplayMetrics().density + 0.5f);
            setMeasuredDimension(s, s);
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, s = getWidth() / 2f;
            if (checked) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(onColor);
                c.drawCircle(s, s, s, paint);
                paint.setColor(holeColor);
                c.drawCircle(s, s, 4 * d, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * d);
                paint.setColor(offColor);
                c.drawCircle(s, s, s - 0.6f * d, paint);
            }
        }
    }

    static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, aa = (a >>> 24);
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255, ba = (b >>> 24);
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
