// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.app.Notification;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Takes over the official Vinted app's notifications (the "Official app's notifications" mod, see
 * OfficialPush): each one is shown again as boltV's, in the matching category, and the official one
 * is removed. Every other app's notifications are ignored; nothing is stored or sent anywhere.
 */
public final class PushListener extends NotificationListenerService {

    @Override
    public void onListenerConnected() {
        // the ones that came while boltV wasn't listening yet
        try {
            StatusBarNotification[] all = getActiveNotifications();
            for (int i = 0; all != null && i < all.length; i++) take(all[i]);
        } catch (RuntimeException ignored) { }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        take(sbn);
    }

    static boolean fromOfficial(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        // test builds also take notifications posted with "adb shell cmd notification post"
        return OfficialPush.OFFICIAL.equals(pkg) || (BuildConfig.DEBUG && "com.android.shell".equals(pkg));
    }

    void take(StatusBarNotification sbn) {
        if (sbn == null || !fromOfficial(sbn)) return;
        if (!OfficialPush.on(this) || !Notifier.enabled(this)) return; // boltV's notifications are off: leave it
        Notification n = sbn.getNotification();
        if (n == null) return;
        // group summaries ("3 new messages") and ongoing ones (uploads) are the official app's own business
        if ((n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0) return;
        Bundle x = n.extras;
        CharSequence title = x == null ? null : x.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = x == null ? null : x.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (text == null && x != null) text = x.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null && text == null) return;

        String channel = channelFor(n.getChannelId());
        String www = "https://www.vinted." + Notifier.market(this);
        // the official notification's own link is inside its tap action, which other apps can't read
        String url = Notifier.CH_MESSAGES.equals(channel) ? www + "/inbox" : www + "/member/notifications";
        // tags start like boltV's own (c_ messages, n_ the rest), so opening the inbox or the list clears them
        String tag = (Notifier.CH_MESSAGES.equals(channel) ? "c_o_" : "n_o_") + sbn.getKey();
        Icon large = n.getLargeIcon();
        Notifier.createChannels(this);
        Notifier.post(this, channel, tag,
                title == null ? getString(R.string.app_name) : title.toString(),
                text == null ? "" : text.toString(), url, large, n.when);
        try {
            cancelNotification(sbn.getKey());
        } catch (RuntimeException ignored) { }
    }

    /** The official app's channel ids (its PushChannel list) to boltV's categories, which follow it. */
    static String channelFor(String official) {
        if (official == null) return Notifier.CH_NOTIFICATIONS;
        switch (official) {
            case "01000": return Notifier.CH_MESSAGES;
            case "03000": return Notifier.CH_FEEDBACK;
            case "04000": return Notifier.CH_REDUCED;
            case "05000": return Notifier.CH_FAVOURITED;
            case "06000": return Notifier.CH_FAV_SOLD;
            case "07000": return Notifier.CH_FOLLOWERS;
            case "08000": return Notifier.CH_NEW_ITEMS;
            default: return Notifier.CH_NOTIFICATIONS;
        }
    }
}
