package de.onemultimedia.bonblick;

import android.app.Application;

public final class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
    }
}
