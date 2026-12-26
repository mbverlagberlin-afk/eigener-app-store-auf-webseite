package de.onemultimedia.holdirgebraucht;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Eigene Updates: neue Version finden, prüfen und einspielen. */
final class Updater {
    enum Stand { UNBEKANNT, SUCHT, AKTUELL, BEREIT, LAEDT, FEHLER }

    static final ExecutorService reihe = Executors.newSingleThreadExecutor();
    private static final Handler haupt = new Handler(Looper.getMainLooper());
    static volatile Stand stand = Stand.UNBEKANNT;
    static volatile String fehler, version;
    static volatile int prozent;
    /** Wird bei jeder Änderung auf dem Hauptfaden gerufen. */
    static Runnable anzeige;
    private static String apk, sha;

    private Updater() {}

    static SharedPreferences werte(Context c) { return c.getSharedPreferences("werte", Context.MODE_PRIVATE); }
    static boolean an(Context c) { return werte(c).getBoolean("auto", true); }
    static boolean darf(Context c) { return c.getPackageManager().canRequestPackageInstalls(); }
    static boolean still(Context c) { return Build.VERSION.SDK_INT >= 31 && darf(c); }

    static void melde(Stand s, String f) {
        stand = s;
        fehler = f;
        haupt.post(() -> { if (anzeige != null) anzeige.run(); });
    }

    static void suche(Context c, boolean leise) {
        if (stand == Stand.SUCHT || stand == Stand.LAEDT) return;
        Context a = c.getApplicationContext();
        melde(Stand.SUCHT, null);
        reihe.execute(() -> {
            try { sucheJetzt(a); }
            catch (Exception e) { melde(leise ? Stand.UNBEKANNT : Stand.FEHLER, "Die Suche nach Updates hat nicht geklappt. Prüf dein Internet."); }
        });
    }

    static boolean sucheJetzt(Context c) throws IOException, JSONException {
        JSONObject j = new JSONObject(Netz.text(BuildConfig.UPDATE));
        boolean neu = j.getLong("build") > BuildConfig.VERSION_CODE;
        version = j.getString("version");
        sha = j.getString("sha256");
        apk = new URL(new URL(BuildConfig.UPDATE), j.getString("apk")).toString();
        melde(neu ? Stand.BEREIT : Stand.AKTUELL, null);
        return neu;
    }

    static void installiere(Context c) {
        if (stand != Stand.BEREIT) return;
        Context a = c.getApplicationContext();
        prozent = 0;
        melde(Stand.LAEDT, null);
        reihe.execute(() -> {
            try { installiereJetzt(a); }
            catch (Exception e) {
                String m = e.getMessage();
                melde(Stand.FEHLER, m != null && m.endsWith(".") ? m : "Das Update ließ sich nicht laden. Versuch es später noch einmal.");
            }
        });
    }

    static void installiereJetzt(Context c) throws IOException {
        File f = new File(c.getCacheDir(), "update.apk");
        try {
            Netz.lade(apk, f, p -> { prozent = p; melde(Stand.LAEDT, null); });
            Pruefer.pruefe(c, sha, f);
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(c.getPackageName());
            p.setSize(f.length());
            if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            int id = pi.createSession(p);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("app.apk", 0, f.length())) {
                    Netz.kopiere(in, out, 200 << 20);
                    s.fsync(out);
                }
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, InstallEmpfaenger.class), flags).getIntentSender());
            } catch (IOException | RuntimeException e) {
                try { pi.abandonSession(id); } catch (RuntimeException x) { /* schon beendet */ }
                throw e;
            }
        } finally { f.delete(); }
    }
}
