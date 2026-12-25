package de.onemultimedia.holdirapps;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Automatische Updates. Ab Android 12 darf der Store sich selbst und alle Apps, die er
 * installiert hat, ohne Rückfrage aktualisieren. Alles andere wird nur gemeldet.
 */
final class Auto {
    private Auto() {}

    static boolean an() { return Laden.werte().getBoolean("auto", true); }

    /** Geht das Update dieser App ganz ohne Rückfrage? */
    static boolean still(App a) {
        if (Build.VERSION.SDK_INT < 31 || !Laden.ctx.getPackageManager().canRequestPackageInstalls()) return false;
        if (a == Laden.selbst) return true;
        try { return Laden.ctx.getPackageName().equals(Laden.ctx.getPackageManager().getInstallSourceInfo(a.paket).getInstallingPackageName()); }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    /** Startet alle stillen Updates, die jetzt nicht stören, und gibt sie zurück. */
    static List<App> starte(boolean auchSelbst) {
        List<App> l = new ArrayList<>();
        if (!an()) return l;
        // Ein Update beendet die laufende App, deshalb nicht mitten in Musik oder Radio
        boolean musik = Laden.ctx.getSystemService(AudioManager.class).isMusicActive();
        boolean teuer = Laden.ctx.getSystemService(ConnectivityManager.class).isActiveNetworkMetered();
        for (App a : Laden.updates()) {
            if (a == Laden.selbst ? !auchSelbst : musik || teuer) continue;
            if (still(a) && !a.laeuft()) l.add(a);
        }
        // Der Store selbst kommt zuletzt, denn sein Update beendet ihn
        for (App a : l) Installierer.hole(a);
        return l;
    }
}
