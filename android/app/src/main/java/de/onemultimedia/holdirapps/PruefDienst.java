package de.onemultimedia.holdirapps;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Schaut zweimal am Tag nach Updates und neuen Apps, spielt Updates ein und meldet den Rest. */
public final class PruefDienst extends JobService {
    private static final int NR = 7;

    /** Plant die Prüfung passend zu den Einstellungen. */
    static void plane(Context c) {
        boolean an = Auto.an() || Laden.werte().getBoolean("melden", true);
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (!an) { s.cancel(NR); return; }
        if (s.getPendingJob(NR) == null) s.schedule(new JobInfo.Builder(NR, new ComponentName(c, PruefDienst.class))
                .setPeriodic(12 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        Laden.netz.execute(() -> {
            try {
                Laden.pruefenJetzt();
                Laden.abgleichen();
                if (!MainActivity.offen()) Auto.starte(true);
                // Android gibt der Prüfung etwa zehn Minuten; so lange darf geladen werden
                long ende = SystemClock.elapsedRealtime() + 9 * 60_000L;
                while (Installierer.offen.get() > 0 && SystemClock.elapsedRealtime() < ende) SystemClock.sleep(1000);
                Laden.abgleichen();
                if (Laden.werte().getBoolean("melden", true)) melde();
            } catch (RuntimeException e) { /* beim nächsten Mal wieder */ }
            finally { jobFinished(p, false); }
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
