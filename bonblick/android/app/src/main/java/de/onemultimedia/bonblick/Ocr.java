package de.onemultimedia.bonblick;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Liest den Text eines Bons. Alles geschieht auf dem Handy, das Foto wird nirgendwohin geschickt. */
final class Ocr {
    private static final int GROSS = 4000;

    private Ocr() {}

    /** Zeilen eines Fotos oder einer PDF-Datei. Nicht im Hauptfaden rufen. */
    static List<String> lies(Context c, Uri u) throws Exception {
        String art = c.getContentResolver().getType(u);
        try (TextRecognizer r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
            if ("application/pdf".equals(art)) return pdf(c, u, r);
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), u), (d, i, q) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int max = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
                if (max > GROSS) d.setTargetSize(Math.max(1, (int) ((long) i.getSize().getWidth() * GROSS / max)), Math.max(1, (int) ((long) i.getSize().getHeight() * GROSS / max)));
            });
            try { return bild(b, r); } finally { b.recycle(); }
        }
    }

    /** Ein Leseversuch: die Zeilen und ob die Schrift dabei quer oder auf dem Kopf stand. */
    private static final class Versuch {
        final List<String> zeilen;
        final boolean schief;

        Versuch(List<String> zeilen, boolean schief) { this.zeilen = zeilen; this.schief = schief; }
    }

    /** Liegt der Bon quer oder auf dem Kopf, wird er gedreht noch einmal gelesen. Es gewinnt die Lage, die am besten aufgeht. */
    private static List<String> bild(Bitmap b, TextRecognizer r) throws Exception {
        Versuch v = lies(b, 0, r);
        if (!v.schief && Leser.betraege(v.zeilen) >= 2) return v.zeilen;
        List<String> beste = v.zeilen;
        double hoechst = Leser.guete(beste);
        for (int grad = 90; grad < 360; grad += 90) {
            List<String> l = lies(b, grad, r).zeilen;
            double g = Leser.guete(l);
            if (g > hoechst) { beste = l; hoechst = g; }
        }
        return beste;
    }

    private static Versuch lies(Bitmap b, int grad, TextRecognizer r) throws Exception {
        Text t = Tasks.await(r.process(InputImage.fromBitmap(b, grad)));
        int gerade = 0, gekippt = 0;
        List<Leser.Wort> w = new ArrayList<>();
        int nr = 0;
        for (Text.TextBlock block : t.getTextBlocks()) for (Text.Line z : block.getLines()) {
            nr++;
            double n = Double.NaN;
            Point[] e = z.getCornerPoints();
            if (e != null && e.length == 4) {
                // Nach Textlänge gewichtet, denn bei einzelnen Zeichen ist die Richtung geraten
                if (e[1].x - e[0].x > Math.abs(e[1].y - e[0].y)) gerade += z.getText().length(); else gekippt += z.getText().length();
                double breit = e[1].x - e[0].x, hoch = Math.hypot(e[3].x - e[0].x, e[3].y - e[0].y);
                if (breit > 3 * hoch) n = (e[1].y - e[0].y) / breit;
            }
            for (Text.Element x : z.getElements()) {
                Rect k = x.getBoundingBox();
                if (k != null) w.add(new Leser.Wort(x.getText(), k.left, k.top, k.right, k.bottom, n, e == null ? k.left : e[0].x, e == null ? k.right : e[1].x, nr));
            }
        }
        if (BuildConfig.TEST) android.util.Log.i("Bonblick", "Drehung " + grad + ", Bild " + b.getWidth() + " x " + b.getHeight() + ", " + w.size() + " Wörter, gerade " + gerade + ", gekippt " + gekippt);
        return new Versuch(Leser.zeilen(w), gekippt > gerade);
    }

    private static List<String> pdf(Context c, Uri u, TextRecognizer r) throws Exception {
        List<String> alle = new ArrayList<>();
        try (ParcelFileDescriptor f = c.getContentResolver().openFileDescriptor(u, "r")) {
            if (f == null) throw new IOException("Datei fehlt");
            try (PdfRenderer p = new PdfRenderer(f)) {
                for (int i = 0; i < Math.min(5, p.getPageCount()); i++) try (PdfRenderer.Page s = p.openPage(i)) {
                    float k = Math.min(3f, (float) GROSS / Math.max(s.getWidth(), s.getHeight()));
                    Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(s.getWidth() * k)), Math.max(1, Math.round(s.getHeight() * k)), Bitmap.Config.ARGB_8888);
                    try {
                        b.eraseColor(Color.WHITE);
                        s.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        alle.addAll(bild(b, r));
                    } finally { b.recycle(); }
                }
            }
        }
        return alle;
    }
}
