package de.onemultimedia.holdirapps;

import android.app.Application;

public final class Holdir extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Laden.start(this);
        PruefDienst.plane(this);
    }
}
