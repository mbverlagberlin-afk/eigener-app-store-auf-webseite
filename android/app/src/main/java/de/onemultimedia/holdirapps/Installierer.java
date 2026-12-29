package de.onemultimedia.holdirapps;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Lädt Apps nacheinander und übergibt sie an Android zum Installieren. */
final class Installierer {
    private static final ExecutorService reihe = Executors.newSingleThreadExecutor();
    static final AtomicInteger offen = new AtomicInteger();
    private static volatile CountDownLatch ergebnis;
    private static volatile int sitzung = -1;
    private static volatile String meldung;
    /** Rückfrage von Android, die gezeigt wird, sobald der Store wieder sichtbar ist. */
    static volatile Intent rueckfrage;

    private Installierer() {}

    static void hole(List<App> l) { for (App a : l) hole(a); }

    static void hole(App a) {
        if (a.laeuft()) return;
        boolean neu = a.installiert == null;
        a.fehler = null;
        a.fortschritt = App.WARTET;
        offen.incrementAndGet();
        Laden.melde(true);
        LadeDienst.an(Laden.ctx);
        reihe.execute(() -> {
            File f = new File(ordner(), a.id + ".apk");
            try {
                a.fortschritt = 0;
                Laden.melde(true);
                for (int versuch = 1; ; versuch++) {
                    try {
                        Laden.quelle(a);
                        Netz.lade(a.url, f, p -> { a.fortschritt = p; Laden.melde(true); });
                        break;
                    } catch (IOException e) {
                        Log.w("OneBerlinApps", a.id + ", Versuch " + versuch, e);
                        if (versuch == 3) throw e;
                        Thread.sleep(2000L * versuch);
                    }
                }
                a.fortschritt = App.INSTALLIERT_GERADE;
                Laden.melde(true);
                Pruefer.pruefe(Laden.ctx, a, f);
                installiere(a, f, neu);
            } catch (java.net.UnknownHostException | java.net.SocketException | java.net.SocketTimeoutException e) {
                a.fehler = "Keine Verbindung. Prüf dein Internet und versuch es noch einmal.";
            } catch (IOException e) {
                String m = e.getMessage();
                a.fehler = m != null && m.endsWith(".") ? m : "Das Herunterladen hat nicht geklappt. Versuch es später noch einmal.";
            } catch (Exception e) {
                a.fehler = "Das hat nicht geklappt. Versuch es später noch einmal.";
            } finally {
                f.delete();
                a.fortschritt = -1;
                offen.decrementAndGet();
                Laden.haupt.post(Laden::abgleichen);
                LadeDienst.vielleichtAus(Laden.ctx);
            }
        });
    }

    private static File ordner() {
        File d = new File(Laden.ctx.getCacheDir(), "apk");
        d.mkdirs();
        return d;
    }

    private static void installiere(App a, File f, boolean neu) throws IOException, InterruptedException {
        Context c = Laden.ctx;
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(a.paket);
        p.setSize(f.length());
        // Updates von Apps, die aus diesem Store stammen, brauchen ab Android 12 keine Rückfrage mehr.
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        if (Build.VERSION.SDK_INT >= 33) p.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE);
        int id = pi.createSession(p);
        CountDownLatch l = new CountDownLatch(1);
        meldung = null;
        ergebnis = l;
        sitzung = id;
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("app.apk", 0, f.length())) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            }
            Intent i = new Intent(c, InstallEmpfaenger.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, i, flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            verwerfe(pi, id);
            throw e;
        }
        boolean fertig = l.await(5, TimeUnit.MINUTES);
        sitzung = -1;
        rueckfrage = null;
        if (!fertig) { verwerfe(pi, id); a.fehler = "Die Installation wurde nicht bestätigt."; }
        else a.fehler = meldung;
        // Nur neu geholte Apps zählen, keine Updates
        if (fertig && meldung == null && neu) Laden.netz.execute(() -> {
            try { Netz.sende(Laden.ZAHLEN + "geholt", "{\"app\":\"" + a.id + "\"}"); } catch (IOException e) { /* nur eine Zahl */ }
            Laden.holeZahlen();
            Laden.melde(false);
        });
    }

    private static void verwerfe(PackageInstaller pi, int id) {
        try { pi.abandonSession(id); } catch (RuntimeException e) { /* schon beendet */ }
    }

    static void ergebnis(int id, String text) {
        if (id != sitzung) return;
        meldung = text;
        ergebnis.countDown();
    }

    static boolean gilt(int id) { return id == sitzung; }
}
