package de.onemultimedia.holdirmedien;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

/** Meldet neue Bücher, Musik und Filme, wenn der Nutzer das eingeschaltet hat. */
public final class NeuDienst extends JobService {
    private static final int NR = 8;

    static boolean an(Context c) { return Updater.werte(c).getBoolean("neues", false); }

    static void stelle(Context c, boolean an) {
        Updater.werte(c).edit().putBoolean("neues", an).putLong("gesehen", System.currentTimeMillis() / 1000).apply();
        plane(c);
    }

    /** Wer die App öffnet, sieht alles Neue. Gemeldet wird nur, was danach erscheint. */
    static void gelesen(Context c) {
        Updater.werte(c).edit().putLong("gesehen", System.currentTimeMillis() / 1000).apply();
        c.getSystemService(NotificationManager.class).cancel(NR);
    }

    static void plane(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (!an(c)) { s.cancel(NR); return; }
        if (s.getPendingJob(NR) == null) s.schedule(new JobInfo.Builder(NR, new ComponentName(c, NeuDienst.class))
                .setPeriodic(2 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        Updater.reihe.execute(() -> {
            try { pruefe(); } catch (Exception e) { /* beim nächsten Mal wieder */ }
            finally { jobFinished(p, false); }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }

    private void pruefe() throws Exception {
        JSONArray l = new JSONArray(Netz.text(BuildConfig.NEUES));
        long gesehen = Updater.werte(this).getLong("gesehen", 0), neueste = gesehen;
        JSONObject erster = null;
        int zahl = 0;
        for (int i = 0; i < l.length(); i++) {
            JSONObject a = l.getJSONObject(i);
            long zeit = a.getLong("zeit");
            if (zeit <= gesehen) continue;
            zahl++;
            if (zeit > neueste) { neueste = zeit; erster = a; }
        }
        if (erster == null || MainActivity.sichtbar) return;
        Updater.werte(this).edit().putLong("gesehen", neueste).apply();
        String text = erster.optString("text");
        if (zahl > 1) text = (text.isEmpty() ? "" : text + " ") + (zahl == 2 ? "Und noch eine Neuheit." : "Und " + (zahl - 1) + " weitere Neuheiten.");
        NotificationManager m = getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("neues", "Neues", NotificationManager.IMPORTANCE_DEFAULT));
        Intent i = new Intent(this, MainActivity.class).putExtra("ziel", erster.getString("url")).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        m.notify(NR, new Notification.Builder(this, "neues").setSmallIcon(R.drawable.i_melden).setColor(getColor(R.color.petrol))
                .setContentTitle(erster.getString("titel")).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, NR, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
    }
}
