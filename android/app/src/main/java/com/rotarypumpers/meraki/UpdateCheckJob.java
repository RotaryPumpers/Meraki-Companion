package com.rotarypumpers.meraki;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Daily background check for UpdateNotices. */
public final class UpdateCheckJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        if (!UpdateNotices.enabled(this)) return false;
        new Thread(() -> {
            try { UpdateNotices.check(this); } catch (Exception ignored) { }
            jobFinished(params, false);
        }, "update-check-job").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
