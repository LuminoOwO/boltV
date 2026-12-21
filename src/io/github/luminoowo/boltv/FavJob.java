// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.annotation.SuppressLint;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

/**
 * Offline favourites with "Download: always": while boltV is closed, Android runs this about every
 * 15 minutes. It runs the mod's own downloader (assets/mods/fav-offline/mod.js) for a few minutes in a
 * hidden WebView on the market's www origin, so it fetches exactly as the open app would: same browser
 * engine, cookies, pace, lock and pauses (the state is in the site's localStorage, shared with the
 * app's pages). While the app is open, its pages do the work and this stops.
 */
public class FavJob extends JobService {
    static final int JOB_ID = 2;
    static final long PERIOD = 15 * 60 * 1000L, RUN = 8 * 60 * 1000L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private JobParameters params;
    private long until;

    static boolean always(Context c) {
        JSONObject s = FavStore.settings(c);
        return s != null && "always".equals(s.optString("when"));
    }

    /** Schedules or cancels the job to match the mod's settings. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!always(c)) { js.cancel(JOB_ID); return; }
        JSONObject s = FavStore.settings(c);
        int net = s != null && !s.optBoolean("wifi", true) ? JobInfo.NETWORK_TYPE_ANY : JobInfo.NETWORK_TYPE_UNMETERED;
        try {
            for (JobInfo j : js.getAllPendingJobs())
                if (j.getId() == JOB_ID && j.getNetworkType() == net) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, FavJob.class))
                    .setRequiredNetworkType(net)
                    .setRequiresBatteryNotLow(true)
                    .setPeriodic(PERIOD)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException e) {
            android.util.Log.w(MainActivity.TAG, "favourites download not scheduled: " + e);
        }
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        if (MainActivity.foreground || !always(this)) return false; // the open app does it
        params = p;
        until = System.currentTimeMillis() + RUN;
        String mod = Mods.asset(this, "mods/" + FavStore.MOD + "/mod.js");
        JSONObject s = FavStore.settings(this);
        if (mod == null || s == null) return false;
        final String run = "(function(){var api={settings:" + s + ",page:'other',background:true,"
                + "once:function(k,f){f()},ready:function(){return true},"
                + "fetchPage:function(u){return fetch(u,{credentials:'include'})}};window.boltv=api;"
                + "try{(function(boltv){\n" + mod + "\n})(api)}catch(e){console.error('boltV favourites:',e)}})()";
        ui.post(new Runnable() {
            @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
            @Override public void run() {
                try {
                    web = new WebView(FavJob.this);
                    web.getSettings().setJavaScriptEnabled(true);
                    web.getSettings().setDomStorageEnabled(true);
                    web.addJavascriptInterface(new Api(getApplicationContext()), "boltvApp");
                    web.setWebViewClient(new WebViewClient() {
                        boolean started;
                        @Override public void onPageFinished(WebView v, String url) {
                            if (started) return;
                            started = true;
                            v.evaluateJavascript(run, null);
                        }
                    });
                    web.loadDataWithBaseURL("https://www.vinted." + Notifier.market(FavJob.this) + "/",
                            "<!doctype html><title></title>", "text/html", "utf-8", null);
                    ui.postDelayed(watch, 5000);
                } catch (Exception e) { // no WebView available (being updated, disabled)
                    finish();
                }
            }
        });
        return true;
    }

    /** Ends the run when its time is up, the app opens, or the mod is set otherwise. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (web == null) return;
            if (MainActivity.foreground || System.currentTimeMillis() > until || !always(FavJob.this)) finish();
            else ui.postDelayed(this, 5000);
        }
    };

    private void finish() {
        ui.post(new Runnable() {
            @Override public void run() {
                ui.removeCallbacks(watch);
                if (web != null) { web.destroy(); web = null; }
                if (params != null) { jobFinished(params, false); params = null; }
            }
        });
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        params = null; // Android ended it (no network any more...): it comes again on schedule
        finish();
        return false;
    }

    /** The part of the app's page bridge the downloader uses. */
    static final class Api {
        final Context c;
        Api(Context c) { this.c = c; }
        @JavascriptInterface public String favIndex() { return FavStore.on(c) ? FavStore.get(c).index() : "[]"; }
        @JavascriptInterface public String favSync(String list, boolean complete) { return FavStore.on(c) ? FavStore.get(c).sync(list, complete) : "[]"; }
        @JavascriptInterface public boolean favHas(String id) { return FavStore.on(c) && FavStore.get(c).has(id); }
        @JavascriptInterface public void favDetails(String id, String json) { if (FavStore.on(c)) FavStore.get(c).details(id, json); }
        @JavascriptInterface public boolean favMetered() {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE);
            return cm == null || cm.isActiveNetworkMetered();
        }
    }
}
