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
            {R.string.p_settings, R.drawable.ic_p_settings, "#settings"},
            {R.string.p_app_settings, R.drawable.ic_p_tune, null},
            {R.string.theme_control, R.drawable.ic_theme, "#theme"},
            {R.string.p_cookies, R.drawable.ic_p_cookie, "/cookie-policy"},
            {R.string.p_about, R.drawable.ic_p_info, "/about"},
            {R.string.p_legal, R.drawable.ic_p_legal, "/impressum"},
            {R.string.p_platform, R.drawable.ic_p_platform, "/our-platform"},
    };

    /** Markets whose site has a legal information page (Impressum), as the app's "Legal information". */
    static final java.util.Set<String> LEGAL = new java.util.HashSet<String>(java.util.Arrays.asList("de", "at"));

    /** Values shown on rows, read from the site's account menu: path → value or badge view. */
    final java.util.HashMap<String, TextView> values = new java.util.HashMap<String, TextView>();
    final java.util.HashMap<String, TextView> badges = new java.util.HashMap<String, TextView>();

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
    final java.util.ArrayList<TextView> primaryLabels = new java.util.ArrayList<TextView>();
    final java.util.ArrayList<TextView> mutedLabels = new java.util.ArrayList<TextView>();
    final java.util.ArrayList<TextView> badgeLabels = new java.util.ArrayList<TextView>();
    final java.util.ArrayList<ImageView> primaryIcons = new java.util.ArrayList<ImageView>();
    final java.util.ArrayList<ImageView> mutedIcons = new java.util.ArrayList<ImageView>();
    final java.util.ArrayList<View> gaps = new java.util.ArrayList<View>();
    final java.util.ArrayList<View> dividers = new java.util.ArrayList<View>();
    final java.util.ArrayList<GradientDrawable> badgesBackgrounds = new java.util.ArrayList<GradientDrawable>();
    GradientDrawable cardBackground, avatarBackground;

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
        Ui.font(title, Ui.MEDIUM);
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
        cardBackground = stroke;
        card.setBackground(cardBackground);
        avatar = new ImageView(a);
        avatar.setImageResource(R.drawable.ic_profile_on);
        avatar.setImageTintList(ColorStateList.valueOf(muted));
        mutedIcons.add(avatar);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(a.getColor(R.color.gap));
        avatarBackground = circle;
        avatar.setBackground(avatarBackground);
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
        Ui.font(name, Ui.MEDIUM);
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
                gaps.add(gap);
                col.addView(gap, new LinearLayout.LayoutParams(-1, a.dp(16)));
                first = true;
                continue;
            }
            if ("/impressum".equals(r[2]) && !LEGAL.contains(a.market)) continue;
            if (!first) {
                View line = new View(a);
                line.setBackgroundColor(a.getColor(R.color.divider));
                dividers.add(line);
                col.addView(line, new LinearLayout.LayoutParams(-1, 1));
            }
            first = false;
            col.addView(row((Integer) r[0], (Integer) r[1], (String) r[2]));
        }
        LinearLayout foot = new LinearLayout(a);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setBackgroundColor(a.getColor(R.color.gap));
        gaps.add(foot);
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
        Ui.apply(view);
        applyTheme();
    }

    TextView label(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        if (color == text) primaryLabels.add(t);
        else if (color == muted) mutedLabels.add(t);
        else badgeLabels.add(t);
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
            primaryIcons.add(i);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(a.dp(24), a.dp(24));
            il.rightMargin = a.dp(8);
            r.addView(i, il);
        }
        TextView t = label(a.getString(labelRes), iconRes == 0 ? 15 : 16, text);
        Ui.font(t, Ui.MEDIUM);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (path != null && !"#theme".equals(path)) {
            // a value on the right ("€0.00") or a badge ("Action needed"), as the site's account menu shows them
            TextView v = label("", 14, muted);
            Ui.font(v, Ui.REGULAR);
            v.setVisibility(View.GONE);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.leftMargin = a.dp(12);
            vl.rightMargin = a.dp(4);
            r.addView(v, vl);
            values.put(path, v);
            TextView b = label("", 12, a.getColor(R.color.page_bg));
            Ui.font(b, Ui.MEDIUM);
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(a.dp(12));
            pill.setColor(a.accent);
            badgesBackgrounds.add(pill);
            b.setBackground(pill);
            b.setPadding(a.dp(8), a.dp(2), a.dp(8), a.dp(3));
            b.setVisibility(View.GONE);
            r.addView(b, new LinearLayout.LayoutParams(-2, -2) {{ leftMargin = a.dp(12); rightMargin = a.dp(4); }});
            badges.put(path, b);
        }
        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.ic_p_chevron);
        chev.setImageTintList(ColorStateList.valueOf(muted));
        mutedIcons.add(chev);
        r.addView(chev, new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (path == null) a.showSettings();
                else if (path.equals("#theme")) a.showThemeMenu();
                else if (path.equals("#settings")) a.showVintedSettings();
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

    void applyTheme() {
        boolean oled = a.prefs.getBoolean(MainActivity.OLED_BLACK, false);
        int page = oled ? android.graphics.Color.BLACK : a.getColor(R.color.page_bg);
        int gap = oled ? android.graphics.Color.rgb(16, 16, 16) : a.getColor(R.color.gap);
        int divider = oled ? android.graphics.Color.rgb(35, 35, 35) : a.getColor(R.color.divider);
        int primary = oled ? android.graphics.Color.rgb(245, 245, 245) : a.getColor(R.color.text);
        int secondary = oled ? android.graphics.Color.rgb(160, 160, 160) : a.getColor(R.color.nav_inactive);
        view.setBackgroundColor(page);
        cardBackground.setColor(page);
        cardBackground.setStroke(a.dp(1), divider);
        avatarBackground.setColor(gap);
        for (TextView label : primaryLabels) label.setTextColor(primary);
        for (TextView label : mutedLabels) label.setTextColor(secondary);
        for (TextView label : badgeLabels) label.setTextColor(android.graphics.Color.WHITE);
        for (ImageView icon : primaryIcons) icon.setImageTintList(ColorStateList.valueOf(primary));
        for (ImageView icon : mutedIcons) icon.setImageTintList(ColorStateList.valueOf(secondary));
        for (View gapView : gaps) gapView.setBackgroundColor(gap);
        for (View dividerView : dividers) dividerView.setBackgroundColor(divider);
        for (GradientDrawable badge : badgesBackgrounds) badge.setColor(a.themeAccentColor());
    }

    @Override public boolean back() { return false; }

    @Override public void show() {
        view.scrollTo(0, 0);
        view.setVisibility(View.VISIBLE);
        showUser();
        refreshUser();
        readMenu();
    }

    /** The site's account menu, opened and closed again on a hidden page, keeps what it showed in window.__boltvMenu. */
    static final String MENU_JS = "(function(){var m=document.querySelector('[data-testid=user-menu-button]');if(!m)return 0;"
            + "var before=new Set([].slice.call(document.querySelectorAll('a')));m.click();setTimeout(function(){var o={};"
            + "[].forEach.call(document.querySelectorAll('a[href]'),function(l){if(before.has(l))return;var t=[];"
            + "var w=document.createTreeWalker(l,NodeFilter.SHOW_TEXT),n;while((n=w.nextNode())){var x=n.nodeValue.trim();if(x)t.push(x)}"
            + "var p=l.getAttribute('href').replace(/^https?:\\/\\/[^/]+/,'').replace(/\\?.*/,'');o[p]=t.slice(1)});"
            + "o.__lang=document.documentElement.lang;window.__boltvMenu=o;if(document.querySelector('a[href=\"/my_orders\"]'))m.click()},700);return 1})()";

    /** Balance and the Settings badge, as the site's account menu shows them (cached for the next start). */
    void readMenu() {
        final String m = a.market;
        showMenu(prefs().getString("menu_" + m, null));
        final android.webkit.WebView w = a.anyVintedWeb();
        if (w == null || prefs().getString("user_login_" + m, "").length() == 0) return;
        w.evaluateJavascript("window.__boltvMenu=null;" + MENU_JS, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String started) {
                if ("1".equals(started)) pollMenu(w, m, 0);
            }
        });
    }

    /** The hidden page runs its timers slowly: asks for the menu's texts until they are there. */
    void pollMenu(final android.webkit.WebView w, final String m, final int n) {
        a.ui.postDelayed(new Runnable() {
            @Override public void run() {
                w.evaluateJavascript("JSON.stringify(window.__boltvMenu||null)", new android.webkit.ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        String json = null;
                        try { json = (String) new org.json.JSONTokener(v).nextValue(); } catch (Exception ignored) { }
                        if (!m.equals(a.market)) return;
                        if (json == null || json.equals("null")) {
                            if (n < 10) pollMenu(w, m, n + 1);
                            return;
                        }
                        prefs().edit().putString("menu_" + m, json).apply();
                        showMenu(json);
                    }
                });
            }
        }, 400);
    }

    void showMenu(String json) {
        JSONObject o = null;
        try { if (json != null) o = new JSONObject(json); } catch (Exception ignored) { }
        // Balance: its amount on the right. Settings: the badge ("Action needed")
        setText(values.get("/wallet/balance"), first(o, "/wallet/balance"));
        setText(badges.get("/settings/profile"), first(o, "/settings/profile"));
        setText(badges.get("#settings"), first(o, "/settings/profile"));
    }

    static String first(JSONObject o, String path) {
        JSONArray t = o == null ? null : o.optJSONArray(path);
        return t == null || t.length() == 0 ? null : t.optString(0, null);
    }

    static void setText(TextView t, String s) {
        if (t == null) return;
        t.setText(s == null ? "" : s);
        t.setVisibility(s == null || s.length() == 0 ? View.GONE : View.VISIBLE);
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
     * Reads the signed-in user (id, name, photo) from a Vinted page the app already shows: the page
     * carries it in its own data. No request is made for it (the old users/current API is refused).
     */
    static final String USER_JS = "(function(){var h=document.documentElement.innerHTML;"
            + "var u=/initialUserState\\\\?\"?:\\{\\\\?\"user\\\\?\"?:\\{([\\s\\S]{0,4000}?)\\}/.exec(h);"
            + "if(!u)return /initialUserState\\\\?\"?:\\{\\\\?\"user\\\\?\"?:null/.test(h)?'out':null;var b=u[1];"
            + "var id=/\\\\?\"id\\\\?\":(\\d+)/.exec(b),lo=/\\\\?\"login\\\\?\":\\\\?\"([^\"\\\\]+)/.exec(b);"
            + "var img=document.querySelector('[data-testid=user-menu-button] img');"
            + "return JSON.stringify({id:id&&id[1],login:lo&&lo[1],photo:img&&!/empty-state|\\.svg/.test(img.src)?img.src:null})})()";

    void refreshUser() {
        refreshUser(a.anyVintedWeb(), false);
    }

    /**
     * Reads the user from page w. With watch (a page that just loaded), a change against the cached
     * user (signed in or out on that page) makes the other open pages reload, since they still show
     * the old state, and the Profile page shows the new user.
     */
    void refreshUser(final android.webkit.WebView w, final boolean watch) {
        final String m = a.market;
        if (w == null) return;
        w.evaluateJavascript(USER_JS, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                String cached = prefs().getString("user_login_" + m, "");
                if ("\"out\"".equals(v)) { // signed out: forget the cached user
                    prefs().edit().remove("user_login_" + m).remove("user_path_" + m).apply();
                    showUser();
                    if (watch && cached.length() > 0) a.reloadOthers(w);
                    return;
                }
                JSONObject u = null;
                try { u = new JSONObject(new org.json.JSONTokener(v).nextValue().toString()); } catch (Exception ignored) { }
                if (u == null || u.optString("id", "").length() == 0 || u.isNull("id")) return;
                final String login = u.optString("login", ""), path = "/member/" + u.optString("id");
                if (watch && !login.equals(cached)) a.reloadOthers(w);
                prefs().edit().putString("user_login_" + m, login).putString("user_path_" + m, path)
                        .putString("profile_" + m, path).apply();
                showUser();
                final String photo = u.isNull("photo") ? null : u.optString("photo", null);
                if (photo == null || !photo.startsWith("https://")) return;
                new Thread(new Runnable() {
                    @Override public void run() {
                        Bitmap bmp = null;
                        try {
                            InputStream in = new URL(photo).openStream();
                            bmp = BitmapFactory.decodeStream(in);
                            in.close();
                        } catch (Exception ignored) { }
                        final Bitmap b = bmp;
                        if (b != null) a.ui.post(new Runnable() {
                            @Override public void run() {
                                avatar.setImageTintList(null);
                                avatar.setPadding(0, 0, 0, 0);
                                avatar.setImageBitmap(b);
                            }
                        });
                    }
                }).start();
            }
        });
    }
}
