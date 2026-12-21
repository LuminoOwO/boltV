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
    /** JOB_ID: "Download: always", a few minutes about every 15 minutes. CHARGING: "Without breaks while
     *  charging", runs one after another for as long as the phone charges (Android ends each after ~10 min). */
    static final int JOB_ID = 2, CHARGING = 3;
    static final long PERIOD = 15 * 60 * 1000L, RUN = 8 * 60 * 1000L, CHARGING_RUN = 9 * 60 * 1000L;
    static final String CHANNEL = "favourites_download";
    static final int NOTE = 0xfa7;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private JobParameters params;
    private long until;

    static boolean always(Context c) {
        JSONObject s = FavStore.settings(c);
        return s != null && "always".equals(s.optString("when"));
    }

    static boolean charging(Context c) {
        JSONObject s = FavStore.settings(c);
        return s != null && s.optBoolean("charging", false);
    }

    /** Whether this job id still has the mod's go-ahead. */
    static boolean wanted(Context c, int id) {
        return id == CHARGING ? charging(c) : always(c);
    }

    static int network(Context c) {
        JSONObject s = FavStore.settings(c);
        return s != null && !s.optBoolean("wifi", true) ? JobInfo.NETWORK_TYPE_ANY : JobInfo.NETWORK_TYPE_UNMETERED;
    }

    /** The next charging run: once the phone charges (and the network fits), not before delay ms. */
    static void scheduleCharging(Context c, long delay) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!charging(c)) { js.cancel(CHARGING); return; }
        try {
            js.schedule(new JobInfo.Builder(CHARGING, new ComponentName(c, FavJob.class))
                    .setRequiredNetworkType(network(c))
                    .setRequiresCharging(true)
                    .setMinimumLatency(delay)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException e) {
            android.util.Log.w(MainActivity.TAG, "favourites charging download not scheduled: " + e);
        }
    }

    /** Schedules or cancels the job to match the mod's settings. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        boolean pending = false;
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == CHARGING && j.getNetworkType() == network(c)) pending = true;
        if (!charging(c) || !pending) scheduleCharging(c, 0);
        if (!always(c)) { js.cancel(JOB_ID); return; }
        int net = network(c);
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
        int id = p.getJobId();
        if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "favourites job " + id + " starts, foreground " + MainActivity.foreground);
        if (!wanted(this, id)) return false;
        if (MainActivity.foreground) { // the open app does it
            if (id == CHARGING) again(60000); // and once it is closed, the next charging run goes on
            return false;
        }
        params = p;
        until = System.currentTimeMillis() + (id == CHARGING ? CHARGING_RUN : RUN);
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
            int id = params == null ? JOB_ID : params.getJobId();
            if (MainActivity.foreground || System.currentTimeMillis() > until || !wanted(FavJob.this, id)) finish();
            else if (id == CHARGING && idle()) { rest = true; finish(); } // all saved: look again in half an hour
            else {
                if (id == CHARGING) note();
                ui.postDelayed(this, 5000);
            }
        }
    };

    private void finish() {
        ui.post(new Runnable() {
            @Override public void run() {
                ui.removeCallbacks(watch);
                if (web != null) { web.destroy(); web = null; }
                if (params != null) {
                    boolean chain = params.getJobId() == CHARGING;
                    jobFinished(params, false);
                    params = null;
                    if (chain) again(rest ? 30 * 60000L : 1000);
                    rest = false;
                }
                noteOff();
            }
        });
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "favourites job " + p.getJobId() + " stopped by Android, ours " + (params == null));
        // scheduling the next run stops the one that just finished (same id): that stop is ours
        if (params == null) return false;
        params = null; // Android ended it (unplugged, no network...): it comes again when it can
        finish();
        if (p.getJobId() == CHARGING) again(1000);
        return false;
    }


    /** Schedules the next charging run, unless it is no longer wanted. */
    private void again(long delay) {
        if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "favourites job: next charging run in " + delay / 1000 + " s");
        scheduleCharging(getApplicationContext(), delay);
    }

    private boolean rest;

    /** Nothing to do for a while: every favourite saved and the list read lately (by this run too). */
    private boolean idle() {
        if (System.currentTimeMillis() < until - CHARGING_RUN + 60000) return false; // give it a minute to read the list
        int[] n = FavStore.get(this).counts();
        return n[0] > 0 && n[1] >= n[0];
    }

    // ---------- While charging: a quiet notification with the progress ----------

    private long noted;

    private void note() {
        long now = System.currentTimeMillis();
        if (now - noted < 30000) return;
        noted = now;
        JSONObject s = FavStore.settings(this);
        if (s == null || !s.optBoolean("progress", true)) return;
        int[] n = FavStore.get(this).counts();
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (n[0] > 0 && n[1] >= n[0]) { nm.cancel(NOTE); return; } // all saved: nothing to show
        nm.createNotificationChannel(new android.app.NotificationChannel(CHANNEL,
                getString(R.string.fav_channel), android.app.NotificationManager.IMPORTANCE_MIN));
        nm.notify(NOTE, new android.app.Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(getString(R.string.fav_note_title))
                .setContentText(getString(R.string.fav_note_text, n[1], n[0]))
                .setProgress(Math.max(1, n[0]), n[1], n[0] == 0)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setShowWhen(false)
                .build());
    }

    private void noteOff() {
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTE);
        noted = 0;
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
