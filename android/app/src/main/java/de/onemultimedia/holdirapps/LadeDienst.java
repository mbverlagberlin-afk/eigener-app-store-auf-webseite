package de.onemultimedia.holdirapps;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Hält den Store wach, solange Apps geladen werden. */
public final class LadeDienst extends Service {
    private static final int NR = 1, NR_FRAGE = 2;
    private static LadeDienst laeuft;

    static void an(Context c) {
        try { c.startForegroundService(new Intent(c, LadeDienst.class)); }
        catch (RuntimeException e) { /* aus dem Hintergrund nicht erlaubt, der Download läuft trotzdem */ }
    }

    static void vielleichtAus(Context c) {
        Melder.amt(c).cancel(NR_FRAGE);
        Laden.haupt.post(() -> { if (Installierer.offen.get() == 0 && laeuft != null) laeuft.stopSelf(); });
    }

    static void bittetUmBestaetigung(Context c) {
        Melder.amt(c).notify(NR_FRAGE, Melder.baue(c, Melder.NEUES, "Installation bestätigen", "Tippe hier, um die Installation abzuschließen.", "", false));
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        android.app.Notification n = Melder.baue(this, Melder.LADEN, "OneBerlinApps", "Apps werden geladen", "", true);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NR, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(NR, n);
        laeuft = this;
        if (Installierer.offen.get() == 0) stopSelf();
        return START_NOT_STICKY;
    }

    @Override public void onTimeout(int id, int art) { stopSelf(); }

    @Override public void onDestroy() { laeuft = null; super.onDestroy(); }

    @Override public IBinder onBind(Intent i) { return null; }
}
