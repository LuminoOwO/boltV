package io.github.luminoowo.vintedlite;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Periodic background check for new messages and notifications (see Notifier). */
public class NotifyJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override public void run() {
                int[] n = Notifier.check(getApplicationContext(), true);
                if (BuildConfig.DEBUG) android.util.Log.d(MainActivity.TAG, "notify job: "
                        + (n == null ? "no session / refused" : n[0] + " unread messages, " + n[1] + " notifications"));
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
