package de.onemultimedia.holdirnews;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Startbildschirm: Tageshoroskop für das gewählte Sternzeichen und die neuesten Schlagzeilen. Das System ruft stündlich onUpdate auf. */
public final class Widget extends AppWidgetProvider {
    static final String[][] ZEICHEN = {
            {"widder", "Widder", "♈", "21. März bis 20. April"}, {"stier", "Stier", "♉", "21. April bis 20. Mai"}, {"zwillinge", "Zwillinge", "♊", "21. Mai bis 21. Juni"},
            {"krebs", "Krebs", "♋", "22. Juni bis 22. Juli"}, {"loewe", "Löwe", "♌", "23. Juli bis 23. August"}, {"jungfrau", "Jungfrau", "♍", "24. August bis 23. September"},
            {"waage", "Waage", "♎", "24. September bis 23. Oktober"}, {"skorpion", "Skorpion", "♏", "24. Oktober bis 22. November"}, {"schuetze", "Schütze", "♐", "23. November bis 21. Dezember"},
            {"steinbock", "Steinbock", "♑", "22. Dezember bis 20. Januar"}, {"wassermann", "Wassermann", "♒", "21. Januar bis 19. Februar"}, {"fische", "Fische", "♓", "20. Februar bis 20. März"}};
    private static final int NR = 9;
    private static final int[] ZEILEN = {R.id.w1, R.id.w2, R.id.w3, R.id.w4, R.id.w5};

    static SharedPreferences werte(Context c) { return c.getSharedPreferences("widget", Context.MODE_PRIVATE); }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) zeichne(c, m, id);
        hole(c);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle b) { zeichne(c, m, id); }

    @Override public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = werte(c).edit();
        for (int id : ids) e.remove("zeichen" + id);
        e.apply();
    }

    /** Neues laden, sobald Internet da ist. */
    static void hole(Context c) {
        c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(NR, new ComponentName(c, WidgetDienst.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    static void alle(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, Widget.class))) zeichne(c, m, id);
    }

    static void zeichne(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        int hoch = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0), frei = (hoch > 0 ? hoch : 250) - 52;
        v.setOnClickPendingIntent(R.id.w_kopf, oeffne(c, "/news/"));

        // Ohne eigene Wahl zeigt das Widget das Zeichen, das gerade an der Reihe ist
        String k = werte(c).getString("zeichen" + id, "");
        if (k.isEmpty()) k = jetzt();
        String[] z = null;
        for (String[] x : ZEICHEN) if (x[0].equals(k)) z = x;
        v.setViewVisibility(R.id.w_horoskop, z == null ? View.GONE : View.VISIBLE);
        if (z != null) {
            String text = spruch(c, k);
            v.setTextViewText(R.id.w_stern, z[2] + "\uFE0E");
            v.setTextViewText(R.id.w_name, z[1] + " heute");
            v.setTextViewText(R.id.w_text, text == null ? "Dein Horoskop wird geladen, sobald Internet da ist." : text);
            v.setInt(R.id.w_text, "setMaxLines", frei < 90 ? 2 : 4);
            v.setOnClickPendingIntent(R.id.w_horoskop, oeffne(c, "/news/?thema=horoskop#" + k));
            Intent wahl = new Intent(c, Wahl.class).setData(Uri.parse("widget:" + id)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            v.setOnClickPendingIntent(R.id.w_stern, PendingIntent.getActivity(c, 0, wahl, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            v.setContentDescription(R.id.w_stern, z[1] + ", anderes Sternzeichen wählen");
            frei -= 96;
        }
        JSONArray l = artikel(c);
        int platz = Math.max(z == null ? 1 : 0, Math.min(ZEILEN.length, frei / 48));
        for (int i = 0; i < ZEILEN.length; i++) {
            JSONObject a = i < platz ? l.optJSONObject(i) : null;
            v.setViewVisibility(ZEILEN[i], a == null ? View.GONE : View.VISIBLE);
            if (a == null) continue;
            v.setTextViewText(ZEILEN[i], a.optString("titel"));
            v.setOnClickPendingIntent(ZEILEN[i], oeffne(c, a.optString("url")));
        }
        m.updateAppWidget(id, v);
    }

    private static PendingIntent oeffne(Context c, String wohin) {
        String url = wohin.startsWith("/") ? MainActivity.HAUS + wohin : wohin;
        Intent i = new Intent(c, MainActivity.class).setAction("widget:" + url).putExtra("ziel", url).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String datum(String muster) {
        SimpleDateFormat f = new SimpleDateFormat(muster, Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
        return f.format(new Date());
    }

    private static String jetzt() {
        int t = Integer.parseInt(datum("MMdd"));
        int[] ab = {321, 421, 521, 622, 723, 824, 924, 1024, 1123, 1222};
        if (t < 121 || t >= 1222) return "steinbock";
        if (t < 220) return "wassermann";
        if (t < 321) return "fische";
        int i = 0;
        while (t >= ab[i + 1]) i++;
        return ZEICHEN[i][0];
    }

    private static String spruch(Context c, String k) {
        try { return new JSONObject(werte(c).getString("horoskop", "")).getJSONObject("tage").getJSONObject(datum("yyyy-MM-dd")).getJSONObject("zeichen").getJSONObject(k).getString("tag"); }
        catch (org.json.JSONException e) { return null; }
    }

    private static JSONArray artikel(Context c) {
        try { return new JSONArray(werte(c).getString("artikel", "[]")); } catch (org.json.JSONException e) { return new JSONArray(); }
    }
}
