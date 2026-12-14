// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Periodic background check for new messages and notifications (see Notifier). */
public class NotifyJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        // While the app is open, the site itself keeps the counts current
        if (MainActivity.foreground) return false;
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ran = Notifier.check(getApplicationContext());
                if (BuildConfig.DEBUG) {
                    int[] n = Notifier.counts(getApplicationContext(), Notifier.market(getApplicationContext()));
                    android.util.Log.d(MainActivity.TAG, "notify job: " + (ran ? n[0] + " unread messages, "
                            + n[1] + " notifications" : "skipped (paused, signed out or refused)"));
                }
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
