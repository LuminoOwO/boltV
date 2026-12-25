// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import org.json.JSONObject;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    static final String TAG = "boltV";
    static final int REQ_FILE = 1;
    static final int REQ_MOD_ZIP = 7, REQ_MOD_DIR = 8, REQ_FOLDER = 9;
    static final int REQ_LOCATION = 2;
    static final int REQ_NOTIFY = 3;

    /** Vinted market domains (the part after "vinted."). Keep in sync with the manifest intent filter. */
    static final String[] MARKETS = {"at", "be", "bg", "co.uk", "com", "com.au", "cz", "de", "dk", "ee",
            "es", "fi", "fr", "gr", "hr", "hu", "ie", "it", "lt", "lu", "lv", "nl", "pl", "pt", "ro", "se", "si", "sk"};
    static final Set<String> VINTED_HOSTS = new HashSet<String>();
    static {
        for (String m : MARKETS) VINTED_HOSTS.add("vinted." + m);
    }

    /** Non-Vinted hosts that always stay in the app when external links are on (payments, sign-in checks). */
    static final String[] KEEP_IN_APP = {"adyen.com", "adyenpayments.com", "klarna.com", "klarnaservices.com",
            "paypal.com", "paypalobjects.com", "stripe.com", "stripe.network", "checkout.com", "vinted.com",
            "vinted.net", "captcha-delivery.com", "datadome.co", "google.com", "gstatic.com", "recaptcha.net"};

    static final int[] TAB_ICONS = {R.drawable.ic_home, R.drawable.ic_browse, R.drawable.ic_sell, R.drawable.ic_inbox, R.drawable.ic_profile};
    static final int[] TAB_ICONS_ON = {R.drawable.ic_home_on, R.drawable.ic_browse_on, R.drawable.ic_sell_on, R.drawable.ic_inbox_on, R.drawable.ic_profile_on};
    static final int[] TAB_LABELS = {R.string.tab_home, R.string.tab_browse, R.string.tab_sell, R.string.tab_inbox, R.string.tab_profile};
    /** Web page per tab; null = a native panel (Browse, Profile). */
    static final String[] TAB_PATHS = {"/", null, "/items/new", "/inbox", null};

    /** One page on a tab's stack. web is null while it is unloaded (memory cap or restored state). */
    static final class Layer {
        String url;
        WebView web;
        long shown;
        /** Opened from the Settings menu: Back shows the menu again. */
        boolean fromSettings;
        Layer(String url) { this.url = url; }
    }
    /** Live WebViews kept at most; older hidden pages are unloaded and reload when shown again. */
    static final int MAX_LIVE = 8;
    /** Per tab: the pages opened on it. Home, Sell and Inbox have their root page at index 0. */
    @SuppressWarnings("unchecked")
    final ArrayList<Layer>[] stacks = new ArrayList[5];
    int tab = 0;
    FrameLayout content;
    View navBar, navLine;
    /** The WebView on screen, or the last one shown (never null after onCreate). */
    WebView web;
    ProfilePanel profile;
    BrowsePanel browse;
    SettingsPanel settings;
    SearchPage search;
    /** Set before recreate() (colour change) so the settings page opens again. */
    boolean settingsReopen;
    Placeholder placeholder;
    final boolean[] panelShown = new boolean[5];
    ProgressBar progress;
    PhotoViewer viewer;
    ImageCache images;
    SiteFiles site;
    final ImageView[] tabIcons = new ImageView[5];
    final TextView[] tabTexts = new TextView[5];
    TextView inboxBadge;
    /** True while the activity is resumed: the background check then leaves the counts to the site. */
    static volatile boolean foreground;
    final Runnable readCounts = new Runnable() {
        @Override public void run() { readSiteCounts(); }
    };
    int accent, inactive;
    final Handler ui = new Handler(Looper.getMainLooper());

    SharedPreferences prefs;
    String market;
    boolean dark;
    String coreJs, coreCss, injectJs;
    final Set<String> blocked = new HashSet<String>();
    final Set<String> loggedBlocked = new HashSet<String>();

    ValueCallback<Uri[]> fileCallback;
    Uri cameraUri;
    GeolocationPermissions.Callback geoCallback;
    String geoOrigin;

    /** Cookie writes after a page load, one at a time and off the UI thread. */
    static final java.util.concurrent.ExecutorService COOKIE_FLUSH =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    static final Runnable flushCookies = new Runnable() {
        @Override public void run() { CookieManager.getInstance().flush(); }
    };

    static final String DARK_MODE = "dark_mode";
    /** "OLED black": in dark mode, black surfaces instead of the site's dark grey. */
    static final String OLED = "oled_black";
    /** OLED black is on and boltV is dark (read once, like every colour; changing it restarts). */
    boolean oled;

    /** Dark mode On or Off overrides the phone's theme for boltV (System setting leaves it alone). */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        String m = base.getSharedPreferences("settings", MODE_PRIVATE).getString(DARK_MODE, "system");
        if (m.equals("system")) return;
        Configuration c = new Configuration();
        c.uiMode = (base.getResources().getConfiguration().uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (m.equals("on") ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        applyOverrideConfiguration(c);
    }

    /** Whether boltV would be dark with the current Dark mode choice. */
    boolean wouldBeDark() {
        String m = prefs.getString(DARK_MODE, "system");
        if (!m.equals("system")) return m.equals("on");
        return (getApplicationContext().getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    protected void onCreate(Bundle saved) {
        setTheme(Schemes.THEME[scheme(this)]); // the scheme's accent in dialogs and controls
        super.onCreate(saved);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        market = prefs.getString("market", defaultMarket());
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        oled = dark && prefs.getBoolean(OLED, false);
        if (oled) {
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.BLACK));
            applySystemBars();
        }
        accent = accent(this);
        inactive = getColor(R.color.nav_inactive);
        loadAssets();

        images = new ImageCache(this);
        images.startSession();
        site = new SiteFiles(this);
        site.start();
        CookieManager.getInstance().setAcceptCookie(true);
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        content = new FrameLayout(this);
        content.setBackgroundColor(col(R.color.page_bg));
        // Panels at the bottom: pages opened from them go on top (addPageView)
        profile = new ProfilePanel(this);
        browse = new BrowsePanel(this);
        content.addView(profile.view(), new FrameLayout.LayoutParams(-1, -1));
        content.addView(browse.view(), new FrameLayout.LayoutParams(-1, -1));
        placeholder = new Placeholder(this);
        content.addView(placeholder.view, new FrameLayout.LayoutParams(-1, -1));
        settings = new SettingsPanel(this);
        content.addView(settings.view(), new FrameLayout.LayoutParams(-1, -1));
        search = new SearchPage(this);
        content.addView(search.view(), new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(false);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setVisibility(View.GONE);
        content.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        viewer = new PhotoViewer(this);
        content.addView(viewer.view(), new FrameLayout.LayoutParams(-1, -1));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        navLine = new View(this);
        navLine.setBackgroundColor(col(R.color.divider));
        root.addView(navLine, new LinearLayout.LayoutParams(-1, 1));
        navBar = buildNav();
        root.addView(navBar, new LinearLayout.LayoutParams(-1, dp(NAV_DP)));

        setContentView(root);
        Ui.apply(root);
        for (int i = 0; i < 5; i++) stacks[i] = new ArrayList<Layer>();
        Notifier.schedule(this);
        OfficialPush.apply(this);
        FavJob.schedule(this);
        Updates.check(this, false);

        if (!prefs.getBoolean("photos_moved", false)) {
            // Up to 1.1.0 photos went into the WebView's own cache, which keeps them: clear it once
            WebView t = new WebView(this);
            t.clearCache(true);
            t.destroy();
            prefs.edit().putBoolean("photos_moved", true).apply();
        }

        if (saved != null && restoreStacks(saved)) {
            refresh();
        } else {
            stacks[0].add(new Layer(base() + "/"));
            refresh();
            Uri data = getIntent().getData();
            if (isVinted(data)) openLink(data.toString());
            // First start in a region without its own Vinted site: ask once instead of leaving
            // the user on vinted.com's country chooser.
            else if (!prefs.contains("market") && regionMarket() == null) pickMarket();
        }
        if (saved != null && saved.getBoolean("settings_open")) settings.show(saved.getBoolean("settings_vinted"));
        else if (saved == null) shortcut(getIntent());
    }

    /** The launcher icon's shortcuts (res/xml/shortcuts.xml): Inbox, Add item, Your searches. */
    boolean shortcut(Intent i) {
        String act = i == null ? null : i.getAction(), pre = Shell.class.getPackage().getName() + ".";
        if (act == null || !act.startsWith(pre)) return false;
        act = act.substring(pre.length());
        settings.close();
        viewer.close();
        if (act.equals("INBOX")) openTab(3);
        else if (act.equals("SELL")) openTab(2);
        else if (act.equals("SEARCHES")) { if (tab != 0) openTab(0); openSearch(); }
        else return false;
        return true;
    }

    /** Bottom bar height, as in the official app. */
    static final int NAV_DP = 52;

    String base() {
        return "https://www.vinted." + market;
    }

    /** Market from the system region; Vinted's international domain otherwise. */
    static String defaultMarket() {
        String m = regionMarket();
        return m == null ? "com" : m;
    }

    /** The Vinted market of the system region, or null if the region has none (vinted.com is only a country chooser). */
    static String regionMarket() {
        String cc = Locale.getDefault().getCountry().toLowerCase(Locale.ROOT);
        if (cc.equals("gb")) return "co.uk";
        if (cc.equals("au")) return "com.au";
        for (String m : MARKETS) if (m.equals(cc) && !m.equals("com")) return m;
        return null;
    }

    /** The market of a Vinted URL ("fr" for www.vinted.fr/...), or null. */
    static String marketOf(Uri u) {
        if (!isVinted(u)) return null;
        String h = u.getHost().toLowerCase(Locale.ROOT);
        int i = h.indexOf("vinted.");
        return i < 0 ? null : h.substring(i + 7);
    }

    /**
     * Follows the market the user is actually on, e.g. after picking a country in the site's own
     * chooser, so tabs and the next start open that site (and its signed-in session).
     */
    void followMarket(String url) {
        String m = marketOf(Uri.parse(url));
        if (m == null || m.equals(market)) return;
        for (String k : MARKETS) {
            if (k.equals(m)) {
                market = m;
                prefs.edit().putString("market", m).apply();
                return;
            }
        }
    }

    // ---------- Assets ----------

    void loadAssets() {
        coreJs = readAsset("inject.js");
        // the colour scheme's version of the site's colour tokens (none for Vinted's teal)
        String sc = Schemes.IDS[scheme(this)];
        coreCss = readAsset("inject.css") + (sc.equals("vinted") ? "" : "\n" + readAsset("themes/" + sc + ".css"))
                + (oled ? "\n" + readAsset("themes/oled.css") : "");
        updateInjectJs();
        for (String line : readAsset("blocklist.txt").split("\n")) {
            line = line.trim();
            if (line.length() > 0 && !line.startsWith("#")) blocked.add(line);
        }
    }

    void updateInjectJs() {
        java.util.List<Mods.Mod> mods = Mods.all(this);
        injectJs = coreJs
                .replace("__VERSION__", jsString(BuildConfig.VERSION_NAME))
                .replace("__TEXTS__", "{inbox:" + jsString(getString(R.string.tab_inbox))
                        + ",messages:" + jsString(getString(R.string.ch_messages))
                        + ",notifications:" + jsString(getString(R.string.ch_notifications))
                        + ",share:" + jsString(getString(R.string.it_share))
                        + ",report:" + jsString(getString(R.string.it_report))
                        + ",back:" + jsString(getString(R.string.it_back))
                        + ",more:" + jsString(getString(R.string.it_more))
                        + ",description:" + jsString(getString(R.string.it_description))
                        + ",protects:" + jsString(getString(R.string.it_protects))
                        + ",titles:" + settingsTitles() + "}")
                .replace("__DARK__", dark ? "true" : "false")
                .replace("__OLED__", oled ? "true" : "false")
                .replace("__CONSENT__", prefs.getBoolean("reject_consent", true) ? "true" : "false")
                .replace("__PRELOAD__", prefs.getBoolean("preload", true) ? "true" : "false")
                .replace("__SWIPE__", prefs.getBoolean("tab_swipe", false) ? "true" : "false")
                // last, so text inside styles and mods is never taken for a placeholder
                .replace("__CSS__", jsString(coreCss + Mods.css(mods, prefs)))
                .replace("__MODS__", Mods.js(mods, prefs));
    }

    /** The app's names for the site's settings pages, for their title bar (the site's own titles differ). */
    String settingsTitles() {
        Object[][] t = {{"profile", R.string.v_edit_profile}, {"account", R.string.v_account},
                {"payments", R.string.v_payments}, {"shipping", R.string.v_postage}, {"security", R.string.v_security},
                {"subscriptions", R.string.v_email}, {"privacy", R.string.v_privacy}, {"bundle_discount", R.string.v_bundles}};
        StringBuilder b = new StringBuilder("{");
        for (Object[] x : t) {
            if (b.length() > 1) b.append(',');
            b.append(jsString("/settings/" + x[0])).append(':').append(jsString(getString((Integer) x[1])));
        }
        return b.append('}').toString();
    }

    String readAsset(String name) {
        try {
            InputStream in = getAssets().open(name);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            r.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String jsString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': break;
                default: sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    // ---------- Bottom navigation ----------

    View buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(col(R.color.bar_bg));
        nav.setClickable(true);
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            item.setPadding(0, dp(6), 0, 0);
            item.setBackgroundResource(ripple.resourceId);

            ImageView icon = new ImageView(this);
            icon.setImageResource(TAB_ICONS[i]);
            FrameLayout iconBox = new FrameLayout(this);
            iconBox.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            if (i == 3) {
                inboxBadge = new TextView(this);
                inboxBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                inboxBadge.setTextColor(0xFFFFFFFF);
                inboxBadge.setGravity(Gravity.CENTER);
                inboxBadge.setMinWidth(dp(16));
                inboxBadge.setPadding(dp(4), 0, dp(4), 0);
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(getColor(R.color.badge));
                bg.setCornerRadius(dp(8));
                inboxBadge.setBackground(bg);
                inboxBadge.setVisibility(View.GONE);
                FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, dp(16), Gravity.TOP | Gravity.START);
                bl.leftMargin = dp(26);
                iconBox.addView(inboxBadge, bl);
            }
            item.addView(iconBox, new LinearLayout.LayoutParams(dp(48), dp(24)));

            TextView label = new TextView(this);
            label.setText(TAB_LABELS[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setIncludeFontPadding(false);
            label.setPadding(0, dp(3), 0, 0);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));
            item.setContentDescription(getString(TAB_LABELS[i]));

            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openTab(idx); }
            });
            if (i == 0) {
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) {
                        Layer t = top(tab);
                        if (t != null && t.web != null) t.web.reload();
                        return true;
                    }
                });
            } else if (i == 4) {
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) { showSettings(); return true; }
                });
            }
            tabIcons[i] = icon;
            tabTexts[i] = label;
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        highlight(0);
        return nav;
    }

    // ---------- Tabs and page layers ----------

    /** Number of pages that belong to a tab itself (its root page) and are never closed by Back. */
    static int base(int t) {
        return TAB_PATHS[t] != null ? 1 : 0;
    }

    Panel panelOf(int t) {
        return t == 1 ? browse : t == 4 ? profile : null;
    }

    Layer top(int t) {
        ArrayList<Layer> st = stacks[t];
        return st.isEmpty() ? null : st.get(st.size() - 1);
    }

    /** A tab tapped in the bottom bar. Tapping the open tab again goes back to its start. */
    void openTab(int i) {
        // the tapped tab's icon gives a little bounce (Animations mod)
        if (tabIcons[i] != null && Animations.on(this, "navicon")) {
            View ic = tabIcons[i];
            ic.animate().cancel();
            ic.setScaleX(0.78f);
            ic.setScaleY(0.78f);
            ic.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
        }
        if (i != tab) PageShots.capture(this, visibleWeb());
        placeholder.hide();
        search.hide();
        settings.close();
        viewer.close();
        if (i == tab) {
            if (stacks[i].size() > base(i)) {
                popTo(i, base(i));
            } else if (panelOf(i) != null) {
                panelOf(i).show();
            } else {
                Layer t = top(i);
                if (t != null && t.web != null) t.web.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'})", null);
            }
            return;
        }
        tab = i;
        if (TAB_PATHS[i] != null && stacks[i].isEmpty()) stacks[i].add(new Layer(base() + TAB_PATHS[i]));
        if (panelOf(i) != null && !panelShown[i] && stacks[i].isEmpty()) {
            panelShown[i] = true;
            panelOf(i).show(); // may open a page (Browse without a category tree)
        } else if (i == 4 && stacks[i].isEmpty()) {
            profile.refreshUser();
        }
        refresh();
        // the new tab fades in, rising a little (Animations mod)
        if (Animations.on(this, "tabs")) {
            content.animate().cancel();
            content.setAlpha(0.35f);
            content.setTranslationY(dp(6));
            content.animate().alpha(1f).translationY(0).setDuration(170)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    /** Window y where the bottom bar starts (swipes on it don't count). */
    float navBarTop() {
        if (navBar == null || navBar.getVisibility() != View.VISIBLE) return Float.MAX_VALUE;
        int[] at = new int[2];
        navBar.getLocationInWindow(at);
        return at[1];
    }


    // Swipe between tabs (a setting): the screen follows the finger and the next tab comes in beside it.
    // Pages say at touchstart whether their spot may swipe (not on a sideways strip or an open sheet).
    float swX, swY, swD;
    boolean swOn, swDrag, swBusy;
    volatile int swJs; // this touch, from the page: 1 may swipe, -1 may not, 0 not known yet
    int swDir, swTo;
    View swCur, swNext;
    android.view.VelocityTracker swVel;

    /** The tab a swipe in that direction goes to (Sell is skipped: it's a form), or -1. */
    int swipeTarget(int dir) {
        int i = tab + dir;
        if (i == 2) i += dir;
        return i < 0 || i > 4 ? -1 : i;
    }

    /** What tab i shows now, made ready to be seen beside the current one; null if nothing can show yet. */
    View tabView(int i) {
        if (TAB_PATHS[i] != null && stacks[i].isEmpty()) stacks[i].add(new Layer(base() + TAB_PATHS[i]));
        Layer t = top(i);
        if (t != null) {
            live(t);
            t.web.onResume();
            return t.web;
        }
        if (i == 1 && !panelShown[1]) { // show() could open the catalogue page instead: only a ready list
            if (!browse.load()) return null;
            browse.render();
            panelShown[1] = true;
        } else if (i == 4 && !panelShown[4]) {
            profile.show();
            panelShown[4] = true;
        }
        Panel p = panelOf(i);
        return p == null ? null : p.view();
    }

    /** Swipe between tabs at once, without the finger (the bridge's swipeTab for mods). */
    void swipeTab(int dir) {
        if (!prefs.getBoolean("tab_swipe", false) || settings.visible() || viewer.visible()) return;
        int i = swipeTarget(dir > 0 ? 1 : -1);
        if (i >= 0) openTab(i);
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (prefs == null || !prefs.getBoolean("tab_swipe", false)) return super.dispatchTouchEvent(e);
        int act = e.getActionMasked();
        if (act == android.view.MotionEvent.ACTION_DOWN) {
            swDrag = false;
            swJs = 0;
            float w = content.getWidth();
            swOn = !swBusy && !settings.visible() && !viewer.visible() && !search.visible()
                    && e.getX() > dp(24) && e.getX() < w - dp(24) && e.getY() < navBarTop();
            swX = e.getX();
            swY = e.getY();
            if (swVel != null) swVel.recycle();
            swVel = android.view.VelocityTracker.obtain();
        }
        if (swVel != null) swVel.addMovement(e);
        if (swDrag) {
            dragTab(e, act);
            return true;
        }
        if (act == android.view.MotionEvent.ACTION_POINTER_DOWN) swOn = false;
        if (swOn && act == android.view.MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - swX, dy = e.getY() - swY;
            if (Math.abs(dy) > dp(12) && Math.abs(dy) > Math.abs(dx)) {
                swOn = false; // scrolling up or down
            } else if (Math.abs(dx) > dp(16) && Math.abs(dx) > 2 * Math.abs(dy)) {
                int ok = top(tab) == null ? 1 : swJs;
                if (ok == 1) {
                    startDrag(e, dx);
                    return true;
                }
                if (ok == -1 || Math.abs(dx) > dp(48)) swOn = false;
            }
        }
        if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) swOn = false;
        return super.dispatchTouchEvent(e);
    }

    void startDrag(android.view.MotionEvent e, float dx) {
        android.view.MotionEvent cancel = android.view.MotionEvent.obtain(e);
        cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel); // the page or row under the finger lets go
        cancel.recycle();
        swOn = false;
        swDrag = true;
        swX = e.getX();
        swD = 0;
        swDir = dx < 0 ? 1 : -1;
        Layer t = top(tab);
        swCur = t != null ? t.web : panelOf(tab) != null ? panelOf(tab).view() : null;
        swTo = swipeTarget(swDir);
        swNext = swTo >= 0 ? tabView(swTo) : null;
        if (swNext == swCur) swNext = null;
        if (swNext != null) {
            swNext.animate().cancel();
            swNext.setTranslationX(swDir * content.getWidth());
            swNext.setVisibility(View.VISIBLE);
        }
        if (swCur == null) swDrag = false;
    }

    void dragTab(android.view.MotionEvent e, int act) {
        float w = content.getWidth();
        if (act == android.view.MotionEvent.ACTION_MOVE) {
            float d = e.getX() - swX;
            d = swDir > 0 ? Math.min(0, d) : Math.max(0, d); // not past where it started
            if (swTo < 0) d *= 0.25f; // no tab there: it only gives a little
            swD = d;
            swCur.setTranslationX(d);
            if (swNext != null) swNext.setTranslationX(d + swDir * w);
            return;
        }
        if (act != android.view.MotionEvent.ACTION_UP && act != android.view.MotionEvent.ACTION_CANCEL) return;
        swDrag = false;
        float vx = 0;
        if (swVel != null) {
            swVel.computeCurrentVelocity(1000);
            vx = swVel.getXVelocity();
        }
        boolean fling = Math.abs(vx) > dp(500) && (vx < 0) == (swDir > 0) && Math.abs(swD) > dp(24);
        final boolean done = act == android.view.MotionEvent.ACTION_UP && swTo >= 0
                && (Math.abs(swD) > w / 3 || fling);
        final float end = done ? -swDir * w : 0;
        final View cur = swCur, next = swNext;
        final int to = swTo;
        long ms = (long) Math.max(120, Math.min(260, Math.abs(end - swD) / w * 300));
        swBusy = true;
        cur.animate().translationX(end).setDuration(ms).withEndAction(new Runnable() {
            @Override public void run() {
                swBusy = false;
                if (done) openTab(to);
                else refresh();
                cur.setTranslationX(0);
                if (next != null) next.setTranslationX(0);
            }
        }).start();
        if (next != null) next.animate().translationX(end + swDir * w).setDuration(ms).start();
    }

    /** Opens a page on top of the current tab; Back closes it and shows what was under it, unchanged. */
    void push(String url) {
        PageShots.capture(this, visibleWeb()); // the page being left, as it is now (Fast inbox)
        search.hide();
        settings.close();
        viewer.close();
        ArrayList<Layer> st = stacks[tab];
        Layer under = top(tab);
        Layer l = new Layer(url);
        st.add(l);
        if (preloaded != null && url.equals(preloadUrl)) {
            l.web = preloaded; // already loading since the finger touched the link
            preloaded = null;
            ui.removeCallbacks(dropPreload);
        }
        live(l);
        trim();
        String path = Uri.parse(url).getPath();
        if (path != null && path.startsWith("/catalog")) placeholder.grid(l.web);
        else placeholder.cover(l.web); // an item card replaces it with its photo and texts (openCard)
        final WebView slid = l.web;
        // the page slides in from the side (Animations mod; else it is just there)
        boolean anim = Animations.on(this, "slide");
        l.web.setTranslationX(anim ? content.getWidth() * 0.25f : 0f);
        slid.animate().translationX(0).setDuration(anim ? 180 : 0).withEndAction(new Runnable() {
            @Override public void run() { refresh(); }
        }).start();
        // if anything stops the slide halfway, the page would stay offset with the one under showing
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                Layer t = top(tab);
                if (t == null || t.web != slid || slid.getTranslationX() == 0f) return;
                slid.animate().cancel();
                slid.setTranslationX(0f);
                refresh();
            }
        }, 600);
        // the page under stays visible during the slide; refresh() hides it afterwards
        if (under != null && under.web != null) {
            under.web.setVisibility(View.VISIBLE);
            freeze(under.web); // an item page has no bottom bar: the page under keeps its size, no reflow
        }
        l.web.setVisibility(View.VISIBLE);
        current(l.web);
        highlight(tab);
        updateChrome();
    }

    /** Keeps a page at its present height while the bottom bar comes or goes (no reflow mid-animation). */
    void freeze(View v) {
        int h = v.getHeight();
        if (h == 0 || v.getLayoutParams().height == h) return;
        v.setLayoutParams(new FrameLayout.LayoutParams(-1, h, Gravity.TOP));
    }

    void unfreeze(View v) {
        if (v.getLayoutParams().height != -1) v.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
    }

    // ---------- Loading on touch ----------

    WebView preloaded;
    String preloadUrl;
    /** WebViews whose page has said it is built (Bridge.built): no cover needed for them. */
    final java.util.WeakHashMap<WebView, Boolean> builtWebs = new java.util.WeakHashMap<WebView, Boolean>();

    boolean built(WebView w) { return builtWebs.containsKey(w); }
    final Runnable dropPreload = new Runnable() {
        @Override public void run() { cancelPreload(); }
    };

    /** Starts loading a page the finger rests on; push() uses it if the tap follows. */
    void preload(String url) {
        if (url.equals(preloadUrl) && preloaded != null) return;
        cancelPreload();
        preloadUrl = url;
        preloaded = newWeb();
        preloaded.setVisibility(View.GONE);
        content.addView(preloaded, content.indexOfChild(placeholder.view), new FrameLayout.LayoutParams(-1, -1));
        preloaded.loadUrl(url);
        ui.postDelayed(dropPreload, 4000);
    }

    /**
     * Once Home has loaded, the Inbox page loads hidden, so the first tap on Inbox shows it at once
     * (instead of a blank page and a spinner). Signed in only: signed out, Inbox is the log-in page.
     */
    final Runnable preloadInbox = new Runnable() {
        @Override public void run() {
            if (!stacks[3].isEmpty() || tab == 3 || !foreground) return;
            if (prefs.getString("user_login_" + market, "").length() == 0) return;
            Layer l = new Layer(base() + TAB_PATHS[3]);
            stacks[3].add(l);
            live(l);
            l.web.setVisibility(View.GONE);
            l.web.onPause();
        }
    };

    void cancelPreload() {
        ui.removeCallbacks(dropPreload);
        if (preloaded == null) return;
        Layer tmp = new Layer(preloadUrl);
        tmp.web = preloaded;
        preloaded = null;
        preloadUrl = null;
        destroy(tmp);
    }

    /** A Vinted link opened by a tap (bridge), a deep link or a notification. */
    void openLink(String url) {
        Uri u = Uri.parse(url);
        if (!isVinted(u)) return;
        String p = u.getPath() == null ? "/" : u.getPath();
        // Links to a tab's own start page switch to that tab
        if ((p.equals("/") || p.length() == 0) && u.getQuery() == null) { if (tab != 0) openTab(0); popTo(0, 1); return; }
        if (p.equals("/inbox") && u.getQuery() == null) { if (tab != 3) openTab(3); popTo(3, 1); return; }
        if (p.equals("/items/new") && u.getQuery() == null) { if (tab != 2) openTab(2); return; }
        push(url);
    }

    /** Closes the pages of tab t above the first n. */
    void popTo(int t, int n) {
        ArrayList<Layer> st = stacks[t];
        while (st.size() > n) destroy(st.remove(st.size() - 1));
        refresh();
    }

    /** Back from the top page: slides it out and shows the page under it. */
    void pop() {
        Layer leaving = top(tab);
        if (leaving != null) PageShots.capture(this, leaving.web); // before the cover or the slide
        placeholder.hide();
        ArrayList<Layer> st = stacks[tab];
        final Layer l = st.remove(st.size() - 1);
        Layer under = top(tab);
        if (under != null) live(under);
        if (under != null) { unfreeze(under.web); under.web.setVisibility(View.VISIBLE); }
        else if (panelOf(tab) != null) panelOf(tab).view().setVisibility(View.VISIBLE);
        if (l.fromSettings) settings.reshow();
        if (l.web == null) { refresh(); return; }
        freeze(l.web); // the bottom bar may come back under it as it slides out
        if (!Animations.on(this, "slide")) { destroy(l); refresh(); return; }
        l.web.animate().translationX(content.getWidth() * 0.25f).alpha(0f).setDuration(160).withEndAction(new Runnable() {
            @Override public void run() { destroy(l); }
        }).start();
        refresh(l);
    }

    void destroy(Layer l) {
        if (l.web == null) return;
        WebView w = l.web;
        l.web = null;
        w.animate().cancel();
        content.removeView(w);
        w.stopLoading();
        w.setWebChromeClient(null);
        w.destroy();
    }

    /** Makes sure a page has a live WebView (it reloads its last URL if it was unloaded). */
    void live(Layer l) {
        if (l.web != null) return;
        l.web = newWeb();
        content.addView(l.web, content.indexOfChild(placeholder.view), new FrameLayout.LayoutParams(-1, -1));
        l.web.loadUrl(l.url);
    }

    /** Unloads the longest-hidden pages above the memory cap (roots stay). */
    void trim() {
        while (true) {
            int liveCount = 0;
            Layer oldest = null;
            for (int t = 0; t < 5; t++) {
                for (int k = 0; k < stacks[t].size(); k++) {
                    Layer l = stacks[t].get(k);
                    if (l.web == null) continue;
                    liveCount++;
                    boolean visible = t == tab && k == stacks[t].size() - 1;
                    if (!visible && k >= base(t) && (oldest == null || l.shown < oldest.shown)) oldest = l;
                }
            }
            if (liveCount <= MAX_LIVE || oldest == null) return;
            String u = oldest.web.getUrl();
            if (u != null && u.startsWith("http")) oldest.url = u;
            destroy(oldest);
        }
    }

    void refresh() {
        refresh(null);
    }

    /** Shows the current tab's top page (or its panel) and hides everything else; keep stays as it is. */
    void refresh(Layer keep) {
        Layer t = top(tab);
        if (t != null) live(t);
        // the cover belongs to one page: another one shown (a tab switch) takes it away, and a tab's
        // page that is not built yet (its first load) gets it
        WebView shown = t == null ? null : t.web;
        if (placeholder.forWeb != null && placeholder.forWeb != shown) placeholder.hide();
        if (shown != null && !built(shown) && isVinted(Uri.parse(String.valueOf(t.url)))) placeholder.coverTab(shown);
        for (int k = 0; k < 5; k++) {
            Panel pn = panelOf(k);
            if (pn != null) pn.view().setVisibility(k == tab && t == null ? View.VISIBLE : View.GONE);
            for (Layer l : stacks[k]) {
                if (l.web == null || l == keep) continue;
                boolean on = l == t;
                if (on && l.web.getVisibility() != View.VISIBLE) l.web.setVisibility(View.VISIBLE);
                if (on) unfreeze(l.web);
                if (!on && l.web.getVisibility() != View.GONE) {
                    l.web.setVisibility(View.GONE);
                    unfreeze(l.web);
                    l.web.onPause();
                }
            }
        }
        if (t != null) current(t.web);
        else progress.setVisibility(View.GONE);
        highlight(tab);
        updateChrome();
    }

    /** The WebView now on screen. */
    void current(WebView w) {
        if (w == null) return;
        w.onResume();
        if (web != w) {
            web = w;
            progress.setVisibility(w.getProgress() < 100 ? View.VISIBLE : View.GONE);
            progress.setProgress(w.getProgress());
        }
        for (int k = 0; k < 5; k++) for (Layer l : stacks[k]) if (l.web == w) l.shown = System.currentTimeMillis();
    }

    /** The visible page, if a WebView is on screen. */
    WebView visibleWeb() {
        Layer t = top(tab);
        return t == null ? null : t.web;
    }

    /** A WebView that shows a Vinted page, for requests made by the site itself (visible one first). */
    WebView anyVintedWeb() {
        WebView v = visibleWeb();
        if (v != null && v.getUrl() != null && isVinted(Uri.parse(v.getUrl()))) return v;
        for (int k = 0; k < 5; k++) for (Layer l : stacks[k]) {
            if (l.web != null && l.web.getUrl() != null && isVinted(Uri.parse(l.web.getUrl()))) {
                l.web.onResume(); // a hidden page is paused and would never answer; paused again on the next refresh()
                return l.web;
            }
        }
        return null;
    }

    Layer layerOf(WebView v) {
        for (int k = 0; k < 5; k++) for (Layer l : stacks[k]) if (l.web == v) return l;
        return null;
    }

    /** The address of the page in v: the one it was opened at while its first load runs. */
    String urlOf(WebView v) {
        Layer l = layerOf(v);
        String u = v.getUrl();
        if (l != null && l.url != null && (!built(v) || u == null || !u.startsWith("http"))) return l.url;
        return u;
    }

    /** The user signed in or out on page w: the other pages still show the old state, so reload them. */
    void reloadOthers(final WebView w) {
        forEachWeb(new ValueCallback<WebView>() {
            @Override public void onReceiveValue(WebView o) { if (o != w && isVinted(Uri.parse(String.valueOf(o.getUrl())))) o.reload(); }
        });
    }

    void forEachWeb(ValueCallback<WebView> f) {
        for (int k = 0; k < 5; k++) for (Layer l : stacks[k]) if (l.web != null) f.onReceiveValue(l.web);
    }

    /** Closes every page and starts again on Home (market change, cleared data). */
    void resetAll() {
        for (int k = 0; k < 5; k++) {
            for (Layer l : stacks[k]) destroy(l);
            stacks[k].clear();
            panelShown[k] = false;
        }
        tab = 0;
        stacks[0].add(new Layer(base() + "/"));
        refresh();
    }

    /** A row/tile of a panel: opens the page on top of it; Back returns to the panel. */
    void openFromPanel(String path) {
        push(path.startsWith("http") ? path : base() + path);
    }

    /** The Browse search field: the site's catalog page with its search box focused. */
    /** The search page (SearchPage), as the official app opens it. */
    void openSearch() {
        search.show("", false);
    }

    /** A search from the search page: on a results page it loads there (Back returns to the earlier
     *  results), anywhere else it opens as its own page. */
    void searchFor(String url) {
        Layer t = top(tab);
        String cur = t != null && t.web != null ? t.web.getUrl() : null;
        boolean onResults = cur != null && "/catalog".equals(Uri.parse(cur).getPath()) && stacks[tab].size() > base(tab);
        if (onResults && "/catalog".equals(Uri.parse(url).getPath())) t.web.loadUrl(url);
        else openLink(url);
    }

    void highlight(int sel) {
        for (int i = 0; i < 5; i++) {
            int c = i == sel ? accent : inactive;
            tabIcons[i].setImageResource(i == sel ? TAB_ICONS_ON[i] : TAB_ICONS[i]);
            tabIcons[i].setImageTintList(ColorStateList.valueOf(c));
            tabTexts[i].setTextColor(c);
        }
    }

    /** Like the official app, item pages and checkout have no bottom bar. */
    void updateChrome() {
        WebView v = visibleWeb();
        String p = "";
        if (v != null && v.getUrl() != null) {
            Uri u = Uri.parse(v.getUrl());
            p = u.getPath() == null ? "" : u.getPath();
        } else if (v != null) {
            Layer l = layerOf(v);
            if (l != null) p = Uri.parse(l.url).getPath();
            if (p == null) p = "";
        }
        boolean full = p.matches("/items/\\d+.*") || p.startsWith("/checkout") || p.startsWith("/transaction")
                || (search != null && search.visible());
        int vis = full ? View.GONE : View.VISIBLE;
        if (navBar.getVisibility() != vis) {
            navBar.setVisibility(vis);
            navLine.setVisibility(vis);
        }
    }

    boolean restoreStacks(Bundle b) {
        boolean any = false;
        for (int k = 0; k < 5; k++) {
            ArrayList<String> urls = b.getStringArrayList("stack_" + k);
            if (urls == null) continue;
            for (String u : urls) stacks[k].add(new Layer(u));
            any |= !urls.isEmpty();
        }
        if (stacks[0].isEmpty()) stacks[0].add(new Layer(base() + "/"));
        tab = Math.max(0, Math.min(4, b.getInt("tab", 0)));
        if (panelOf(tab) != null) panelShown[tab] = true;
        if (tab == 1 && stacks[1].isEmpty()) browse.show();
        if (tab == 4 && stacks[4].isEmpty()) profile.show();
        live(stacks[0].get(0)); // Home always loaded
        return any || b.containsKey("tab");
    }

    // ---------- Settings ----------

    /** boltV's settings page (SettingsPanel). */
    void showSettings() {
        settings.show(false);
    }

    /** The account's Settings menu (Profile → Settings), like the official app's. */
    void showVintedSettings() {
        settings.show(true);
    }

    /** A site page opened from the Settings menu: Back returns to the menu. */
    void pushFromSettings(String path) {
        settings.keep = true; // the menu stays until the page shows, then fades away (reveal)
        push(base() + path);
        settings.keep = false;
        Layer t = top(tab);
        if (t == null) return;
        t.fromSettings = true;
        settingsFor = t.web;
        ui.removeCallbacks(settingsAway);
        ui.postDelayed(settingsAway, 2000);
    }

    WebView settingsFor;
    final Runnable settingsAway = new Runnable() {
        @Override public void run() { settingsFor = null; settings.fadeAway(); }
    };

    /** Log out as the site does it: its account menu's Log out button, on the Home page. */
    void logOut() {
        settings.close();
        openTab(0);
        Layer h = top(0);
        if (h == null || h.web == null) return;
        h.web.evaluateJavascript("(function(){var m=document.querySelector('[data-testid=user-menu-button]');"
                + "if(!m)return 0;m.click();var n=0,t=setInterval(function(){var b=document.querySelector('[data-testid=logout-button]');"
                + "if(b){clearInterval(t);(b.closest('button')||b).click()}else if(++n>30)clearInterval(t)},100);return 1})()", null);
    }

    /** Switches to another Vinted market and opens its home page. */
    void changeMarket(String m) {
        if (m.equals(market)) return;
        market = m;
        prefs.edit().putString("market", market).apply();
        resetAll();
    }

    void pickMarket() {
        final String[] labels = new String[MARKETS.length];
        int sel = 0;
        for (int i = 0; i < MARKETS.length; i++) {
            labels[i] = "vinted." + MARKETS[i];
            if (MARKETS[i].equals(market)) sel = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.market_title)
                .setSingleChoiceItems(labels, sel, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        changeMarket(MARKETS[which]);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void confirmClearData() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.set_clear_data)
                .setMessage(R.string.clear_data_msg)
                .setPositiveButton(R.string.clear, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        CookieManager.getInstance().removeAllCookies(null);
                        CookieManager.getInstance().flush();
                        WebStorage.getInstance().deleteAllData();
                        web.clearCache(true);
                        web.clearFormData();
                        images.clearAll();
                        PageShots.clearSoon(MainActivity.this);
                        SharedPreferences.Editor e = prefs.edit();
                        for (String k : prefs.getAll().keySet()) if (k.startsWith("profile_") || k.startsWith("user_")) e.remove(k);
                        e.apply();
                        toast(R.string.data_cleared);
                        resetAll();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ---------- WebView ----------

    WebView spare;

    /** A configured WebView for a new page; one is kept ready so opening a page does not wait for it. */
    WebView newWeb() {
        WebView w = spare != null ? spare : makeWeb();
        spare = null;
        ui.postDelayed(new Runnable() {
            @Override public void run() { if (spare == null && !isFinishing()) spare = makeWeb(); }
        }, 1500);
        return w;
    }

    WebView makeWeb() {
        final WebView web = new WebView(this);
        web.setBackgroundColor(col(R.color.page_bg));
        // Hidden until the page is styled, so the unstyled site never flashes
        web.setAlpha(0f);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        // Vinted pages get the site's own dark theme (inject.js); other pages (e.g. payment
        // providers) fall back to algorithmic darkening.
        if (android.os.Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(true);

        CookieManager.getInstance().setAcceptThirdPartyCookies(web, prefs.getBoolean("third_party_cookies", true));

        web.addJavascriptInterface(new Bridge(web), "boltvApp");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String disposition, String mime, long len) {
                download(url, ua, disposition, mime);
            }
        });
        return web;
    }

    void reveal(final WebView v) {
        v.setAlpha(1f); // no animate().cancel(): that stopped a running push slide halfway
        placeholder.revealed(v);
        if (v == settingsFor) { ui.removeCallbacks(settingsAway); settingsAway.run(); }
    }

    /**
     * What page scripts in boltV's WebViews can ask of the app (inject.js uses it): open a Vinted
     * link as a new page, show photos full screen. Anything else is ignored.
     */
    final class Bridge {
        final WebView owner;
        Bridge(WebView w) { owner = w; }

        @android.webkit.JavascriptInterface
        public void open(final String url) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb() || url == null) return;
                    Uri u = Uri.parse(url);
                    if (!"https".equals(u.getScheme()) || !isVinted(u)) return;
                    openLink(url);
                }
            });
        }

        /** An item card was tapped: its photo shows at once (placeholder) while the item page loads. */
        // ---- The Offline favourites mod (FavStore): only while it is on ----
        @android.webkit.JavascriptInterface
        public String favIndex() { return FavStore.on(MainActivity.this) ? FavStore.get(MainActivity.this).index() : "[]"; }

        @android.webkit.JavascriptInterface
        public String favSync(String list, boolean complete) {
            return FavStore.on(MainActivity.this) ? FavStore.get(MainActivity.this).sync(list, complete) : "[]";
        }

        @android.webkit.JavascriptInterface
        public boolean favHas(String id) { return FavStore.on(MainActivity.this) && FavStore.get(MainActivity.this).has(id); }

        @android.webkit.JavascriptInterface
        public void favDetails(String id, String json) {
            if (FavStore.on(MainActivity.this)) FavStore.get(MainActivity.this).details(id, json);
        }

        /** The outline of the page as built (inject.js), for the next time this kind of page loads. */
        @android.webkit.JavascriptInterface
        public void outline(String url, String json) { Skeleton.save(MainActivity.this, url, json); }

        /** Whether loading outlines are wanted (Animations mod): else the page isn't measured. */
        @android.webkit.JavascriptInterface
        public boolean outlineOn() { return Animations.on(MainActivity.this, "outline"); }

        /** Whether a chat starts loading while the finger rests on it (Fast inbox mod). */
        @android.webkit.JavascriptInterface
        public boolean chatPreload() { return PageShots.on(MainActivity.this, "preload"); }

        /** Whether the connection is metered (mobile data), for "Only on Wi-Fi". */
        @android.webkit.JavascriptInterface
        public boolean favMetered() {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            return cm == null || cm.isActiveNetworkMetered();
        }

        /**
         * The page in this WebView has been taken over by the site and the mods have run on it. An
         * item page also sends its words for the buttons and its text colours, for the next cover.
         */
        @android.webkit.JavascriptInterface
        public void built(final String itemTexts) {
            ui.post(new Runnable() {
                @Override public void run() {
                    // the item page tells as soon as it shows, before every mod is in: words it
                    // doesn't have yet (the protection link) stay as the last page had them
                    if (itemTexts != null) try {
                        JSONObject now = new JSONObject(itemTexts), kept = new JSONObject(prefs.getString("item_texts", "{}"));
                        java.util.Iterator<String> ks = kept.keys();
                        while (ks.hasNext()) { String k = ks.next(); if (now.optString(k).length() == 0) now.put(k, kept.get(k)); }
                        prefs.edit().putString("item_texts", now.toString()).apply();
                    } catch (Exception ignored) { }
                    if (BuildConfig.DEBUG) Log.d(TAG, "built: " + owner.getUrl() + " " + itemTexts);
                    builtWebs.put(owner, Boolean.TRUE);
                    placeholder.built(owner);
                    // the Inbox, Notifications or a chat: its picture for next time, once its content is in
                    if (PageShots.wanted(owner.getUrl())) ui.postDelayed(new Runnable() {
                        @Override public void run() { if (owner == visibleWeb()) PageShots.capture(MainActivity.this, owner); }
                    }, 2500);
                }
            });
        }

        /** An item card was tapped: as openItem, and the cover shows the card's texts too. */
        @android.webkit.JavascriptInterface
        public void openCard(final String url, final String photo, final String info) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb() || url == null) return;
                    Uri u = Uri.parse(url);
                    if (!"https".equals(u.getScheme()) || !isVinted(u)) return;
                    openLink(url);
                    Layer t = top(tab);
                    JSONObject card = null;
                    try { card = new JSONObject(info); } catch (Exception ignored) { }
                    // the item page's own words and colours, kept from the last one in the same mode
                    if (card != null) try {
                        JSONObject kept = new JSONObject(prefs.getString("item_texts", "{}"));
                        for (String k : new String[]{"offer", "buy", "incl", "protects", "cssw", "gap", "gaprad", "protw"})
                            if (card.optString(k).length() == 0) card.put(k, kept.optString(k));
                        if (kept.optBoolean("dark") == card.optBoolean("dark")) {
                            if (kept.has("title")) card.put("text", kept.getString("title"));
                            if (kept.has("muted")) card.put("muted", kept.getString("muted"));
                            for (String k : new String[]{"hbg", "hbd", "hcol", "barline", "barbg", "gapbg"}) if (kept.has(k)) card.put(k, kept.getString(k));
                        }
                    } catch (Exception ignored) { }
                    if (t != null && t.web != null && t.web != owner) placeholder.show(t.web, photo, card);
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void openItem(final String url, final String photo) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb() || url == null) return;
                    Uri u = Uri.parse(url);
                    if (!"https".equals(u.getScheme()) || !isVinted(u)) return;
                    openLink(url);
                    Layer t = top(tab);
                    if (t != null && t.web != null && t.web != owner) placeholder.show(t.web, photo, null);
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void photos(final String json, final int index) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb()) return;
                    viewer.page = owner.getUrl();
                    viewer.show(json, index);
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void preload(final String url) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb() || url == null || !prefs.getBoolean("preload", true)) return;
                    Uri u = Uri.parse(url);
                    if ("https".equals(u.getScheme()) && isVinted(u)) MainActivity.this.preload(url);
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void cancelPreload() {
            ui.post(new Runnable() {
                @Override public void run() { MainActivity.this.cancelPreload(); }
            });
        }

        @android.webkit.JavascriptInterface
        public void share(final String url, final String title) {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (owner != visibleWeb() || url == null) return;
                    Uri u = Uri.parse(url);
                    if (!"https".equals(u.getScheme()) || !isVinted(u)) return;
                    Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, url);
                    if (title != null && title.length() > 0) send.putExtra(Intent.EXTRA_SUBJECT, title);
                    try { startActivity(Intent.createChooser(send, null)); } catch (Exception e) { }
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void search(final String text, final boolean members) {
            ui.post(new Runnable() {
                @Override public void run() { if (owner == visibleWeb()) MainActivity.this.search.show(text, members); }
            });
        }

        /** The "Default sizes" mod's "&size_ids%5B%5D=…" for a new search (a brand link), "" while it is off. */
        @android.webkit.JavascriptInterface
        public String defaultSizes() {
            try { return MainActivity.this.search.defaultSizes(); } catch (Exception e) { return ""; }
        }

        @android.webkit.JavascriptInterface
        public void swipeOk(boolean ok) {
            swJs = ok ? 1 : -1; // read by the touch handling of this same touch; no ui.post: that would come late
        }

        @android.webkit.JavascriptInterface
        public void swipeTab(final int dir) {
            ui.post(new Runnable() {
                @Override public void run() { if (owner == visibleWeb()) MainActivity.this.swipeTab(dir); }
            });
        }

        @android.webkit.JavascriptInterface
        public void back() {
            ui.post(new Runnable() {
                @Override public void run() { if (owner == visibleWeb()) onBackPressed(); }
            });
        }
    }

    /** Suffix match, one hash lookup per label. */
    static boolean matches(Set<String> set, String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        while (true) {
            if (set.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0) return false;
            h = h.substring(dot + 1);
        }
    }

    boolean isBlocked(String host) {
        if (!matches(blocked, host)) return false;
        if (BuildConfig.DEBUG && loggedBlocked.add(host)) Log.d(TAG, "blocked " + host);
        return true;
    }

    static boolean isVinted(Uri u) {
        return u != null && matches(VINTED_HOSTS, u.getHost());
    }

    static boolean keepInApp(String host) {
        if (host == null) return true;
        for (String k : KEEP_IN_APP) if (host.equals(k) || host.endsWith("." + k)) return true;
        return false;
    }

    /** Opens a URL in a Custom Tab (plain intent extras, no library) or any browser. No referrer is sent. */
    void openExternal(Uri u) {
        Intent it = new Intent(Intent.ACTION_VIEW, u);
        it.addCategory(Intent.CATEGORY_BROWSABLE);
        Bundle extras = new Bundle();
        extras.putBinder("android.support.customtabs.extra.SESSION", null);
        it.putExtras(extras);
        it.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", col(R.color.bar_bg));
        try { startActivity(it); } catch (ActivityNotFoundException e) { toast(R.string.no_app); }
    }

    void injectNow(WebView v, String url) {
        if (isVinted(Uri.parse(url))) v.evaluateJavascript(injectJs, null);
    }

    class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
            Uri u = req.getUrl();
            String scheme = u.getScheme() == null ? "" : u.getScheme();
            if (scheme.equals("http") || scheme.equals("https")) {
                String host = u.getHost() == null ? "" : u.getHost();
                if (host.equals("play.google.com") || host.equals("apps.apple.com")) return true;
                // Only links the user tapped; redirects (3-D Secure, sign-in) always stay in the app
                if (req.isForMainFrame() && req.hasGesture() && !req.isRedirect() && !isVinted(u)
                        && !keepInApp(host) && prefs.getBoolean("external_links", true)) {
                    openExternal(u);
                    return true;
                }
                return false;
            }
            if (scheme.equals("intent")) {
                try {
                    Intent it = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME);
                    String fallback = it.getStringExtra("browser_fallback_url");
                    if (!"fr.vinted".equals(it.getPackage())) {
                        it.addCategory(Intent.CATEGORY_BROWSABLE);
                        it.setComponent(null);
                        it.setSelector(null);
                        try { startActivity(it); return true; } catch (ActivityNotFoundException ignored) { }
                    }
                    if (fallback != null) v.loadUrl(fallback);
                } catch (Exception ignored) { }
                return true;
            }
            if (scheme.equals("vinted") || scheme.equals("market")) return true;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception ignored) { }
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
            if (isBlocked(req.getUrl().getHost())) {
                return new WebResourceResponse("text/plain", "utf-8", 204, "No Content",
                        null, new ByteArrayInputStream(new byte[0]));
            }
            WebResourceResponse kept = site.intercept(req);
            return kept != null ? kept : images.intercept(req);
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap favicon) {
            // the page on screen goes to a new document of its own (not a tap: those are covered already)
            if (built(v) && v == visibleWeb() && v.getAlpha() >= 1f && isVinted(Uri.parse(url))) placeholder.freeze(v);
            builtWebs.remove(v); // a new document: not built yet
            if (v == visibleWeb()) progress.setVisibility(View.VISIBLE);
        }

        @Override
        public void onPageCommitVisible(final WebView v, String url) {
            if (!isVinted(Uri.parse(url))) { // no mods there to wait for
                builtWebs.put(v, Boolean.TRUE);
                reveal(v);
                placeholder.built(v);
                return;
            }
            // The next frame would show the new, unstyled page: hide until the CSS is in
            v.setAlpha(0f);
            final Runnable safety = new Runnable() { @Override public void run() { reveal(v); } };
            ui.postDelayed(safety, 800);
            v.evaluateJavascript(injectJs, new ValueCallback<String>() {
                @Override public void onReceiveValue(String ignored) {
                    v.postVisualStateCallback(0, new WebView.VisualStateCallback() {
                        @Override public void onComplete(long id) {
                            ui.removeCallbacks(safety);
                            reveal(v);
                        }
                    });
                }
            });
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            if (v == visibleWeb()) progress.setVisibility(View.GONE);
            reveal(v);
            injectNow(v, url);
            if (isVinted(Uri.parse(url))) {
                browse.maybeCapture(v);
                profile.refreshUser(v, true); // a sign-in or sign-out on this page updates the others
                if (!stacks[0].isEmpty() && stacks[0].get(0).web == v) ui.postDelayed(preloadInbox, 2000);
            }
            ui.removeCallbacks(readCounts);
            ui.postDelayed(readCounts, 3000);
            COOKIE_FLUSH.execute(flushCookies); // it writes to disk: not on the UI thread
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            followMarket(url);
            if (url.startsWith("https://") && isVinted(Uri.parse(url))) search.resultsShown(url);
            Layer l = layerOf(v);
            if (l != null && url.startsWith("http")) l.url = url;
            if (v == visibleWeb()) updateChrome();
            clearNotificationsFor(url);
            // Client-side navigations (history API) do not commit a new page: re-inject here too
            injectNow(v, url);
            ui.removeCallbacks(readCounts);
            ui.postDelayed(readCounts, 3000);
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
            if (!req.isForMainFrame()) return;
            String url = TextUtils.htmlEncode(req.getUrl().toString());
            String html = "<html><head><meta name=viewport content='width=device-width'>"
                    + "<style>body{font-family:sans-serif;text-align:center;padding:30vh 24px 0;"
                    + "background:" + hex(R.color.page_bg) + ";color:" + hex(R.color.nav_inactive) + "}"
                    + "a{display:inline-block;margin-top:16px;padding:12px 20px;border-radius:8px;"
                    + "background:" + String.format(Locale.ROOT, "#%06X", accent & 0xFFFFFF) + ";color:#fff;text-decoration:none}</style></head><body>"
                    + "<h3>" + TextUtils.htmlEncode(getString(R.string.offline_title)) + "</h3><p>"
                    + TextUtils.htmlEncode(getString(R.string.offline_text)) + "</p>"
                    + "<a href=\"" + url + "\">" + TextUtils.htmlEncode(getString(R.string.retry)) + "</a></body></html>";
            v.loadDataWithBaseURL(null, html, "text/html", "utf-8", req.getUrl().toString());
            reveal(v);
        }
    }

    class Chrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView v, int p) {
            if (v == visibleWeb()) progress.setProgress(p);
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = cb;
            cameraUri = null;

            boolean images = false;
            String[] types = params.getAcceptTypes();
            if (types == null || types.length == 0) images = true;
            else for (String t : types) {
                if (t == null || t.length() == 0 || t.startsWith("image") || t.equals("*/*")) images = true;
            }

            Intent camera = null;
            if (images) {
                cameraUri = newCameraUri();
                if (cameraUri != null) {
                    camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                    camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                    camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }

            Intent target;
            if (params.isCaptureEnabled() && camera != null) {
                target = camera;
            } else {
                Intent pick = params.createIntent();
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE)
                    pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                target = Intent.createChooser(pick, getString(R.string.pick_photos));
                if (camera != null) target.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
            }
            try {
                startActivityForResult(target, REQ_FILE);
                return true;
            } catch (Exception e) {
                fileCallback = null;
                deleteCameraUri();
                return false;
            }
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                cb.invoke(origin, true, false);
                return;
            }
            geoCallback = cb;
            geoOrigin = origin;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            request.deny();
        }
    }

    // ---------- Camera / upload ----------

    Uri newCameraUri() {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "vinted_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/boltV");
            return getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        } catch (Exception e) {
            return null;
        }
    }

    void deleteCameraUri() {
        if (cameraUri != null) {
            try { getContentResolver().delete(cameraUri, null, null); } catch (Exception ignored) { }
            cameraUri = null;
        }
    }

    boolean hasContent(Uri u) {
        try {
            ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(u, "r");
            if (fd == null) return false;
            long size = fd.getStatSize();
            fd.close();
            return size > 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        if (req == REQ_FOLDER) {
            Picked cb = folderPicked;
            folderPicked = null;
            if (result != RESULT_OK || data == null || data.getData() == null || cb == null) return;
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                android.widget.Toast.makeText(this, R.string.mod_folder_failed, android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            cb.picked(u);
            return;
        }
        if (req == REQ_MOD_ZIP || req == REQ_MOD_DIR) {
            if (result != RESULT_OK || data == null || data.getData() == null) return;
            final Uri u = data.getData();
            final boolean dir = req == REQ_MOD_DIR;
            new Thread(new Runnable() {
                @Override public void run() {
                    final ModImport.Result r = dir ? ModImport.fromTree(MainActivity.this, u) : ModImport.fromZip(MainActivity.this, u);
                    ui.post(new Runnable() { @Override public void run() { if (settings != null) settings.imported(r); } });
                }
            }).start();
            return;
        }
        if (req != REQ_FILE) { super.onActivityResult(req, result, data); return; }
        if (fileCallback == null) return;
        Uri[] uris = null;
        if (result == RESULT_OK) {
            ArrayList<Uri> list = new ArrayList<Uri>();
            if (data != null) {
                ClipData clip = data.getClipData();
                if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) list.add(clip.getItemAt(i).getUri());
                else if (data.getData() != null) list.add(data.getData());
            }
            if (list.isEmpty() && cameraUri != null && hasContent(cameraUri)) {
                list.add(cameraUri);
                cameraUri = null; // keep the photo
            }
            if (!list.isEmpty()) uris = list.toArray(new Uri[0]);
        }
        deleteCameraUri();
        fileCallback.onReceiveValue(uris);
        fileCallback = null;
    }

    interface Picked { void picked(Uri u); }
    Picked folderPicked;

    /** The system folder picker (for a mod's "folder" setting); the folder stays writable. */
    void pickFolder(Picked cb) {
        folderPicked = cb;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, REQ_FOLDER); }
        catch (Exception e) { folderPicked = null; android.widget.Toast.makeText(this, R.string.mod_folder_failed, android.widget.Toast.LENGTH_SHORT).show(); }
    }

    /** The system file picker for a mod: a .zip file, or a folder. */
    void pickMod(boolean folder) {
        Intent i;
        if (folder) {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        } else {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        }
        try { startActivityForResult(i, folder ? REQ_MOD_DIR : REQ_MOD_ZIP); }
        catch (Exception e) { android.widget.Toast.makeText(this, R.string.mi_unreadable, android.widget.Toast.LENGTH_SHORT).show(); }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_LOCATION && geoCallback != null) {
            boolean ok = false;
            for (int r : results) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
            geoCallback.invoke(geoOrigin, ok, false);
            geoCallback = null;
        }
    }

    // ---------- Downloads (e.g. shipping labels) ----------

    void download(String url, String ua, String disposition, String mime) {
        if (!url.startsWith("http")) {
            toast(R.string.download_unsupported);
            return;
        }
        try {
            String name = URLUtil.guessFileName(url, disposition, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setMimeType(mime);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) r.addRequestHeader("Cookie", cookies);
            r.addRequestHeader("User-Agent", ua);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            toast(R.string.download_started);
        } catch (Exception e) {
            toast(R.string.download_unsupported);
        }
    }

    // ---------- Lifecycle ----------

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (shortcut(intent)) return;
        Uri data = intent.getData();
        if (!isVinted(data)) return;
        // A link or notification from outside: messages and notifications open on the Inbox tab
        settings.close();
        viewer.close();
        String p = data.getPath() == null ? "" : data.getPath();
        if ((p.startsWith("/inbox") || p.startsWith("/member/notifications")) && tab != 3) openTab(3);
        openLink(data.toString());
    }

    @Override
    public void onBackPressed() {
        if (viewer.visible()) { viewer.close(); return; }
        if (search.visible()) { search.hide(); return; }
        if (settingsFor != null) { // Back before the page from settings showed: back to the menu
            ui.removeCallbacks(settingsAway);
            settingsFor = null;
            pop();
            return;
        }
        if (settings.visible()) {
            if (!settings.back()) settings.close();
            return;
        }
        final Layer t = top(tab);
        // a mod's menu or sheet open on the page closes first (boltv.onBack); asked once at a time
        if (t != null && t.web != null && !backAsking) {
            backAsking = true;
            final WebView w = t.web;
            final boolean[] answered = {false};
            // a page busy for long doesn't hold Back up: without an answer soon, Back goes on
            final Runnable late = new Runnable() {
                @Override public void run() {
                    if (answered[0]) return;
                    answered[0] = true;
                    backAsking = false;
                    if (top(tab) == t && t.web == w) backPage(t);
                }
            };
            ui.postDelayed(late, 300);
            w.evaluateJavascript("window.__boltvBack?window.__boltvBack():0", new ValueCallback<String>() {
                @Override public void onReceiveValue(String v) {
                    if (answered[0]) return;
                    answered[0] = true;
                    ui.removeCallbacks(late);
                    backAsking = false;
                    if ("1".equals(v) || top(tab) != t || t.web != w) return;
                    backPage(t);
                }
            });
            return;
        }
        if (backAsking) return;
        backPage(t);
    }

    boolean backAsking;

    /** Back once nothing on the page itself wanted it. */
    void backPage(Layer t) {
        if (t != null && t.web != null && t.web.canGoBack()) { t.web.goBack(); return; }
        if (stacks[tab].size() > base(tab)) { pop(); return; }
        if (t == null && panelOf(tab) != null && panelOf(tab).back()) return;
        if (tab != 0) { openTab(0); return; } // like the official app: Back from another tab goes Home
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        for (int k = 0; k < 5; k++) {
            ArrayList<String> urls = new ArrayList<String>();
            for (Layer l : stacks[k]) {
                String u = l.web != null ? l.web.getUrl() : null;
                urls.add(u != null && u.startsWith("http") ? u : l.url);
            }
            out.putStringArrayList("stack_" + k, urls);
        }
        out.putInt("tab", tab);
        out.putBoolean("settings_open", settingsReopen || settings.visible());
        out.putBoolean("settings_vinted", settings.vinted);
    }

    @Override
    protected void onPause() {
        super.onPause();
        foreground = false;
        PageShots.capture(this, visibleWeb());
        if (web != null) web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        foreground = true;
        if (settings != null && settings.visible()) settings.rerender(); // e.g. back from a notification category
        showBadge(Notifier.counts(this, market)); // the latest the site or the background check saw
        readSiteCounts();
    }

    // ---------- Notifications and the Inbox badge ----------

    long siteCountsAt;

    /**
     * Reads the unread counts the site itself fetched on this page (inject.js keeps them, with the
     * headers it sent); no request of its own.
     */
    void readSiteCounts() {
        WebView web = anyVintedWeb();
        if (web == null) return;
        web.evaluateJavascript("(function(){var n=window.__boltvNet;return n&&n.t?{t:n.t,m:n.m,n:n.n,h:n.h}:null})()",
                new ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if (v == null || v.equals("null")) return;
                        try {
                            JSONObject o = new JSONObject(v);
                            if (o.optLong("t") == siteCountsAt) return;
                            siteCountsAt = o.optLong("t");
                            Notifier.fromSite(MainActivity.this, market, o.optInt("m"), o.optInt("n"), o.optJSONObject("h"));
                            showBadge(Notifier.counts(MainActivity.this, market));
                            askNotificationPermission(); // signed in: now it is worth asking
                        } catch (Exception ignored) { }
                    }
                });
    }

    void showBadge(int[] n) {
        int total = n[0] + n[1];
        inboxBadge.setText(total > 99 ? "99+" : String.valueOf(total));
        inboxBadge.setVisibility(total > 0 ? View.VISIBLE : View.GONE);
    }

    static final String SCHEME = "scheme", ICON_FOLLOWS = "icon_follows";

    /** The colour scheme (Settings → Colours), as an index into Schemes. */
    static int scheme(Context c) {
        SharedPreferences p = c.getSharedPreferences("settings", MODE_PRIVATE);
        String id = p.getString(SCHEME, p.getBoolean("site_colours", false) ? "vinted" : "boltv");
        for (int i = 0; i < Schemes.IDS.length; i++) if (Schemes.IDS[i].equals(id)) return i;
        return 0;
    }

    /** The accent colour of the chosen scheme. */
    static int accent(Context c) {
        return c.getColor(Schemes.ACCENT[scheme(c)]);
    }

    /**
     * Shows the scheme's launcher icon (or the boltV one when "Icon matches colours" is off): its
     * alias is enabled, the others disabled. Launchers drop a home-screen icon whose alias goes away.
     */
    static String wantedIcon(Context c) {
        SharedPreferences p = c.getSharedPreferences("settings", MODE_PRIVATE);
        return p.getBoolean(ICON_FOLLOWS, true) ? Schemes.ICON[scheme(c)] : ".MainActivity";
    }

    /** The launcher alias that is on now. */
    static String currentIcon(Context c) {
        PackageManager pm = c.getPackageManager();
        for (String alias : Schemes.ICON) {
            int st = pm.getComponentEnabledSetting(new android.content.ComponentName(c, Shell.class.getPackage().getName() + alias));
            if (st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    || (st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && alias.equals(".MainActivity"))) return alias;
        }
        return ".MainActivity";
    }

    /**
     * The icon choice takes effect when the user leaves boltV: Android closes the screens opened
     * through a launcher entry that is switched off, so doing it while boltV is in use would close it.
     */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!currentIcon(this).equals(wantedIcon(this))) applyIcon(this);
    }

    static void applyIcon(Context c) {
        String want = wantedIcon(c);
        PackageManager pm = c.getPackageManager();
        // the new one first, so the app always has a launcher entry
        setAlias(pm, c, want, true);
        for (String alias : new java.util.LinkedHashSet<String>(java.util.Arrays.asList(Schemes.ICON)))
            if (!alias.equals(want)) setAlias(pm, c, alias, false);
    }

    static void setAlias(PackageManager pm, Context c, String alias, boolean on) {
        android.content.ComponentName cn = new android.content.ComponentName(c, Shell.class.getPackage().getName() + alias);
        // .MainActivity is enabled in the manifest, the others are not
        int st = !on ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                : alias.equals(".MainActivity") ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        if (pm.getComponentEnabledSetting(cn) != st) pm.setComponentEnabledSetting(cn, st, PackageManager.DONT_KILL_APP);
    }

    /** Android 13+: asks once for the notification permission, only while notifications are on. */
    void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < 33 || !prefs.getBoolean("notifications", true)) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (prefs.getBoolean("asked_notify", false)) return;
        prefs.edit().putBoolean("asked_notify", true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }

    void clearNotificationsFor(String url) {
        Uri u = Uri.parse(url);
        String p = u.getPath() == null ? "" : u.getPath();
        if (p.startsWith("/inbox")) Notifier.clear(this, "c_");
        else if (p.startsWith("/member/notifications")) Notifier.clear(this, "n_");
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && !currentIcon(this).equals(wantedIcon(this))) applyIcon(this); // left with Back
        ui.removeCallbacksAndMessages(null);
        // Images of this session go unless the user keeps them (a crash is cleaned up on the next start)
        if (isFinishing()) {
            images.endSession();
            if (!prefs.getBoolean("keep_site_files", true)) {
                if (web != null) web.clearCache(true);
                site.clear();
            }
        }
        super.onDestroy();
    }

    /** Status and navigation bar icons as the theme sets them (light bars get dark icons). */
    void applySystemBars() {
        if (oled) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }
        int f = 0;
        if (getResources().getBoolean(R.bool.light_bars))
            f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(f);
    }

    void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    String hex(int colorRes) {
        return String.format(Locale.ROOT, "#%06X", col(colorRes) & 0xFFFFFF);
    }

    /** A native colour; with OLED black the dark grey surfaces become black (lines stay visible). */
    int col(int colorRes) {
        if (oled) {
            if (colorRes == R.color.page_bg || colorRes == R.color.bar_bg) return Color.BLACK;
            if (colorRes == R.color.gap) return 0xFF0C0C0C;
            if (colorRes == R.color.field || colorRes == R.color.skeleton) return 0xFF1C1C1C;
            if (colorRes == R.color.divider) return 0xFF262626;
        }
        return getColor(colorRes);
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
