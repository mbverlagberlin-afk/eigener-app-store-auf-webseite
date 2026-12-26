package de.onemultimedia.holdirimmo;

import android.app.Application;

public final class Immo extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
