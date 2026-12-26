package de.onemultimedia.holdirshop;

import android.app.Application;

public final class Shop extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
