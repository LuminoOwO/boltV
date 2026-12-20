// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;

/**
 * The "Official app's notifications" mod (assets/mods/official-push): Vinted's instant push only
 * reaches its own app, so with the official app installed too, boltV takes over the notifications it
 * shows (PushListener). Needs notification access, asked for only when the mod is turned on. The
 * listener component stays disabled while the mod is off, so it never runs or shows in Android's list.
 */
final class OfficialPush {
    static final String MOD = "official-push";
    static final String OFFICIAL = "fr.vinted";

    private OfficialPush() { }

    static ComponentName listener(Context c) {
        return new ComponentName(c, PushListener.class);
    }

    static boolean on(Context c) {
        return Mods.ifOn(c, Notifier.settings(c), MOD) != null;
    }

    static boolean allowed(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            return nm != null && nm.isNotificationListenerAccessGranted(listener(c));
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(OFFICIAL, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** The official app's notifications come through boltV: its own background check is not needed. */
    static boolean active(Context c) {
        return on(c) && allowed(c) && installed(c);
    }

    /** Enables the listener while the mod is on, disables it while off (on start and on every switch). */
    static void apply(Context c) {
        boolean on = on(c);
        PackageManager pm = c.getPackageManager();
        int want = on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        try {
            if (pm.getComponentEnabledSetting(listener(c)) != want)
                pm.setComponentEnabledSetting(listener(c), want, PackageManager.DONT_KILL_APP);
        } catch (RuntimeException e) {
            android.util.Log.w(MainActivity.TAG, "notification listener not switched: " + e);
        }
        // Android keeps the access while the listener is off, but doesn't connect it again by itself
        if (on) rebind(c);
    }

    static void rebind(Context c) {
        try {
            NotificationListenerService.requestRebind(listener(c));
        } catch (RuntimeException ignored) { } // not allowed (yet)
    }

    /** After the mod was turned on: explains, then opens Android's notification access page for boltV. */
    static void ask(final Activity a) {
        // right after the listener is switched on, Android needs a moment before it counts as allowed
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                if (a.isFinishing() || !on(a)) return;
                if (allowed(a)) { rebind(a); return; }
                dialog(a);
            }
        }, 700);
    }

    static void dialog(final Activity a) {
        new AlertDialog.Builder(a)
                .setTitle(R.string.op_ask_title)
                .setMessage(R.string.op_ask)
                .setPositiveButton(R.string.op_allow, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openAccess(a); }
                })
                .setNegativeButton(R.string.op_not_now, null)
                .show();
    }

    static void openAccess(Activity a) {
        Intent i;
        if (Build.VERSION.SDK_INT >= 30) {
            i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener(a).flattenToString());
        } else {
            i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        }
        try {
            a.startActivity(i);
        } catch (RuntimeException e) {
            try { a.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (RuntimeException ignored) { }
        }
    }
}
