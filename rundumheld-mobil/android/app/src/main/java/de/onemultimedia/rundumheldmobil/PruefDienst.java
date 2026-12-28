package de.onemultimedia.rundumheldmobil;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Sucht zweimal am Tag nach einer neuen Version und spielt sie ab Android 12 still ein. */
public final class PruefDienst extends JobService {
    private static final int NR = 7;

    static void plane(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (!Updater.an(c)) { s.cancel(NR); return; }
        if (s.getPendingJob(NR) == null) s.schedule(new JobInfo.Builder(NR, new ComponentName(c, PruefDienst.class))
                .setPeriodic(12 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        Updater.reihe.execute(() -> {
            try {
                // Ein Update beendet die App, deshalb nie, während sie benutzt wird
                if (Updater.sucheJetzt(this) && !MainActivity.sichtbar && !SendeDienst.laeuft() && Updater.still(this)) Updater.installiereJetzt(this);
            } catch (Exception e) { /* beim nächsten Mal wieder */ }
            finally { jobFinished(p, false); }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
