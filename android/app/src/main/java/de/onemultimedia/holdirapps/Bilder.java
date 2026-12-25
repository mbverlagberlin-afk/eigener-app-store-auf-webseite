package de.onemultimedia.holdirapps;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bilder aus der App, aus dem Zwischenspeicher oder aus dem Netz. */
final class Bilder {
    private static final ExecutorService arbeiter = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> speicher = new LruCache<String, Bitmap>(24 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    private Bilder() {}

    static void zeige(ImageView v, String datei) {
        v.setTag(datei);
        Bitmap b = speicher.get(datei);
        if (b != null) { v.setImageBitmap(b); return; }
        arbeiter.execute(() -> {
            Bitmap x = hole(datei);
            if (x == null) return;
            speicher.put(datei, x);
            v.post(() -> { if (datei.equals(v.getTag())) v.setImageBitmap(x); });
        });
    }

    private static Bitmap hole(String datei) {
        try (InputStream in = Laden.ctx.getAssets().open(datei)) { return BitmapFactory.decodeStream(in); }
        catch (IOException e) { /* liegt nicht bei */ }
        File f = new File(Laden.ctx.getCacheDir(), "bild-" + datei.replaceAll("[^A-Za-z0-9.-]", "_"));
        if (!f.exists()) {
            // Gleichzeitige Abrufe derselben Datei dürfen sich nicht in die Quere kommen
            synchronized (datei.intern()) {
                if (!f.exists()) try { Netz.lade(Laden.BASIS + datei, f, null); } catch (IOException e) { return null; }
            }
        }
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b == null) f.delete();
        return b;
    }
}
