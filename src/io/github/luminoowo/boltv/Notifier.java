// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * Notifications without Google push (Vinted's push only reaches its own app). Kept as close to
 * normal use of the website as possible:
 *  - While the app is open, the Inbox badge comes from the site's own unread-count requests
 *    (inject.js reads them); the app sends nothing extra.
 *  - In the background, a periodic job (every 30 min by default) makes the same two unread-count
 *    requests the site makes on every page load, from a hidden WebView with the site's own headers.
 *    The conversation list is fetched only while messages are unread; the notification list only
 *    when its count changed, or at most hourly while unread.
 *  - Any refusal (4xx) pauses the background check until the site works again in the app.
 * Endpoints (the website's own):
 *  - api.vinted.X/messaging/main/users/unread_count, .../inbox-notifications/v1/notifications/unread_count
 *  - api.vinted.X/inbox-notifications/v1/notifications       (favourites, price drops, orders, ...)
 *  - www.vinted.X/api/v2/inbox                                (conversations with unread messages)
 */
final class Notifier {
    private Notifier() { }

    static final String CH_MESSAGES = "messages";
    static final String CH_NOTIFICATIONS = "notifications"; // "Other" (the id of boltV's first notification channel)
    static final String CH_FEEDBACK = "feedback", CH_REDUCED = "reduced", CH_FAVOURITED = "favourited",
            CH_FAV_SOLD = "favourite_sold", CH_FOLLOWERS = "followers", CH_NEW_ITEMS = "new_items";

    /** The official app's notification categories, in its order: channel id, name, importance. */
    static final Object[][] CHANNELS = {
            {CH_MESSAGES, R.string.ch_new_messages, NotificationManager.IMPORTANCE_HIGH},
            {CH_FEEDBACK, R.string.ch_feedback, NotificationManager.IMPORTANCE_HIGH},
            {CH_REDUCED, R.string.ch_reduced, NotificationManager.IMPORTANCE_HIGH},
            {CH_FAVOURITED, R.string.ch_favourited, NotificationManager.IMPORTANCE_DEFAULT},
            {CH_FAV_SOLD, R.string.ch_fav_sold, NotificationManager.IMPORTANCE_DEFAULT},
            {CH_FOLLOWERS, R.string.ch_followers, NotificationManager.IMPORTANCE_DEFAULT},
            {CH_NEW_ITEMS, R.string.ch_new_items, NotificationManager.IMPORTANCE_DEFAULT},
            {CH_NOTIFICATIONS, R.string.ch_other, NotificationManager.IMPORTANCE_DEFAULT},
    };

    /** The category of a site notification, by its entry_type (the site's own list of kinds). */
    static String channelFor(int type) {
        if (type == 20) return CH_FAVOURITED;           // someone favourited your item
        if (type == 30) return CH_FOLLOWERS;
        if (type == 40 || type == 41) return CH_NEW_ITEMS; // from members you follow
        if (type == 50) return CH_REDUCED;              // a favourite got cheaper
        if (type == 300) return CH_FAV_SOLD;
        if (type == 200 || type == 210 || type == 290 || type == 295) return CH_FEEDBACK; // feedback and reminders
        if (type >= 110 && type <= 185) return CH_MESSAGES; // messages, offers, order updates
        return CH_NOTIFICATIONS;
    }
    static final int JOB_ID = 1;
    static final int[] MINUTES = {15, 30, 60};
    static final int DEFAULT_MINUTES = 30;
    static final long LIST_REFRESH_MS = 60 * 60 * 1000L;

    /** Seen entries (pruned). */
    static SharedPreferences state(Context c) {
        return c.getSharedPreferences("notify", Context.MODE_PRIVATE);
    }

    /** Counts, captured headers and the pause flag (never pruned). */
    static SharedPreferences meta(Context c) {
        return c.getSharedPreferences("notify_meta", Context.MODE_PRIVATE);
    }

    static SharedPreferences settings(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return settings(c).getBoolean("notifications", true);
    }

    static int minutes(Context c) {
        return settings(c).getInt("notify_minutes", DEFAULT_MINUTES);
    }

    static String market(Context c) {
        return settings(c).getString("market", MainActivity.defaultMarket());
    }

    /** Schedules, reschedules (interval changed) or cancels the periodic background check. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!enabled(c)) { js.cancel(JOB_ID); return; }
        long period = minutes(c) * 60 * 1000L;
        try {
            for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB_ID && j.getIntervalMillis() == period) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, NotifyJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(period)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException e) { // never let a scheduling problem take the app down
            android.util.Log.w(MainActivity.TAG, "notification check not scheduled: " + e);
        }
    }

    static void createChannels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        // creating an existing channel again only updates its name: the user's own choices stay
        for (Object[] ch : CHANNELS) nm.createNotificationChannel(new NotificationChannel((String) ch[0],
                c.getString((Integer) ch[1]), (Integer) ch[2]));
    }

    // ---------- What the site's own requests told us (inject.js, while the app is open) ----------

    /**
     * Stores counts and headers from the site's own unread-count requests. A working request means
     * the site accepts this session again, so a paused background check resumes.
     */
    static void fromSite(Context c, String market, int messages, int notifications, JSONObject headers) {
        SharedPreferences.Editor ed = meta(c).edit()
                .putInt("m_" + market, messages).putInt("n_" + market, notifications)
                .putBoolean("paused", false);
        JSONObject h = clean(headers);
        if (h.length() > 0) ed.putString("hdr_" + market, h.toString());
        ed.apply();
    }

    static int[] counts(Context c, String market) {
        SharedPreferences m = meta(c);
        return new int[]{m.getInt("m_" + market, 0), m.getInt("n_" + market, 0)};
    }

    /** Only plain header names and values; never cookies or anything the WebView sets itself. */
    static JSONObject clean(JSONObject in) {
        JSONObject out = new JSONObject();
        if (in == null) return out;
        Iterator<String> it = in.keys();
        while (it.hasNext()) {
            String k = it.next(), v = in.optString(k);
            if (!k.matches("[A-Za-z][A-Za-z0-9-]{0,39}") || !v.matches("[\\w\\-.,:;=/*+ ]{0,200}")) continue;
            if (k.equalsIgnoreCase("cookie") || k.equalsIgnoreCase("user-agent") || k.equalsIgnoreCase("referer")
                    || k.equalsIgnoreCase("origin") || k.toLowerCase(java.util.Locale.ROOT).startsWith("sec-")) continue;
            try { out.put(k, v); } catch (Exception ignored) { }
        }
        return out;
    }

    static JSONObject headers(Context c, String market) {
        try {
            return new JSONObject(meta(c).getString("hdr_" + market, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    // ---------- Background check ----------

    /**
     * Background check: unread counts, then the lists if something changed; posts Android
     * notifications for entries not seen before. Worker thread. Returns false if nothing was checked.
     */
    static boolean check(Context c) {
        if (!enabled(c)) return false;
        if (OfficialPush.active(c)) return false; // the official app's notifications come through boltV instead
        SharedPreferences meta = meta(c);
        String m = market(c);
        JSONObject hdr = headers(c, m);
        // Paused after a refusal, or no site headers yet (the app was never opened signed in): wait for the app
        if (meta.getBoolean("paused", false) || hdr.length() == 0) return false;
        WebFetch f = WebFetch.blank(c, m, hdr);
        if (f == null) return false;
        try {
            return check(c, f, m);
        } finally {
            f.close();
        }
    }

    private static boolean refused(Context c, WebFetch f) {
        if (f.status >= 400 && f.status < 500) {
            meta(c).edit().putBoolean("paused", true).apply();
            return true;
        }
        return false;
    }

    private static boolean check(Context c, WebFetch f, String m) {
        String api = "https://api.vinted." + m, www = "https://www.vinted." + m;
        SharedPreferences meta = meta(c);
        int[] before = counts(c, m);
        int[] counts = new int[2];
        String mc = f.get(api + "/messaging/main/users/unread_count");
        if (mc == null) { refused(c, f); return false; }
        String nc = f.get(api + "/inbox-notifications/v1/notifications/unread_count");
        if (nc == null && refused(c, f)) return false;
        try {
            counts[0] = new JSONObject(mc).optInt("unread_count");
            counts[1] = nc == null ? before[1] : new JSONObject(nc).optInt("count");
        } catch (Exception e) {
            return false;
        }
        meta.edit().putInt("m_" + m, counts[0]).putInt("n_" + m, counts[1]).apply();

        SharedPreferences st = state(c);
        boolean first = !st.getBoolean("init_" + m, false); // first run: remember what exists, post nothing
        SharedPreferences.Editor ed = st.edit();
        createChannels(c);
        long now = System.currentTimeMillis();

        if (first || (counts[1] > 0 && (counts[1] != before[1] || now - meta.getLong("nl_" + m, 0) > LIST_REFRESH_MS))) {
            String list = f.get(api + "/inbox-notifications/v1/notifications?page=1&per_page=20");
            if (list == null && refused(c, f)) return true;
            meta.edit().putLong("nl_" + m, now).apply();
            try {
                JSONArray a = list == null ? new JSONArray() : new JSONObject(list).optJSONArray("notifications");
                for (int i = a == null ? 0 : a.length() - 1; a != null && i >= 0; i--) {
                    JSONObject n = a.getJSONObject(i);
                    String key = "n_" + m + "_" + n.optString("id");
                    if (n.optBoolean("is_read") || st.contains(key)) continue;
                    ed.putBoolean(key, true);
                    if (first) continue;
                    String body = Html.fromHtml(n.optString("body"), Html.FROM_HTML_MODE_LEGACY).toString().trim();
                    post(c, channelFor(n.optInt("entry_type")), key, c.getString(R.string.app_name), body, link(www, n.optString("link")));
                }
            } catch (Exception ignored) { }
        }

        // Messages matter most: the conversation list is checked on every run while something is unread
        // (the count may not change when a second message arrives in an unread conversation).
        if (first || counts[0] > 0) {
            String inbox = f.get(www + "/api/v2/inbox?page=1&per_page=20");
            if (inbox == null && refused(c, f)) return true;
            try {
                JSONArray a = inbox == null ? new JSONArray() : new JSONObject(inbox).optJSONArray("conversations");
                for (int i = 0; a != null && i < a.length(); i++) {
                    JSONObject cv = a.getJSONObject(i);
                    if (!cv.optBoolean("unread")) continue;
                    String key = "c_" + m + "_" + cv.optString("id");
                    String at = cv.optString("updated_at");
                    if (at.equals(st.getString(key, null))) continue;
                    ed.putString(key, at);
                    if (first) continue;
                    JSONObject u = cv.optJSONObject("opposite_user");
                    String who = u == null ? c.getString(R.string.ch_messages) : u.optString("login");
                    post(c, CH_MESSAGES, key, who, cv.optString("description"), www + "/inbox/" + cv.optString("id"));
                }
            } catch (Exception ignored) { }
        }
        ed.putBoolean("init_" + m, true).apply();
        prune(st);
        return true;
    }

    static String link(String www, String l) {
        if (l == null || l.length() == 0) return www + "/member/notifications";
        if (l.startsWith("/")) return www + l;
        Uri u = Uri.parse(l);
        if (MainActivity.isVinted(u)) return l;
        return www + "/member/notifications";
    }

    static void post(Context c, String channel, String key, String title, String text, String url) {
        post(c, channel, key, title, text, url, null, 0);
    }

    /** large: a picture next to the text (from the official app's notification); when: its time, or 0 for now. */
    static void post(Context c, String channel, String key, String title, String text, String url,
                     android.graphics.drawable.Icon large, long when) {
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(url), c, Shell.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, key.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(MainActivity.accent(c))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setLargeIcon(large)
                .setWhen(when > 0 ? when : System.currentTimeMillis())
                .setShowWhen(true)
                .setCategory(CH_MESSAGES.equals(channel) ? Notification.CATEGORY_MESSAGE : Notification.CATEGORY_SOCIAL)
                .build();
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(key, 0, n);
    }

    /** Removes posted notifications of a kind (called when the user opens the inbox or notification list). */
    static void clear(Context c, String prefix) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications()) {
            if (s.getTag() != null && s.getTag().startsWith(prefix)) nm.cancel(s.getTag(), s.getId());
        }
    }

    /** Keeps the seen-state from growing forever: past 400 entries, start over with a quiet baseline. */
    static void prune(SharedPreferences st) {
        if (st.getAll().size() >= 400) st.edit().clear().apply();
    }
}
