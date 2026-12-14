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

    WebView web;
    ProfilePanel profile;
    BrowsePanel browse;
    /** The panel shown or last opened, and its tab. */
    Panel panel;
    int panelTab = -1;
    /** History index of the first page opened from a panel; Back there returns to the panel. */
    int panelIndex = -1;
    boolean panelPending;
    ProgressBar progress;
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
    final Runnable reveal = new Runnable() {
        @Override public void run() { web.setAlpha(1f); web.setVisibility(View.VISIBLE); }
    };

    ValueCallback<Uri[]> fileCallback;
    Uri cameraUri;
    GeolocationPermissions.Callback geoCallback;
    String geoOrigin;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        market = prefs.getString("market", defaultMarket());
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        accent = accent(this);
        inactive = getColor(R.color.nav_inactive);
        loadAssets();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        FrameLayout content = new FrameLayout(this);
        content.setBackgroundColor(getColor(R.color.page_bg));
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.page_bg));
        // Hidden until the first page is styled, so the unstyled site never flashes on cold start
        web.setVisibility(View.INVISIBLE);
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        profile = new ProfilePanel(this);
        browse = new BrowsePanel(this);
        content.addView(profile.view(), new FrameLayout.LayoutParams(-1, -1));
        content.addView(browse.view(), new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(false);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setVisibility(View.GONE);
        content.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(getColor(R.color.divider));
        root.addView(divider, new LinearLayout.LayoutParams(-1, 1));
        root.addView(buildNav(), new LinearLayout.LayoutParams(-1, dp(60)));

        setContentView(root);
        setupWebView();
        Notifier.schedule(this);
        ui.postDelayed(reveal, 4000); // safety net if the first page never commits

        if (saved == null || web.restoreState(saved) == null) {
            Uri data = getIntent().getData();
            web.loadUrl(isVinted(data) ? data.toString() : base() + "/");
            // First start in a region without its own Vinted site: ask once instead of leaving
            // the user on vinted.com's country chooser.
            if (!prefs.contains("market") && regionMarket() == null && !isVinted(data)) pickMarket();
        }
    }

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
        coreCss = readAsset("inject.css") + "\n" + readAsset("theme.css");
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
                        + ",notifications:" + jsString(getString(R.string.ch_notifications)) + "}")
                .replace("__DARK__", dark ? "true" : "false")
                .replace("__PINK__", prefs.getBoolean("site_colours", false) ? "false" : "true")
                .replace("__CONSENT__", prefs.getBoolean("reject_consent", true) ? "true" : "false")
                // last, so text inside styles and mods is never taken for a placeholder
                .replace("__CSS__", jsString(coreCss + Mods.css(mods, prefs)))
                .replace("__MODS__", Mods.js(mods, prefs));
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
        nav.setBackgroundColor(getColor(R.color.bar_bg));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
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
            item.addView(iconBox, new LinearLayout.LayoutParams(dp(48), dp(26)));

            TextView label = new TextView(this);
            label.setText(TAB_LABELS[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setPadding(0, dp(2), 0, 0);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));
            item.setContentDescription(getString(TAB_LABELS[i]));

            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openTab(idx); }
            });
            if (i == 0) {
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) { web.reload(); return true; }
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

    void openTab(int i) {
        panelIndex = -1;
        panelPending = false;
        profile.hide();
        browse.hide();
        if (TAB_PATHS[i] != null) {
            panel = null;
            panelTab = -1;
            web.loadUrl(base() + TAB_PATHS[i]);
            return;
        }
        panel = i == 1 ? browse : profile;
        panelTab = i;
        highlight(i);
        panel.show();
    }

    /** A row/tile of a panel: opens the page; Back from it returns to the panel. */
    void openFromPanel(String path) {
        if (panel != null) panel.hide();
        panelPending = true;
        web.loadUrl(path.startsWith("http") ? path : base() + path);
        highlight(panelTab);
    }

    /** The Browse search field: the site's catalog page with its search box focused. */
    void openSearch() {
        openFromPanel("/catalog");
        searchFocusPending = true;
    }
    boolean searchFocusPending;

    void highlight(int sel) {
        for (int i = 0; i < 5; i++) {
            int c = i == sel ? accent : inactive;
            tabIcons[i].setImageResource(i == sel ? TAB_ICONS_ON[i] : TAB_ICONS[i]);
            tabIcons[i].setImageTintList(ColorStateList.valueOf(c));
            tabTexts[i].setTextColor(c);
        }
    }

    void updateTabFor(String url) {
        Uri u = Uri.parse(url);
        if (!isVinted(u)) return;
        String p = u.getPath() == null ? "/" : u.getPath();
        int sel = -1;
        if (p.equals("/") || p.length() == 0) sel = 0;
        else if (p.startsWith("/catalog")) sel = 1;
        else if (p.startsWith("/items/new")) sel = 2;
        else if (p.startsWith("/inbox") || p.startsWith("/member/notifications")) sel = 3;
        else if (p.equals(prefs.getString("profile_" + market, "")) || p.startsWith("/settings")
                || p.startsWith("/member/items/favourite_list") || p.startsWith("/my_orders")) sel = 4;
        if (panel != null && (panel.visible() || (panelIndex >= 0 && web.copyBackForwardList().getCurrentIndex() >= panelIndex)))
            sel = panelTab;
        highlight(sel);
    }

    // ---------- Settings ----------

    void showSettings() {
        final boolean consent = prefs.getBoolean("reject_consent", true);
        final boolean thirdParty = prefs.getBoolean("third_party_cookies", true);
        final boolean external = prefs.getBoolean("external_links", false);
        final boolean notify = prefs.getBoolean("notifications", true);
        String[] items = {
                getString(R.string.set_market, "vinted." + market),
                getString(R.string.set_consent, getString(consent ? R.string.on : R.string.off)),
                getString(R.string.set_third_party, getString(thirdParty ? R.string.allowed : R.string.blocked)),
                getString(R.string.set_external, getString(external ? R.string.ext_browser : R.string.ext_app)),
                getString(R.string.set_notifications, notify
                        ? getString(R.string.notify_every, Notifier.minutes(this)) : getString(R.string.off)),
                getString(R.string.set_colours, getString(prefs.getBoolean("site_colours", false)
                        ? R.string.colours_site : R.string.colours_boltv)),
                getString(R.string.set_mods),
                getString(R.string.set_clear_cache),
                getString(R.string.set_clear_data),
                getString(R.string.set_about, BuildConfig.VERSION_NAME + (BuildConfig.DEBUG ? " (debug)" : "")),
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        switch (which) {
                            case 0: pickMarket(); return;
                            case 1:
                                prefs.edit().putBoolean("reject_consent", !consent).apply();
                                updateInjectJs();
                                break;
                            case 2:
                                prefs.edit().putBoolean("third_party_cookies", !thirdParty).apply();
                                CookieManager.getInstance().setAcceptThirdPartyCookies(web, !thirdParty);
                                break;
                            case 3:
                                prefs.edit().putBoolean("external_links", !external).apply();
                                break;
                            case 4: pickNotifications(); return;
                            case 5:
                                prefs.edit().putBoolean("site_colours", !prefs.getBoolean("site_colours", false)).apply();
                                recreate(); // native colours are read once; the page keeps its state in the WebView cache
                                return;
                            case 6: pickMods(); return;
                            case 7:
                                web.clearCache(true);
                                toast(R.string.cache_cleared);
                                break;
                            case 8: confirmClearData(); return;
                            case 9: return;
                        }
                        showSettings();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    /** Turns mods on and off (docs/MODS.md); the page reloads with the new set. */
    void pickMods() {
        final java.util.List<Mods.Mod> mods = Mods.all(this);
        final String[] labels = new String[mods.size()];
        final boolean[] on = new boolean[mods.size()];
        for (int i = 0; i < labels.length; i++) {
            Mods.Mod m = mods.get(i);
            labels[i] = m.name + (m.builtIn ? "" : " " + getString(R.string.mod_user))
                    + (m.description.length() > 0 ? "\n" + m.description : "");
            on[i] = Mods.enabled(prefs, m);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.set_mods)
                .setMultiChoiceItems(labels, on, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(final DialogInterface d, final int which, boolean checked) {
                        final Mods.Mod m = mods.get(which);
                        if (checked && !m.builtIn && !prefs.getBoolean("mod_ok_" + m.id, false)) {
                            // Mods added from storage run with the signed-in site's rights: make sure first
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle(m.name)
                                    .setMessage(R.string.mod_warning)
                                    .setPositiveButton(R.string.mod_turn_on, new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface w, int b) {
                                            prefs.edit().putBoolean("mod_ok_" + m.id, true)
                                                    .putBoolean("mod_" + m.id, true).apply();
                                        }
                                    })
                                    .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface w, int b) {
                                            ((AlertDialog) d).getListView().setItemChecked(which, false);
                                        }
                                    })
                                    .setCancelable(false)
                                    .show();
                            return;
                        }
                        prefs.edit().putBoolean("mod_" + m.id, checked).apply();
                    }
                })
                .setPositiveButton(R.string.apply, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        updateInjectJs();
                        web.reload();
                    }
                })
                .show();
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
                        if (MARKETS[which].equals(market)) return;
                        market = MARKETS[which];
                        prefs.edit().putString("market", market).apply();
                        web.clearHistory();
                        web.loadUrl(base() + "/");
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
                        web.clearHistory();
                        SharedPreferences.Editor e = prefs.edit();
                        for (String k : prefs.getAll().keySet()) if (k.startsWith("profile_")) e.remove(k);
                        e.apply();
                        toast(R.string.data_cleared);
                        web.loadUrl(base() + "/");
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ---------- WebView ----------

    void setupWebView() {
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

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, prefs.getBoolean("third_party_cookies", true));

        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String disposition, String mime, long len) {
                download(url, ua, disposition, mime);
            }
        });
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
        it.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", getColor(R.color.bar_bg));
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
                        && !keepInApp(host) && prefs.getBoolean("external_links", false)) {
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
            return null;
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap favicon) {
            progress.setVisibility(View.VISIBLE);
        }

        @Override
        public void onPageCommitVisible(final WebView v, String url) {
            if (!isVinted(Uri.parse(url))) { reveal.run(); return; }
            // The next frame would show the new, unstyled page: hide until the CSS is in
            v.setAlpha(0f);
            ui.removeCallbacks(reveal);
            ui.postDelayed(reveal, 800);
            v.evaluateJavascript(injectJs, new ValueCallback<String>() {
                @Override public void onReceiveValue(String ignored) {
                    v.postVisualStateCallback(0, new WebView.VisualStateCallback() {
                        @Override public void onComplete(long id) {
                            ui.removeCallbacks(reveal);
                            reveal.run();
                        }
                    });
                }
            });
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            progress.setVisibility(View.GONE);
            injectNow(v, url);
            if (isVinted(Uri.parse(url))) browse.maybeCapture(v);
            ui.removeCallbacks(readCounts);
            ui.postDelayed(readCounts, 3000);
            if (searchFocusPending && Uri.parse(url).getPath() != null && Uri.parse(url).getPath().startsWith("/catalog")) {
                searchFocusPending = false;
                v.evaluateJavascript("(function(){var i=document.querySelectorAll('[data-testid=search-text--input]');"
                        + "for(var k=0;k<i.length;k++)if(i[k].offsetWidth){i[k].focus();return 1}return 0})()", null);
            }
            CookieManager.getInstance().flush();
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            followMarket(url);
            if (panelPending) {
                panelPending = false;
                panelIndex = v.copyBackForwardList().getCurrentIndex();
            }
            updateTabFor(url);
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
            reveal.run();
        }
    }

    class Chrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView v, int p) {
            progress.setProgress(p);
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
        Uri data = intent.getData();
        if (!isVinted(data)) return;
        // A link or notification from outside: the page goes on top of any open panel
        panelIndex = -1;
        panelPending = false;
        profile.hide();
        browse.hide();
        panel = null;
        panelTab = -1;
        web.loadUrl(data.toString());
    }

    @Override
    public void onBackPressed() {
        if (panel != null && panel.visible()) {
            if (panel.back()) return;
            panel.hide();
            panel = null;
            updateTabFor(web.getUrl() == null ? base() : web.getUrl());
            return;
        }
        if (panel != null && panelIndex >= 0 && web.copyBackForwardList().getCurrentIndex() <= panelIndex) {
            panelIndex = -1;
            if (web.canGoBack()) web.goBack(); // the page under the panel is where the user came from
            panel.view().setVisibility(View.VISIBLE); // as it was, e.g. the same category level
            highlight(panelTab);
            return;
        }
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        foreground = false;
        web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        foreground = true;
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
        String url = web.getUrl();
        if (url == null || !isVinted(Uri.parse(url))) return;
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

    /** Android 13+: asks once for the notification permission, only while notifications are on. */
    /** The accent colour: boltV pink, or the site's own teal if chosen in settings. */
    static int accent(Context c) {
        boolean site = c.getSharedPreferences("settings", MODE_PRIVATE).getBoolean("site_colours", false);
        return c.getColor(site ? R.color.accent_site : R.color.accent);
    }

    void pickNotifications() {
        final int[] mins = Notifier.MINUTES;
        String[] items = new String[mins.length + 1];
        items[0] = getString(R.string.off);
        int sel = 0;
        for (int i = 0; i < mins.length; i++) {
            items[i + 1] = getString(R.string.notify_every, mins[i]);
            if (prefs.getBoolean("notifications", true) && mins[i] == Notifier.minutes(this)) sel = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.notify_title)
                .setSingleChoiceItems(items, sel, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        SharedPreferences.Editor ed = prefs.edit().putBoolean("notifications", which > 0);
                        if (which > 0) ed.putInt("notify_minutes", mins[which - 1]);
                        ed.apply();
                        Notifier.schedule(MainActivity.this);
                        if (which > 0) askNotificationPermission();
                        d.dismiss();
                        showSettings();
                    }
                })
                .show();
    }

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
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    String hex(int colorRes) {
        return String.format(Locale.ROOT, "#%06X", getColor(colorRes) & 0xFFFFFF);
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
