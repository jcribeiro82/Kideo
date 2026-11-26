package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.app.job.JobParameters;
import android.app.job.JobService;

/**
 * SmartTubeKids: periodic job (Wi-Fi + charging) that completes partially saved videos, see {@link KidsBackgroundComplete}
 */
public class KidsCompleteJobService extends JobService {
    private Thread mThread;

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!KidsBackgroundComplete.isEnabled(this)) {
            return false;
        }
        mThread = new Thread(() -> {
            try {
                KidsBackgroundComplete.run(getApplicationContext());
            } finally {
                jobFinished(params, false);
            }
        }, "kids-complete");
        mThread.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        KidsBackgroundComplete.cancel(); // conditions lost (Wi-Fi, charger): stop, try again next time
        return true;
    }
}
