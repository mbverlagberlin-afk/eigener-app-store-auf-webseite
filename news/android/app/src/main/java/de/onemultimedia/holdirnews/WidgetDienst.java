package de.onemultimedia.holdirnews;

import android.app.job.JobParameters;
import android.app.job.JobService;

import org.json.JSONArray;
import org.json.JSONObject;

/** Holt Horoskop und Schlagzeilen für das Widget. Fällt eines aus, bleibt der letzte Stand stehen. */
public final class WidgetDienst extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        Updater.reihe.execute(() -> {
            try { String t = Netz.text(BuildConfig.HOROSKOP); new JSONObject(t).getJSONObject("tage"); Widget.werte(this).edit().putString("horoskop", t).apply(); } catch (Exception e) { /* in einer Stunde wieder */ }
            try { String t = Netz.text(BuildConfig.NEUES); new JSONArray(t); Widget.werte(this).edit().putString("artikel", t).apply(); } catch (Exception e) { /* in einer Stunde wieder */ }
            Widget.alle(this);
            jobFinished(p, false);
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
