package io.github.luminoowo.vintedlite;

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

/**
 * Notifications without Google push: polls the endpoints the website itself uses for its inbox and
 * notification badges, and posts Android notifications for new entries.
 *  - api.vinted.X/inbox-notifications/v1/notifications       (favourites, price drops, orders, ...)
 *  - www.vinted.X/api/v2/inbox                                (conversations with unread messages)
 *  - api.vinted.X/messaging/main/users/unread_count, .../notifications/unread_count (badge)
 */
final class Notifier {
    private Notifier() { }

    static final String CH_MESSAGES = "messages";
    static final String CH_NOTIFICATIONS = "notifications";
    static final int JOB_ID = 1;
    static final long PERIOD_MS = 15 * 60 * 1000L; // JobScheduler's minimum

    static SharedPreferences state(Context c) {
        return c.getSharedPreferences("notify", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("notifications", true);
    }

    static String market(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("market", MainActivity.defaultMarket());
    }

    /** Schedules (or cancels) the periodic background check. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!enabled(c)) { js.cancel(JOB_ID); return; }
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB_ID) return;
        js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, NotifyJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD_MS)
                .setPersisted(true)
                .build());
    }

    static void createChannels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH_MESSAGES,
                c.getString(R.string.ch_messages), NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(CH_NOTIFICATIONS,
                c.getString(R.string.ch_notifications), NotificationManager.IMPORTANCE_DEFAULT));
    }

    /**
     * Unread counts {messages, notifications}, or null when signed out, offline or refused.
     * With post=true, also posts Android notifications for entries not seen before.
     */
    static int[] check(Context c, boolean post) {
        String m = market(c);
        String api = "https://api.vinted." + m, www = "https://www.vinted." + m;
        String msgCount = Api.get(c, api + "/messaging/main/users/unread_count");
        if (msgCount == null) return null; // signed out, offline, or refused: stop here
        int[] counts = new int[2];
        try {
            counts[0] = new JSONObject(msgCount).optInt("unread_count");
            String nc = Api.get(c, api + "/inbox-notifications/v1/notifications/unread_count");
            if (nc != null) counts[1] = new JSONObject(nc).optInt("count");
        } catch (Exception ignored) { }
        if (!post || !enabled(c)) return counts;

        SharedPreferences st = state(c);
        boolean first = !st.getBoolean("init_" + m, false); // first run: remember what exists, post nothing
        SharedPreferences.Editor ed = st.edit();
        createChannels(c);

        if (counts[1] > 0 || first) {
            String list = Api.get(c, api + "/inbox-notifications/v1/notifications?page=1&per_page=20");
            try {
                JSONArray a = list == null ? new JSONArray() : new JSONObject(list).optJSONArray("notifications");
                for (int i = a == null ? 0 : a.length() - 1; a != null && i >= 0; i--) {
                    JSONObject n = a.getJSONObject(i);
                    String key = "n_" + m + "_" + n.optString("id");
                    if (n.optBoolean("is_read") || st.contains(key)) continue;
                    ed.putBoolean(key, true);
                    if (first) continue;
                    String body = Html.fromHtml(n.optString("body"), Html.FROM_HTML_MODE_LEGACY).toString().trim();
                    post(c, CH_NOTIFICATIONS, key, c.getString(R.string.app_name), body, link(www, n.optString("link")));
                }
            } catch (Exception ignored) { }
        }

        if (counts[0] > 0 || first) {
            String inbox = Api.get(c, www + "/api/v2/inbox?page=1&per_page=20");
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
        return counts;
    }

    static String link(String www, String l) {
        if (l == null || l.length() == 0) return www + "/member/notifications";
        if (l.startsWith("/")) return www + l;
        Uri u = Uri.parse(l);
        if (MainActivity.isVinted(u)) return l;
        return www + "/member/notifications";
    }

    static void post(Context c, String channel, String key, String title, String text, String url) {
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(url), c, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, key.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(c.getColor(R.color.accent))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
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
