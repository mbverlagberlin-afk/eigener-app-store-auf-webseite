package de.onemultimedia.holdirapps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Nimmt entgegen, was Android zu einer Installation meldet. */
public final class InstallEmpfaenger extends BroadcastReceiver {
    @Override @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        int id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
        if (!Installierer.gilt(id)) return;
        switch (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION:
                Installierer.rueckfrage = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (!MainActivity.frageJetzt()) LadeDienst.bittetUmBestaetigung(c);
                break;
            case PackageInstaller.STATUS_SUCCESS:
                Installierer.ergebnis(id, null);
                break;
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                Installierer.ergebnis(id, "Abgebrochen. Es wurde nichts installiert.");
                break;
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                Installierer.ergebnis(id, "Auf deinem Handy ist zu wenig Speicher frei.");
                break;
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                Installierer.ergebnis(id, "Auf deinem Handy ist eine andere Ausgabe dieser App. Deinstalliere sie zuerst. Dabei gehen ihre Daten verloren.");
                break;
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                Installierer.ergebnis(id, "Diese App läuft nicht auf deinem Gerät.");
                break;
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                Installierer.ergebnis(id, "Dein Handy hat die Installation blockiert.");
                break;
            default:
                Installierer.ergebnis(id, "Android konnte die App nicht installieren.");
        }
    }
}
