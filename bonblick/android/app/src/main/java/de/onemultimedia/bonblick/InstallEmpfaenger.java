package de.onemultimedia.bonblick;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Nimmt entgegen, was Android zur Installation des Updates meldet. */
public final class InstallEmpfaenger extends BroadcastReceiver {
    @Override @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (BuildConfig.TEST) android.util.Log.i("Bonblick", "Installation: " + s + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent frage = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (frage != null && MainActivity.sichtbar) c.startActivity(frage.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Updater.melde(Updater.Stand.BEREIT, null);
        } else if (s == PackageInstaller.STATUS_FAILURE_ABORTED) Updater.melde(Updater.Stand.BEREIT, null);
        else if (s == PackageInstaller.STATUS_FAILURE_STORAGE) Updater.melde(Updater.Stand.FEHLER, "Auf deinem Handy ist zu wenig Speicher frei.");
        else if (s != PackageInstaller.STATUS_SUCCESS) Updater.melde(Updater.Stand.FEHLER, "Android konnte das Update nicht installieren.");
    }
}
