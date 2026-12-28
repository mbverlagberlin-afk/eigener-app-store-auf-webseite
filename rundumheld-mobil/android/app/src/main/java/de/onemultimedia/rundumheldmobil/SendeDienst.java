package de.onemultimedia.rundumheldmobil;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

/** Überträgt die ausgewählten Dateien. Läuft weiter, wenn der Bildschirm ausgeht. */
public final class SendeDienst extends Service {
    /** Ein Auftrag mit seinem Stand. Wird im Hintergrund geschrieben und auf dem Hauptfaden gelesen. */
    static final class Auftrag {
        final List<Datei> dateien;
        final Uri baum; // null: an den PC
        final String ziel;
        final long gesamt;
        final List<Datei> gut = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        volatile int nr;
        volatile long bytes;
        volatile boolean ende, stopp;
        volatile String abbruch;

        Auftrag(List<Datei> d, Uri baum, String ziel) { dateien = d; this.baum = baum; this.ziel = ziel; long g = 0; for (Datei x : d) g += x.groesse; gesamt = g; }
        int prozent() { return ende ? 100 : gesamt == 0 ? 0 : (int) Math.min(99, bytes * 100 / gesamt); }
    }

    static volatile Auftrag jetzt;
    static Runnable anzeige;
    private static final Handler haupt = new Handler(Looper.getMainLooper());
    private long gemeldet;

    static boolean laeuft() { Auftrag a = jetzt; return a != null && !a.ende; }

    static void starte(Context c, Auftrag a) {
        jetzt = a;
        c.startForegroundService(new Intent(c, SendeDienst.class));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("senden", "Übertragung", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, meldung(0));
        Auftrag a = jetzt;
        if (a == null || a.ende) { stopSelf(id); return START_NOT_STICKY; }
        new Thread(() -> {
            PowerManager.WakeLock w = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RundumheldMobil:senden");
            w.acquire(6 * 3600_000L);
            try { arbeite(a); }
            catch (RuntimeException e) { a.abbruch = "Die Übertragung wurde unterbrochen."; }
            finally {
                a.ende = true;
                if (w.isHeld()) w.release();
                zeige();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf(id);
            }
        }).start();
        return START_NOT_STICKY;
    }

    /** Android begrenzt lange Übertragungen auf sechs Stunden am Tag. */
    @Override public void onTimeout(int id, int art) { Auftrag a = jetzt; if (a != null) a.stopp = true; stopSelf(); }

    private void arbeite(Auftrag a) {
        Pc pc = a.baum == null ? Pc.gespeichert(this) : null;
        if (a.baum == null) {
            if (pc == null) { a.abbruch = "Kein PC verbunden."; return; }
            try { pc.pruefe(this); } catch (IOException e) { verbindungWeg(a, e); return; }
        }
        long vorher = 0;
        for (Datei d : a.dateien) {
            if (a.stopp) { a.abbruch = "Abgebrochen."; return; }
            long anfang = vorher;
            LongConsumer stand = n -> { if (a.stopp) throw new Halt(); a.bytes = anfang + n; melde(a); };
            try {
                if (pc == null) kopiere(d, a.baum, stand);
                else try { pc.sende(this, d, stand); }
                catch (Pc.Fehler e) { throw e; }
                catch (IOException e) {
                    // Kurzer Aussetzer im WLAN: PC neu suchen und die Datei noch einmal schicken.
                    try { Thread.sleep(1500); } catch (InterruptedException x) { return; }
                    pc.pruefe(this);
                    pc.sende(this, d, stand);
                }
                synchronized (a) { if (d.vollstaendig(this)) a.gut.add(d); }
                Gesichert.merke(this, d);
            } catch (Halt e) { a.abbruch = "Abgebrochen."; return; }
            catch (Pc.Fehler e) {
                if (e.nr == 401 || e.nr == 507) { verbindungWeg(a, e); return; }
                synchronized (a) { a.fehler.add(d.name + ": " + e.getMessage()); }
            } catch (IOException | RuntimeException e) {
                if (pc != null) {
                    try { pc.pruefe(this); } catch (IOException x) { verbindungWeg(a, x); return; }
                } else if (!erreichbar(a.baum)) { a.abbruch = "Der Speicher ist nicht mehr da oder voll."; return; }
                synchronized (a) { a.fehler.add(d.name + " ließ sich nicht kopieren."); }
            }
            a.nr++;
            a.bytes = vorher += d.groesse;
            zeige();
        }
    }

    private void verbindungWeg(Auftrag a, IOException e) {
        if (e instanceof Pc.Fehler && ((Pc.Fehler) e).nr == 401) Pc.vergiss(this);
        a.abbruch = e.getMessage();
    }

    private static final class Halt extends RuntimeException {}

    // ---- USB-Stick und SD-Karte ----

    private boolean erreichbar(Uri baum) {
        try (android.database.Cursor k = getContentResolver().query(DocumentsContract.buildDocumentUriUsingTree(baum, DocumentsContract.getTreeDocumentId(baum)), null, null, null, null)) { return k != null && k.moveToFirst(); }
        catch (RuntimeException e) { return false; }
    }

    /** Kopiert und liest die Kopie danach zur Kontrolle noch einmal. */
    private void kopiere(Datei d, Uri baum, LongConsumer stand) throws IOException {
        Uri ordner = DocumentsContract.buildDocumentUriUsingTree(baum, DocumentsContract.getTreeDocumentId(baum));
        String e = d.name.substring(d.name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        Uri neu = DocumentsContract.createDocument(getContentResolver(), ordner, t == null ? "application/octet-stream" : t, d.name);
        if (neu == null) throw new IOException("Anlegen nicht möglich");
        boolean ok = false;
        try {
            MessageDigest m = MessageDigest.getInstance("SHA-256");
            try (ParcelFileDescriptor p = d.oeffne(this); InputStream in = new FileInputStream(p.getFileDescriptor());
                 ParcelFileDescriptor q = getContentResolver().openFileDescriptor(neu, "w"); FileOutputStream o = new FileOutputStream(q.getFileDescriptor())) {
                byte[] b = new byte[1 << 16];
                long da = 0;
                for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); m.update(b, 0, n); stand.accept(da += n); }
                o.flush();
                q.getFileDescriptor().sync();
            }
            MessageDigest k = MessageDigest.getInstance("SHA-256");
            try (InputStream in = getContentResolver().openInputStream(neu)) { byte[] b = new byte[1 << 16]; for (int n; (n = in.read(b)) > 0; ) k.update(b, 0, n); }
            ok = MessageDigest.isEqual(m.digest(), k.digest());
            if (!ok) throw new IOException("Die Kopie stimmt nicht");
        } catch (NoSuchAlgorithmException x) { throw new IllegalStateException(x); }
        finally { if (!ok) try { DocumentsContract.deleteDocument(getContentResolver(), neu); } catch (IOException | RuntimeException x) { /* Stick ist weg */ } }
    }

    // ---- Anzeige ----

    private void melde(Auftrag a) {
        long t = System.currentTimeMillis();
        if (t - gemeldet < 500) return;
        gemeldet = t;
        getSystemService(NotificationManager.class).notify(1, meldung(a.prozent()));
        zeige();
    }

    private static void zeige() { haupt.post(() -> { if (anzeige != null) anzeige.run(); }); }

    private Notification meldung(int prozent) {
        return new Notification.Builder(this, "senden").setSmallIcon(R.drawable.i_melden).setContentTitle("Dateien werden übertragen").setProgress(100, prozent, false).setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build();
    }
}
