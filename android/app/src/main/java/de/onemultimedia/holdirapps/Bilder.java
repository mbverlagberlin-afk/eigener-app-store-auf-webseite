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

    static void zeige(ImageView v, String datei) { zeige(v, datei, 512); }

    /** breite: gezeigte Breite in Bildpunkten. Viele Vorschaubilder in voller Größe würden den Speicher füllen. */
    static void zeige(ImageView v, String datei, int breite) {
        String merk = datei + '@' + breite;
        v.setTag(merk);
        Bitmap b = speicher.get(merk);
        if (b != null) { v.setImageBitmap(b); return; }
        arbeiter.execute(() -> {
            Bitmap x = hole(datei, breite);
            if (x == null) return;
            speicher.put(merk, x);
            v.post(() -> { if (merk.equals(v.getTag())) v.setImageBitmap(x); });
        });
    }

    private static Bitmap lies(String pfad, byte[] b, int breite) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        if (b != null) BitmapFactory.decodeByteArray(b, 0, b.length, o); else BitmapFactory.decodeFile(pfad, o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= breite) o.inSampleSize *= 2;
        return b != null ? BitmapFactory.decodeByteArray(b, 0, b.length, o) : BitmapFactory.decodeFile(pfad, o);
    }

    private static Bitmap hole(String datei, int breite) {
        try (InputStream in = Laden.ctx.getAssets().open(datei)) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            Netz.kopiere(in, b, 4 << 20);
            return lies(null, b.toByteArray(), breite);
        }
        catch (IOException e) { /* liegt nicht bei */ }
        File f = new File(Laden.ctx.getCacheDir(), "bild-" + datei.replaceAll("[^A-Za-z0-9.-]", "_"));
        if (!f.exists()) {
            // Gleichzeitige Abrufe derselben Datei dürfen sich nicht in die Quere kommen
            synchronized (datei.intern()) {
                if (!f.exists()) try { Netz.lade(Laden.BASIS + datei, f, null); } catch (IOException e) { return null; }
            }
        }
        Bitmap b = lies(f.getPath(), null, breite);
        if (b == null) f.delete();
        return b;
    }
}
