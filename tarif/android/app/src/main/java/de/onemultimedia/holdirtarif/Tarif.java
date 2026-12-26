package de.onemultimedia.holdirtarif;

import android.app.Application;

public final class Tarif extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
