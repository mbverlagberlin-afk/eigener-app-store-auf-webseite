package de.onemultimedia.holdirgebraucht;

import android.app.Application;

public final class Gebraucht extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
