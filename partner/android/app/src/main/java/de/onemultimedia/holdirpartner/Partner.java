package de.onemultimedia.holdirpartner;

import android.app.Application;

public final class Partner extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
