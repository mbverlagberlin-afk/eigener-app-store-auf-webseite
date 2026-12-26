package de.onemultimedia.holdirnews;

import android.app.Application;

public final class Zeitung extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PruefDienst.plane(this);
        NeuDienst.plane(this);
    }
}
