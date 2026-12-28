package de.onemultimedia.rundumheldmobil;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.pdf.PdfRenderer;
import android.media.ThumbnailUtils;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Lädt Vorschaubilder im Hintergrund. Was gerade zu sehen ist, kommt zuerst. */
final class Vorschau {
    private static final Handler haupt = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> speicher = new LruCache<String, Bitmap>((int) Math.min(64 << 20, Runtime.getRuntime().maxMemory() / 5)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ThreadPoolExecutor reihe = new ThreadPoolExecutor(4, 4, 5, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() {
        @Override public boolean offer(Runnable r) { return offerFirst(r); }
    });

    private Vorschau() {}

    /** Setzt das Bild in v, sobald es da ist und v noch zu dieser Datei gehört. */
    static void zeige(ImageView v, Datei d, Runnable da) {
        String k = d.schluessel();
        v.setTag(k);
        Bitmap b = speicher.get(k);
        if (b != null) { v.setImageBitmap(b); da.run(); return; }
        Context c = v.getContext().getApplicationContext();
        reihe.execute(() -> {
            if (!k.equals(v.getTag())) return; // schon weitergescrollt
            Bitmap n = klein(c, d, 320);
            if (n == null) return;
            speicher.put(k, n);
            haupt.post(() -> { if (k.equals(v.getTag())) { v.setImageBitmap(n); da.run(); } });
        });
    }

    static void gross(Context c, Datei d, Consumer<Bitmap> da) {
        Context a = c.getApplicationContext();
        reihe.execute(() -> {
            Bitmap b = null;
            try { b = d.art == Datei.FOTO ? foto(a, d, 2048) : klein(a, d, 1400); } catch (IOException | RuntimeException e) { /* kein Bild */ }
            Bitmap f = b;
            haupt.post(() -> da.accept(f));
        });
    }

    private static Bitmap klein(Context c, Datei d, int px) {
        Size s = new Size(px, px);
        try {
            if (d.name.toLowerCase(Locale.ROOT).endsWith(".pdf")) return pdf(c, d, px);
            if (d.uri != null) return c.getContentResolver().loadThumbnail(d.uri, s, null);
            if (d.art == Datei.FOTO) return ThumbnailUtils.createImageThumbnail(d.pfad, s, null);
            if (d.art == Datei.VIDEO) return ThumbnailUtils.createVideoThumbnail(d.pfad, s, null);
            if (d.art == Datei.MUSIK) return ThumbnailUtils.createAudioThumbnail(d.pfad, s, null);
        } catch (IOException | RuntimeException e) { /* kein Vorschaubild, dann das Symbol */ }
        return null;
    }

    private static Bitmap foto(Context c, Datei d, int px) throws IOException {
        ImageDecoder.Source q = d.uri != null ? ImageDecoder.createSource(c.getContentResolver(), d.uri) : ImageDecoder.createSource(d.pfad);
        return ImageDecoder.decodeBitmap(q, (e, info, x) -> {
            float f = Math.min(1f, px / (float) Math.max(info.getSize().getWidth(), info.getSize().getHeight()));
            e.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * f)), Math.max(1, Math.round(info.getSize().getHeight() * f)));
        });
    }

    private static Bitmap pdf(Context c, Datei d, int px) throws IOException {
        synchronized (Vorschau.class) { // PdfRenderer verträgt nur einen Zugriff zugleich
            try (ParcelFileDescriptor p = d.oeffne(c); PdfRenderer r = new PdfRenderer(p); PdfRenderer.Page s = r.openPage(0)) {
                float f = px / (float) Math.max(s.getWidth(), s.getHeight());
                Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(s.getWidth() * f)), Math.max(1, Math.round(s.getHeight() * f)), Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.WHITE);
                s.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return b;
            }
        }
    }
}
