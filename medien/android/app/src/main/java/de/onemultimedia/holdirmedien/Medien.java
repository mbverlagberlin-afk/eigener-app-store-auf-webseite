package de.onemultimedia.holdirmedien;

import android.app.Application;

public final class Medien extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
        NeuDienst.plane(this);
    }
}
