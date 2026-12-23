// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

/**
 * boltV's own settings as a native page in the style of the Profile menu: sections, switches for
 * on/off settings and sub-pages with radio rows for choices. Opened from Profile → boltV settings
 * (or a long-press on the Profile tab); Back leaves a sub-page first, then the page.
 */
final class SettingsPanel {
    static final String SOURCE = "https://github.com/LuminoOwO/boltV";

    final MainActivity a;
    final LinearLayout view;
    final TextView title;
    final ScrollView mainPage, subPage;
    final LinearLayout mainCol, subCol;
    final int text, muted;
    /** Mods changed: the page reloads with the new set when settings close. */
    boolean modsChanged;
    /** Which main page is open: the account's Settings menu (as in the app) or boltV's own settings. */
    boolean vinted;

    /** Open sub-pages, innermost last; each rebuilds itself when shown again. */
    static final class Sub {
        final String title;
        final Runnable build;
        int scroll;
        Sub(String t, Runnable b) { title = t; build = b; }
    }
    final java.util.ArrayList<Sub> subs = new java.util.ArrayList<Sub>();

    SettingsPanel(MainActivity act) {
        a = act;
        text = a.getColor(R.color.text);
        muted = a.getColor(R.color.nav_inactive);
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(a.col(R.color.page_bg));
        view.setVisibility(View.GONE);
        view.setClickable(true); // nothing underneath reacts to touches

        // Top bar: back arrow and title, like the site's own settings pages
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, a.dp(16), 0);
        ImageView back = new ImageView(a);
        back.setImageResource(R.drawable.ic_back);
        back.setImageTintList(ColorStateList.valueOf(text));
        back.setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10));
        back.setBackgroundResource(ripple(true));
        back.setContentDescription(a.getString(R.string.back));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (!back()) close(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(a.dp(44), a.dp(44)));
        title = label(a.getString(R.string.settings), 18, text);
        Ui.font(title, Ui.MEDIUM);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(a.dp(16), 0, 0, 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        view.addView(bar, new LinearLayout.LayoutParams(-1, a.dp(56)));
        View line = new View(a);
        line.setBackgroundColor(a.col(R.color.divider));
        view.addView(line, new LinearLayout.LayoutParams(-1, 1));

        FrameLayout pages = new FrameLayout(a);
        mainPage = new ScrollView(a);
        mainCol = column();
        mainPage.addView(mainCol);
        mainPage.setFillViewport(true); // the Settings menu fills the rest with the dark band
        subPage = new ScrollView(a);
        subCol = column();
        subPage.addView(subCol);
        subPage.setVisibility(View.GONE);
        pages.addView(mainPage, new FrameLayout.LayoutParams(-1, -1));
        pages.addView(subPage, new FrameLayout.LayoutParams(-1, -1));
        view.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    View view() { return view; }

    boolean visible() { return view.getVisibility() == View.VISIBLE; }

    void show() {
        show(false);
    }

    /** Opens the Settings menu (vinted) or boltV's settings, on their main page. */
    void show(boolean vintedMenu) {
        vinted = vintedMenu;
        subs.clear();
        build();
        subPage.setVisibility(View.GONE);
        mainPage.setVisibility(View.VISIBLE);
        mainPage.scrollTo(0, 0);
        title.setText(mainTitle());
        view.setAlpha(1f);
        view.setVisibility(View.VISIBLE);
    }

    int mainTitle() { return vinted ? R.string.p_settings : R.string.settings; }

    /** Back from a site page opened here: the menu shows again as it was left. */
    void reshow() {
        view.animate().cancel();
        if (visible() && view.getAlpha() == 1f) return; // still up: the page never showed
        view.setVisibility(View.VISIBLE);
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(150).start();
    }

    /** Opens a site page; Back on it returns here. */
    void openSite(String path) {
        a.pushFromSettings(path);
    }

    /** Back inside settings: one sub-page up. False on the main page. */
    boolean back() {
        if (subs.isEmpty()) return false;
        subs.remove(subs.size() - 1);
        if (subs.isEmpty()) {
            subPage.setVisibility(View.GONE);
            mainPage.setVisibility(View.VISIBLE);
            title.setText(mainTitle());
            build();
        } else {
            render(true);
        }
        return true;
    }

    /** Opens a sub-page built by build (also when it is shown again after Back or a change). */
    void go(String titleText, Runnable build) {
        if (!subs.isEmpty()) subs.get(subs.size() - 1).scroll = subPage.getScrollY();
        subs.add(new Sub(titleText, build));
        render(false);
    }

    /** Rebuilds the open sub-page (after a change), keeping its scroll position. */
    void rerender() {
        if (subs.isEmpty()) { build(); return; }
        subs.get(subs.size() - 1).scroll = subPage.getScrollY();
        render(true);
    }

    void render(boolean keepScroll) {
        final Sub top = subs.get(subs.size() - 1);
        subCol.removeAllViews();
        title.setText(top.title);
        top.build.run();
        Ui.apply(subCol);
        mainPage.setVisibility(View.GONE);
        subPage.setVisibility(View.VISIBLE);
        final int y = keepScroll ? top.scroll : 0;
        subPage.post(new Runnable() { @Override public void run() { subPage.scrollTo(0, y); } });
    }

    /** Leaves settings; applies changes that need a reload. */
    /** Set while a site page opens from here: the menu stays up until that page shows. */
    boolean keep;

    /** The site page opened from here shows: the menu fades away over it. */
    void fadeAway() {
        if (!visible()) return;
        view.animate().cancel();
        view.animate().alpha(0f).setDuration(150).withEndAction(new Runnable() {
            @Override public void run() { close(); view.setAlpha(1f); }
        }).start();
    }

    void close() {
        if (!visible() || keep) return;
        view.setVisibility(View.GONE);
        if (modsChanged) {
            modsChanged = false;
            a.updateInjectJs();
            a.forEachWeb(new android.webkit.ValueCallback<android.webkit.WebView>() {
                @Override public void onReceiveValue(android.webkit.WebView w) { w.reload(); }
            });
        }
    }

    SharedPreferences prefs() { return a.prefs; }

    // ---------- The main page ----------

    void build() {
        mainCol.removeAllViews();
        if (vinted) vintedMenu(); else appSettings();
        Ui.apply(mainCol);
    }

    /** The account's Settings menu, in the official app's order. Rows open the site's settings pages. */
    void vintedMenu() {
        LinearLayout c = mainCol;
        site(c, R.string.v_profile, "/settings/profile");
        site(c, R.string.v_account, "/settings/account");
        site(c, R.string.v_payments, "/settings/payments");
        site(c, R.string.v_postage, "/settings/shipping");
        site(c, R.string.v_security, "/settings/security");
        section(c, R.string.s_notifications, false);
        nav(c, a.getString(R.string.v_push), null, new Runnable() { @Override public void run() { pushPage(); } });
        site(c, R.string.v_email, "/settings/subscriptions");
        section(c, a.getString(R.string.v_language_head), false);
        nav(c, a.getString(R.string.v_language), siteLanguage(), new Runnable() {
            @Override public void run() { openSite("/settings/profile#boltv-language"); }
        });
        section(c, (String) null, false);
        nav(c, a.getString(R.string.v_dark), a.getString(darkTitle()), new Runnable() { @Override public void run() { darkPage(); } });
        section(c, (String) null, false);
        site(c, R.string.v_privacy, "/settings/privacy");
        section(c, (String) null, false);
        View out = nav(c, a.getString(R.string.v_logout), null, new Runnable() {
            @Override public void run() { confirmLogOut(); }
        });
        ((LinearLayout) out).removeViewAt(((LinearLayout) out).getChildCount() - 1); // no chevron, as in the app
        line(c);
        TextView ver = label(a.getString(R.string.v_version, BuildConfig.VERSION_NAME), 16, muted);
        Ui.font(ver, Ui.REGULAR);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(24));
        ver.setBackgroundColor(a.col(R.color.gap));
        c.addView(ver, new LinearLayout.LayoutParams(-1, -2));
        View rest = new View(a);
        rest.setBackgroundColor(a.col(R.color.gap));
        c.addView(rest, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    /** The site's language ("EN"), as the Profile page last saw it. */
    String siteLanguage() {
        try {
            String l = new org.json.JSONObject(prefs().getString("menu_" + a.market, "{}")).optString("__lang", "");
            return l.length() >= 2 ? l.substring(0, 2).toUpperCase(java.util.Locale.ROOT) : null;
        } catch (Exception e) { return null; }
    }

    void site(LinearLayout col, int titleRes, final String path) {
        nav(col, a.getString(titleRes), null, new Runnable() { @Override public void run() { openSite(path); } });
    }

    void confirmLogOut() {
        new AlertDialog.Builder(a)
                .setMessage(R.string.v_logout_q)
                .setPositiveButton(R.string.v_logout, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { a.logOut(); }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    static final String[] DARK = {"on", "off", "system"};
    static final int[] DARK_TITLES = {R.string.dark_on, R.string.dark_off, R.string.dark_system};

    int darkTitle() {
        String m = prefs().getString(MainActivity.DARK_MODE, "system");
        for (int i = 0; i < DARK.length; i++) if (DARK[i].equals(m)) return DARK_TITLES[i];
        return R.string.dark_system;
    }

    void darkPage() {
        go(a.getString(R.string.v_dark), new Runnable() {
            @Override public void run() {
                String cur = prefs().getString(MainActivity.DARK_MODE, "system");
                for (int i = 0; i < DARK.length; i++) {
                    final String m = DARK[i];
                    radio(subCol, a.getString(DARK_TITLES[i]), null, 0, m.equals(cur), new Runnable() {
                        @Override public void run() {
                            if (m.equals(prefs().getString(MainActivity.DARK_MODE, "system"))) return;
                            prefs().edit().putString(MainActivity.DARK_MODE, m).apply();
                            if (a.wouldBeDark() == a.dark) { rerender(); return; }
                            a.settingsReopen = true;
                            a.recreate(); // colours are read once; the menu opens again after the restart
                        }
                    });
                }
                info(subCol, a.getString(R.string.dark_info));
            }
        });
    }

    void pushPage() {
        go(a.getString(R.string.v_push), new Runnable() { @Override public void run() { notifyRows(subCol); categoryRows(subCol); } });
    }

    /** boltV's background check for messages and notifications (the website has no push). */
    void notifyRows(final LinearLayout col) {
        final SharedPreferences p = prefs();
        toggle(col, R.string.s_notify, R.string.s_notify_sub, "notifications", true, new Runnable() {
            @Override public void run() {
                Notifier.schedule(a);
                if (p.getBoolean("notifications", true)) a.askNotificationPermission();
                rerender();
            }
        });
        View every = nav(col, a.getString(R.string.s_every), a.getString(R.string.minutes, Notifier.minutes(a)), new Runnable() {
            @Override public void run() { intervalPage(); }
        });
        setEnabled(every, p.getBoolean("notifications", true));
        nav(col, a.getString(R.string.s_android_notify), a.getString(R.string.s_android_notify_sub), new Runnable() {
            @Override public void run() {
                Intent it = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
                try { a.startActivity(it); } catch (Exception e) { a.toast(R.string.no_app); }
            }
        });
    }

    /** The official app's notification categories, each an Android channel: On/Off, tap for its settings. */
    void categoryRows(LinearLayout col) {
        Notifier.createChannels(a);
        android.app.NotificationManager nm = (android.app.NotificationManager) a.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        boolean all = prefs().getBoolean("notifications", true) && nm.areNotificationsEnabled();
        section(col, R.string.s_categories, false);
        for (Object[] ch : Notifier.CHANNELS) {
            final String id = (String) ch[0];
            android.app.NotificationChannel c = nm.getNotificationChannel(id);
            boolean on = all && c != null && c.getImportance() != android.app.NotificationManager.IMPORTANCE_NONE;
            View row = nav(col, a.getString((Integer) ch[1]), a.getString(on ? R.string.on : R.string.off), new Runnable() {
                @Override public void run() {
                    Intent it = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName())
                            .putExtra(Settings.EXTRA_CHANNEL_ID, id);
                    try { a.startActivity(it); } catch (Exception e) { a.toast(R.string.no_app); }
                }
            });
            setEnabled(row, prefs().getBoolean("notifications", true));
        }
        info(col, a.getString(R.string.s_categories_info));
    }

    /** boltV's own settings. */
    void appSettings() {
        final SharedPreferences p = prefs();

        section(mainCol, R.string.s_vinted, true);
        nav(mainCol, a.getString(R.string.s_market), "vinted." + a.market, new Runnable() {
            @Override public void run() { marketPage(); }
        });

        section(mainCol, R.string.s_privacy, false);
        toggle(mainCol, R.string.s_consent, R.string.s_consent_sub, "reject_consent", true, new Runnable() {
            @Override public void run() { a.updateInjectJs(); }
        });
        toggle(mainCol, R.string.s_third_party, R.string.s_third_party_sub, "third_party_cookies", true, new Runnable() {
            @Override public void run() {
                a.forEachWeb(new android.webkit.ValueCallback<android.webkit.WebView>() {
                    @Override public void onReceiveValue(android.webkit.WebView w) {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(w, p.getBoolean("third_party_cookies", true));
                    }
                });
            }
        });
        toggle(mainCol, R.string.s_external, R.string.s_external_sub, "external_links", true, null);
        toggle(mainCol, R.string.s_swipe, R.string.s_swipe_sub, "tab_swipe", false, new Runnable() {
            @Override public void run() { a.updateInjectJs(); modsChanged = true; }
        });

        section(mainCol, R.string.s_notifications, false);
        notifyRows(mainCol);

        section(mainCol, R.string.s_appearance, false);
        nav(mainCol, a.getString(R.string.s_colours), Schemes.NAMES[MainActivity.scheme(a)],
                new Runnable() { @Override public void run() { coloursPage(); } });
        toggle(mainCol, R.string.s_oled, R.string.s_oled_sub, MainActivity.OLED, false, new Runnable() {
            @Override public void run() {
                if (!a.dark) return; // takes effect when boltV is dark
                a.settingsReopen = true;
                a.recreate(); // colours are read once; settings open again after the restart
            }
        });
        info(mainCol, a.getString(R.string.s_dark_info));

        section(mainCol, R.string.set_mods, false);
        List<Mods.Mod> mods = Mods.all(a);
        for (final Mods.Mod m : mods) if (!m.permanent) modRow(mainCol, m);
        nav(mainCol, a.getString(R.string.mi_zip), a.getString(R.string.mi_zip_sub), new Runnable() {
            @Override public void run() { a.pickMod(false); }
        });
        nav(mainCol, a.getString(R.string.mi_dir), a.getString(R.string.mi_dir_sub), new Runnable() {
            @Override public void run() { a.pickMod(true); }
        });
        info(mainCol, a.getString(R.string.s_mods_info));

        section(mainCol, R.string.s_speed, false);
        nav(mainCol, a.getString(R.string.s_photos), photoModeTitle(), new Runnable() {
            @Override public void run() { photosPage(); }
        });
        toggle(mainCol, R.string.s_keep_site, R.string.s_keep_site_sub, "keep_site_files", true, null);
        nav(mainCol, a.getString(R.string.s_site_limit), a.getString(R.string.s_mb, prefs().getInt(SiteFiles.LIMIT, SiteFiles.DEFAULT_MB)), new Runnable() {
            @Override public void run() { siteFilesPage(); }
        });
        toggle(mainCol, R.string.s_preload, R.string.s_preload_sub, "preload", true, new Runnable() {
            @Override public void run() { a.updateInjectJs(); }
        });
        final View clear = nav(mainCol, a.getString(R.string.set_clear_cache), a.getString(R.string.s_clear_cache_sub), new Runnable() {
            @Override public void run() {
                a.web.clearCache(true);
                a.images.clearAll();
                a.site.clear();
                a.toast(R.string.cache_cleared);
                build();
            }
        });
        showCacheSize(clear);
        nav(mainCol, a.getString(R.string.set_clear_data), a.getString(R.string.s_clear_data_sub), new Runnable() {
            @Override public void run() { a.confirmClearData(); }
        });

        section(mainCol, R.string.s_about, false);
        nav(mainCol, a.getString(R.string.s_version), BuildConfig.VERSION_NAME + (BuildConfig.DEBUG ? " (debug)" : ""), null);
        toggle(mainCol, R.string.s_updates, R.string.s_updates_sub, Updates.PREF, false, new Runnable() {
            @Override public void run() { if (p.getBoolean(Updates.PREF, false)) Updates.check(a, true); }
        });
        if (Updates.available(a) != null) {
            nav(mainCol, a.getString(R.string.s_update_ready, Updates.available(a)), a.getString(R.string.s_update_ready_sub), new Runnable() {
                @Override public void run() { a.openExternal(Uri.parse(SOURCE + "/releases/latest")); }
            });
        }
        nav(mainCol, a.getString(R.string.s_source), "github.com/LuminoOwO/boltV", new Runnable() {
            @Override public void run() { a.openExternal(Uri.parse(SOURCE)); }
        });
        nav(mainCol, a.getString(R.string.s_license), "GPL-3.0-or-later", new Runnable() {
            @Override public void run() { a.openExternal(Uri.parse(SOURCE + "/blob/main/LICENSE")); }
        });
        info(mainCol, a.getString(R.string.s_unofficial));
        mainCol.addView(new View(a), new LinearLayout.LayoutParams(-1, a.dp(24)));
    }

    String photoModeTitle() {
        String m = a.images.mode();
        if (m.equals("keep")) return a.getString(R.string.s_photos_keep_short, prefs().getInt(ImageCache.LIMIT, ImageCache.DEFAULT_MB));
        return a.getString(m.equals("off") ? R.string.s_photos_off : R.string.s_photos_session);
    }

    void photosPage() {
        go(a.getString(R.string.s_photos), new Runnable() {
            @Override public void run() {
                info(subCol, a.getString(R.string.s_photos_info));
                String cur = a.images.mode();
                String[] modes = {"session", "keep", "off"};
                int[] titles = {R.string.s_photos_session, R.string.s_photos_keep, R.string.s_photos_off};
                int[] subs = {R.string.s_photos_session_sub, R.string.s_photos_keep_sub, R.string.s_photos_off_sub};
                for (int i = 0; i < 3; i++) {
                    final String md = modes[i];
                    radio(subCol, a.getString(titles[i]), a.getString(subs[i]), 0, md.equals(cur), new Runnable() {
                        @Override public void run() {
                            prefs().edit().putString(ImageCache.MODE, md).apply();
                            if (!md.equals("keep")) ImageCache.clear(a.images.keep);
                            rerender();
                        }
                    });
                }
                if (cur.equals("keep")) {
                    section(subCol, R.string.s_photos_limit, false);
                    final int lim = prefs().getInt(ImageCache.LIMIT, ImageCache.DEFAULT_MB);
                    int[] sizes = {100, 250, 500, 1000};
                    boolean custom = true;
                    for (final int mb : sizes) {
                        if (mb == lim) custom = false;
                        radio(subCol, a.getString(R.string.s_mb, mb), null, 0, mb == lim, new Runnable() {
                            @Override public void run() {
                                prefs().edit().putInt(ImageCache.LIMIT, mb).apply();
                                rerender();
                            }
                        });
                    }
                    radio(subCol, custom ? a.getString(R.string.s_mb, lim) : a.getString(R.string.s_custom),
                            custom ? a.getString(R.string.s_custom) : null, 0, custom, new Runnable() {
                        @Override public void run() {
                            askNumber(a.getString(R.string.s_photos_limit), "MB", lim, 20, 50000, new IntPick() {
                                @Override public void pick(int v) {
                                    prefs().edit().putInt(ImageCache.LIMIT, v).apply();
                                    rerender();
                                }
                            });
                        }
                    });
                }
            }
        });
    }

    /** How much space the site's kept scripts, styles, fonts and icons may use (SiteFiles). */
    void siteFilesPage() {
        go(a.getString(R.string.s_site_limit), new Runnable() {
            @Override public void run() {
                info(subCol, a.getString(R.string.s_site_limit_info));
                final int lim = prefs().getInt(SiteFiles.LIMIT, SiteFiles.DEFAULT_MB);
                boolean custom = true;
                for (final int mb : new int[]{50, 100, 250}) {
                    if (mb == lim) custom = false;
                    radio(subCol, a.getString(R.string.s_mb, mb), null, 0, mb == lim, new Runnable() {
                        @Override public void run() { prefs().edit().putInt(SiteFiles.LIMIT, mb).apply(); rerender(); }
                    });
                }
                radio(subCol, custom ? a.getString(R.string.s_mb, lim) : a.getString(R.string.s_custom),
                        custom ? a.getString(R.string.s_custom) : null, 0, custom, new Runnable() {
                    @Override public void run() {
                        askNumber(a.getString(R.string.s_site_limit), "MB", lim, 20, 2000, new IntPick() {
                            @Override public void pick(int v) { prefs().edit().putInt(SiteFiles.LIMIT, v).apply(); rerender(); }
                        });
                    }
                });
            }
        });
    }

    /** Fills in the space used by photos and site files (counted off the main thread). */
    void showCacheSize(final View row) {
        final java.io.File webCache = new java.io.File(a.getCacheDir(), "WebView");
        new Thread(new Runnable() {
            @Override public void run() {
                final long photos = a.images.size(), site = du(webCache) + a.site.size();
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        TextView sub = (TextView) ((LinearLayout) ((LinearLayout) row).getChildAt(0)).getChildAt(1);
                        sub.setText(a.getString(R.string.s_cache_size, mb(photos), mb(site)));
                    }
                });
            }
        }).start();
    }

    static long du(java.io.File f) {
        if (f.isFile()) return f.length();
        long n = 0;
        java.io.File[] fs = f.listFiles();
        if (fs != null) for (java.io.File x : fs) n += du(x);
        return n;
    }

    static String mb(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }

    void modRow(LinearLayout col, final Mods.Mod m) {
        final SharedPreferences p = prefs();
        String name = m.name + (m.builtIn ? "" : " " + a.getString(R.string.mod_user));
        if (m.settings != null || !m.builtIn) {
            // Mods with settings get a page of their own (with the on/off switch on it)
            nav(col, name, a.getString(Mods.enabled(p, m) ? R.string.mod_on : R.string.mod_off) + " · " + m.description,
                    new Runnable() { @Override public void run() { new ModPage(SettingsPanel.this, m).open(); } });
            return;
        }
        final Ui.Toggle sw = newToggle();
        View r = switchRow(col, name, m.description, sw, Mods.enabled(p, m));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                setMod(m, !sw.isChecked(), new Runnable() {
                    @Override public void run() { sw.setChecked(Mods.enabled(p, m)); }
                });
            }
        });
    }

    /** A mod was picked in the file picker: add it and show the list again. */
    void imported(ModImport.Result r) {
        if (r.error != null) {
            new AlertDialog.Builder(a).setMessage(r.error).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        if (r.replaced) {
            modsChanged = true; // it may be on: the pages reload with the new files
            prefs().edit().remove("mod_ok_user-" + r.id).apply();
        }
        android.widget.Toast.makeText(a, a.getString(r.replaced ? R.string.mi_replaced : R.string.mi_added, r.name),
                android.widget.Toast.LENGTH_LONG).show();
        rerender();
    }

    /** Turns a mod on or off; mods added from storage are confirmed once first. after runs when done. */
    void setMod(final Mods.Mod m, final boolean on, final Runnable after) {
        final SharedPreferences p = prefs();
        if (on && !m.builtIn && !p.getBoolean("mod_ok_" + m.id, false)) {
            // Mods added from storage run with the signed-in site's rights: make sure first
            new AlertDialog.Builder(a)
                    .setTitle(m.name)
                    .setMessage(R.string.mod_warning)
                    .setPositiveButton(R.string.mod_turn_on, new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            p.edit().putBoolean("mod_ok_" + m.id, true).putBoolean("mod_" + m.id, true).apply();
                            modsChanged = true;
                            after.run();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        p.edit().putBoolean("mod_" + m.id, on).apply();
        modsChanged = true;
        if (FavStore.MOD.equals(m.id)) FavJob.schedule(a);
        if (OfficialPush.MOD.equals(m.id)) {
            OfficialPush.apply(a);
            if (on) OfficialPush.ask(a); // notification access is asked for only here, when the mod is turned on
        }
        after.run();
    }

    // ---------- Sub-pages ----------

    void marketPage() {
        go(a.getString(R.string.s_market), new Runnable() { @Override public void run() { marketRows(); } });
    }

    void marketRows() {
        info(subCol, a.getString(R.string.s_market_info));
        for (int i = 0; i < MainActivity.MARKETS.length; i++) {
            final String m = MainActivity.MARKETS[i];
            radio(subCol, "vinted." + m, null, 0, m.equals(a.market), new Runnable() {
                @Override public void run() {
                    a.changeMarket(m);
                    back();
                }
            });
        }
    }

    void intervalPage() {
        go(a.getString(R.string.s_every), new Runnable() { @Override public void run() { intervalRows(); } });
    }

    void intervalRows() {
        info(subCol, a.getString(R.string.s_every_info));
        for (final int min : Notifier.MINUTES) {
            radio(subCol, a.getString(R.string.minutes, min),
                    min == Notifier.DEFAULT_MINUTES ? a.getString(R.string.s_recommended) : null, 0,
                    min == Notifier.minutes(a), new Runnable() {
                @Override public void run() {
                    prefs().edit().putInt("notify_minutes", min).apply();
                    Notifier.schedule(a);
                    back();
                }
            });
        }
    }

    void coloursPage() {
        go(a.getString(R.string.s_colours), new Runnable() { @Override public void run() { coloursRows(); } });
    }

    void coloursRows() {
        toggle(subCol, R.string.s_icon_follows, R.string.s_icon_follows_sub, MainActivity.ICON_FOLLOWS, true, null);
        section(subCol, R.string.s_schemes, false);
        final int cur = MainActivity.scheme(a);
        for (int i = 0; i < Schemes.IDS.length; i++) {
            final int k = i;
            String sub = Schemes.IDS[i].equals("boltv") ? a.getString(R.string.s_colours_boltv_sub)
                    : Schemes.IDS[i].equals("vinted") ? a.getString(R.string.s_colours_site_sub) : null;
            radio(subCol, Schemes.NAMES[i], sub, a.getColor(Schemes.ACCENT[i]), i == cur, new Runnable() {
                @Override public void run() { setScheme(k); }
            });
        }
    }

    void setScheme(int k) {
        if (k == MainActivity.scheme(a)) { back(); return; }
        prefs().edit().putString(MainActivity.SCHEME, Schemes.IDS[k]).remove("site_colours").apply();
        a.settingsReopen = true;
        a.recreate(); // native colours are read once; settings open again after the restart
    }

    // ---------- Building blocks ----------

    LinearLayout column() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    TextView label(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    int ripple(boolean borderless) {
        TypedValue v = new TypedValue();
        a.getTheme().resolveAttribute(borderless ? android.R.attr.selectableItemBackgroundBorderless
                : android.R.attr.selectableItemBackground, v, true);
        return v.resourceId;
    }

    /** A grey gap with the section name, like the site's settings groups. */
    void section(LinearLayout col, int nameRes, boolean firstOnPage) {
        section(col, a.getString(nameRes), firstOnPage);
    }

    /** As in the app: a dark band between groups, then the group's name in small grey text. */
    void section(LinearLayout col, String name, boolean firstOnPage) {
        if (!firstOnPage && col.getChildCount() > 0) gapBand(col);
        if (name == null || name.length() == 0) return;
        TextView t = label(name, 14, muted);
        Ui.font(t, Ui.REGULAR);
        t.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(4));
        col.addView(t);
    }

    /** A dark band between groups, with the app's thin line on both edges. */
    void gapBand(LinearLayout col) {
        line(col);
        View g = new View(a);
        g.setBackgroundColor(a.col(R.color.gap));
        g.setTag(GAP);
        col.addView(g, new LinearLayout.LayoutParams(-1, a.dp(20)));
        line(col);
    }

    void line(LinearLayout col) {
        View l = new View(a);
        l.setBackgroundColor(a.col(R.color.divider));
        col.addView(l, new LinearLayout.LayoutParams(-1, a.dp(1)));
    }

    static final String GAP = "gap";

    /** Small explanatory text under a group. */
    void info(LinearLayout col, String s) {
        TextView t = label(s, 13, muted);
        Ui.font(t, Ui.REGULAR);
        t.setPadding(a.dp(16), a.dp(10), a.dp(16), a.dp(12));
        t.setLineSpacing(0, 1.15f);
        col.addView(t);
    }

    LinearLayout baseRow(LinearLayout col, String titleText, String subText, LinearLayout texts) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        r.setMinimumHeight(a.dp(56));
        r.setBackgroundResource(ripple(false));
        TextView t = label(titleText, 16, text);
        Ui.font(t, Ui.MEDIUM);
        texts.addView(t);
        if (subText != null && subText.length() > 0) {
            TextView s = label(subText, 14, muted);
            Ui.font(s, Ui.REGULAR);
            s.setPadding(0, a.dp(2), 0, 0);
            s.setLineSpacing(0, 1.1f);
            texts.addView(s);
        }
        // A thin line between rows of the same group (not after a section header or a note)
        if (col.getChildCount() > 0 && ROW.equals(col.getChildAt(col.getChildCount() - 1).getTag())) {
            View line = new View(a);
            line.setBackgroundColor(a.col(R.color.divider));
            col.addView(line, new LinearLayout.LayoutParams(-1, a.dp(1)));
        }
        r.setTag(ROW);
        col.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    static final String ROW = "row", VALUE = "value";

    /** A row that opens something (chevron), or shows a value (no action). */
    View nav(LinearLayout col, String titleText, String value, final Runnable action) {
        // A short value sits on the right, as in the app ("EN", "System setting"); a longer text goes under the title
        boolean right = value != null && value.length() > 0 && value.length() <= 22 && action != null;
        LinearLayout texts = column();
        LinearLayout r = baseRow(col, titleText, right ? null : value, texts);
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right) {
            TextView v = label(value, 14, muted);
            Ui.font(v, Ui.REGULAR);
            v.setSingleLine(true);
            v.setTag(VALUE);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.leftMargin = a.dp(12);
            vl.rightMargin = a.dp(4);
            r.addView(v, vl);
        }
        if (action != null) {
            ImageView chev = new ImageView(a);
            chev.setImageResource(R.drawable.ic_p_chevron);
            chev.setImageTintList(ColorStateList.valueOf(muted));
            r.addView(chev, new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { action.run(); }
            });
        } else {
            r.setBackground(null);
        }
        return r;
    }

    /** The app's toggle in this panel's colours. */
    Ui.Toggle newToggle() {
        return new Ui.Toggle(a, a.accent, a.getColor(R.color.switch_off), a.col(R.color.page_bg));
    }

    View switchRow(LinearLayout col, String titleText, String subText, Ui.Toggle sw, boolean checked) {
        LinearLayout texts = column();
        LinearLayout r = baseRow(col, titleText, subText, texts);
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        sw.setChecked(checked); // the whole row toggles
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.leftMargin = a.dp(16);
        r.addView(sw, sl);
        return r;
    }

    /** An on/off setting stored under key; after runs once the value has changed. */
    void toggle(LinearLayout col, int titleRes, int subRes, final String key, final boolean def, final Runnable after) {
        final Ui.Toggle sw = newToggle();
        View r = switchRow(col, a.getString(titleRes), subRes == 0 ? null : a.getString(subRes), sw, prefs().getBoolean(key, def));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !prefs().getBoolean(key, def);
                prefs().edit().putBoolean(key, on).apply();
                sw.setChecked(on);
                if (after != null) after.run();
            }
        });
    }

    interface IntPick { void pick(int v); }

    /** Asks for a whole number from min to max (a custom size): a dialog with a number field. */
    void askNumber(String titleText, final String unit, int cur, final int min, final int max, final IntPick done) {
        final android.widget.EditText q = new android.widget.EditText(a);
        q.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        q.setSingleLine(true);
        if (cur > 0) { q.setText(String.valueOf(cur)); q.setSelection(q.getText().length()); }
        q.setHint(unit);
        q.setBackgroundTintList(ColorStateList.valueOf(a.accent));
        FrameLayout box = new FrameLayout(a);
        FrameLayout.LayoutParams ql = new FrameLayout.LayoutParams(-1, -2);
        ql.setMargins(a.dp(24), a.dp(8), a.dp(24), 0);
        box.addView(q, ql);
        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle(titleText)
                .setMessage(a.getString(R.string.s_custom_range, min, max, unit))
                .setView(box)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        int v;
                        try { v = Integer.parseInt(q.getText().toString().trim()); } catch (NumberFormatException e) { return; }
                        done.pick(Math.max(min, Math.min(max, v)));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
        q.requestFocus();
    }

    /** A choice on a sub-page: radio button, optional colour dot. */
    void radio(LinearLayout col, String titleText, String subText, int dot, boolean checked, final Runnable pick) {
        LinearLayout texts = column();
        LinearLayout r = baseRow(col, titleText, subText, texts);
        if (dot != 0) {
            View d = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(dot);
            d.setBackground(g);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(a.dp(20), a.dp(20));
            dl.rightMargin = a.dp(16);
            r.addView(d, dl);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.Radio rb = new Ui.Radio(a, a.accent, a.getColor(R.color.radio_off), a.col(R.color.page_bg));
        rb.setChecked(checked);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.leftMargin = a.dp(16);
        r.addView(rb, rl);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pick.run(); }
        });
    }

    void setEnabled(View row, boolean on) {
        row.setEnabled(on);
        row.setAlpha(on ? 1f : 0.4f);
    }
}
