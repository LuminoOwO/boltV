// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;

/**
 * The Profile tab: a native menu like the official app's (the website has no such page).
 * Rows open the matching web pages; "boltV settings" opens the app's own settings.
 */
final class ProfilePanel implements Panel {

    /** One menu row: label, icon (0 = none), web path (null = app settings). A null label starts a new section. */
    static final Object[][] ROWS = {
            {R.string.p_favourites, R.drawable.ic_p_heart, "/member/items/favourite_list"},
            {null},
            {R.string.p_balance, R.drawable.ic_p_wallet, "/wallet/balance"},
            {R.string.p_orders, R.drawable.ic_p_orders, "/my_orders"},
            {null},
            {R.string.p_personal, R.drawable.ic_p_sliders, "/member/personalization/sizes"},
            {R.string.p_bundles, R.drawable.ic_p_tag, "/settings/bundle_discount"},
            {R.string.p_holiday, R.drawable.ic_p_holiday, "/settings/account"},
            {null},
            {R.string.p_guide, R.drawable.ic_p_guide, "/how_it_works"},
            {R.string.p_help, R.drawable.ic_p_help, "/help"},
            {null},
            {R.string.p_settings, R.drawable.ic_p_settings, "/settings/profile"},
            {R.string.p_app_settings, R.drawable.ic_p_tune, null},
            {R.string.p_cookies, R.drawable.ic_p_cookie, "/cookie-policy"},
            {R.string.p_about, R.drawable.ic_p_info, "/about"},
            {R.string.p_platform, R.drawable.ic_p_platform, "/our-platform"},
    };

    /** The small links under the menu. */
    static final Object[][] FOOTER = {
            {R.string.p_privacy, "/privacy"},
            {R.string.p_terms, "/terms_and_conditions"},
            {R.string.p_pro_terms, "/pro-terms-and-conditions"},
    };

    final MainActivity a;
    final ScrollView view;
    final TextView name, sub;
    final ImageView avatar;
    final int text, muted;

    ProfilePanel(MainActivity act) {
        a = act;
        text = a.getColor(R.color.text);
        muted = a.getColor(R.color.nav_inactive);
        view = new ScrollView(a);
        view.setBackgroundColor(a.getColor(R.color.page_bg));
        view.setVisibility(View.GONE);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        view.addView(col);

        TextView title = label(a.getString(R.string.tab_profile), 18, text);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(8));
        col.addView(title);

        // User card
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        GradientDrawable stroke = new GradientDrawable();
        stroke.setCornerRadius(a.dp(8));
        stroke.setStroke(a.dp(1), a.getColor(R.color.divider));
        card.setBackground(stroke);
        avatar = new ImageView(a);
        avatar.setImageResource(R.drawable.ic_profile_on);
        avatar.setImageTintList(ColorStateList.valueOf(muted));
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(a.getColor(R.color.gap));
        avatar.setBackground(circle);
        avatar.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
        avatar.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        avatar.setClipToOutline(true);
        card.addView(avatar, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(a.dp(16), 0, 0, 0);
        name = label("", 16, text);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        sub = label("", 14, muted);
        names.addView(name);
        names.addView(sub);
        card.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String path = prefs().getString("user_path_" + a.market, "");
                a.openFromPanel(path.length() > 0 ? path : "/member/register/select_type");
            }
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.setMargins(a.dp(16), a.dp(8), a.dp(16), a.dp(16));
        col.addView(card, cl);

        boolean first = true;
        for (final Object[] r : ROWS) {
            if (r[0] == null) {
                View gap = new View(a);
                gap.setBackgroundColor(a.getColor(R.color.gap));
                col.addView(gap, new LinearLayout.LayoutParams(-1, a.dp(16)));
                first = true;
                continue;
            }
            if (!first) {
                View line = new View(a);
                line.setBackgroundColor(a.getColor(R.color.divider));
                col.addView(line, new LinearLayout.LayoutParams(-1, 1));
            }
            first = false;
            col.addView(row((Integer) r[0], (Integer) r[1], (String) r[2]));
        }
        LinearLayout foot = new LinearLayout(a);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setBackgroundColor(a.getColor(R.color.gap));
        foot.setPadding(0, a.dp(12), 0, a.dp(24));
        for (final Object[] f : FOOTER) {
            TextView l = label(a.getString((Integer) f[0]), 13, muted);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, a.dp(3), 0, a.dp(3));
            l.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { a.openFromPanel((String) f[1]); }
            });
            foot.addView(l, new LinearLayout.LayoutParams(-1, -2));
        }
        col.addView(foot, new LinearLayout.LayoutParams(-1, 0, 1f));
        view.setFillViewport(true);
        showUser();
    }

    TextView label(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        return t;
    }

    View row(int labelRes, int iconRes, final String path) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(16), 0, a.dp(12), 0);
        TypedValue ripple = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        r.setBackgroundResource(ripple.resourceId);
        if (iconRes != 0) {
            ImageView i = new ImageView(a);
            i.setImageResource(iconRes);
            i.setImageTintList(ColorStateList.valueOf(text));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(a.dp(24), a.dp(24));
            il.rightMargin = a.dp(8);
            r.addView(i, il);
        }
        TextView t = label(a.getString(labelRes), iconRes == 0 ? 15 : 16, text);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.ic_p_chevron);
        chev.setImageTintList(ColorStateList.valueOf(muted));
        r.addView(chev, new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (path == null) a.showSettings();
                else a.openFromPanel(path);
            }
        });
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, a.dp(iconRes == 0 ? 48 : 56)));
        return r;
    }

    SharedPreferences prefs() {
        return a.prefs;
    }

    @Override public View view() { return view; }

    @Override public boolean back() { return false; }

    @Override public void show() {
        view.scrollTo(0, 0);
        view.setVisibility(View.VISIBLE);
        showUser();
        refreshUser();
    }

    @Override public void hide() {
        view.setVisibility(View.GONE);
    }

    @Override public boolean visible() {
        return view.getVisibility() == View.VISIBLE;
    }

    /** Shows the cached user (or the signed-out state). */
    void showUser() {
        String login = prefs().getString("user_login_" + a.market, "");
        name.setText(login.length() > 0 ? login : a.getString(R.string.p_sign_in));
        sub.setText(login.length() > 0 ? a.getString(R.string.p_listings) : a.getString(R.string.p_sign_in_sub));
    }

    /**
     * Reloads the signed-in user (name, profile path, photo) from the site's own API, requested by
     * the page itself (like the site's own request).
     */
    void refreshUser() {
        final String m = a.market;
        final android.content.Context app = a.getApplicationContext();
        android.webkit.WebView w = a.anyVintedWeb();
        if (w == null) return; // asked from the site's own page
        final WebFetch f = WebFetch.on(w, Notifier.headers(app, m));
        new Thread(new Runnable() {
            @Override public void run() {
                String js = f.get("https://www.vinted." + m + "/api/v2/users/current");
                String login = "", path = "", photo = null;
                try {
                    JSONObject u = js == null ? null : new JSONObject(js).optJSONObject("user");
                    if (u != null) {
                        login = u.optString("login");
                        path = u.optString("path");
                        JSONObject p = u.optJSONObject("photo");
                        if (p != null) {
                            photo = p.optString("url", null);
                            JSONArray th = p.optJSONArray("thumbnails");
                            for (int i = 0; th != null && i < th.length(); i++) {
                                JSONObject t = th.getJSONObject(i);
                                if ("thumb100".equals(t.optString("type"))) photo = t.optString("url", photo);
                            }
                        }
                    }
                } catch (Exception ignored) { }
                if (js != null) {
                    prefs().edit().putString("user_login_" + m, login).putString("user_path_" + m, path).apply();
                    if (path.length() > 0) prefs().edit().putString("profile_" + m, path).apply();
                }
                Bitmap bmp = null;
                if (photo != null && photo.startsWith("https://")) {
                    try {
                        InputStream in = new URL(photo).openStream();
                        bmp = BitmapFactory.decodeStream(in);
                        in.close();
                    } catch (Exception ignored) { }
                }
                final Bitmap b = bmp;
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        showUser();
                        if (b != null) {
                            avatar.setImageTintList(null);
                            avatar.setPadding(0, 0, 0, 0);
                            avatar.setImageBitmap(b);
                        }
                    }
                });
            }
        }).start();
    }
}
