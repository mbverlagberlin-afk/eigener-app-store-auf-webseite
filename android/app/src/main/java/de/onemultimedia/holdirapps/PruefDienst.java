package de.onemultimedia.holdirapps;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** Schaut einmal am Tag nach neuen Apps und Updates, wenn der Nutzer das eingeschaltet hat. */
public final class PruefDienst extends JobService {
    private static final int NR = 7;

    static void schalte(Context c, boolean an) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (!an) { s.cancel(NR); return; }
        if (s.getPendingJob(NR) == null) s.schedule(new JobInfo.Builder(NR, new ComponentName(c, PruefDienst.class))
                .setPeriodic(24 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        Laden.netz.execute(() -> {
            try {
                Laden.pruefenJetzt();
                Laden.haupt.post(() -> { Laden.abgleichen(); melde(); jobFinished(p, false); });
            } catch (RuntimeException e) { jobFinished(p, false); }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }

    private void melde() {
        for (App a : Laden.neueApps())
            Melder.amt(this).notify(a.id.hashCode(), Melder.baue(this, Melder.NEUES, "Neu: " + a.name, a.kurz, a.id, false));
        List<String> namen = new ArrayList<>();
        StringBuilder stand = new StringBuilder();
        for (App a : Laden.updates()) { namen.add(a.name); stand.append(a.id).append(a.aktuelle()).append(' '); }
        if (namen.isEmpty() || stand.toString().equals(Laden.werte().getString("gemeldet", ""))) return;
        Laden.werte().edit().putString("gemeldet", stand.toString()).apply();
        Melder.amt(this).notify(3, Melder.baue(this, Melder.NEUES, namen.size() == 1 ? "1 Update verfügbar" : namen.size() + " Updates verfügbar",
                String.join(", ", namen), "updates", false));
    }
}
