package de.onemultimedia.bonblick;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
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
import java.util.Arrays;
import java.util.List;

/** Liest den Text eines Bons. Alles geschieht auf dem Handy, das Foto wird nirgendwohin geschickt. */
final class Ocr {
    private static final int GROSS = 4000;

    /** Nur in der Testfassung: schreibt jedes erkannte Wort mit, um das Auslesen an echten Bons zu prüfen. */
    static StringBuilder mitschrift;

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

    /** Ein Leseversuch: die Zeilen und um wie viel Grad noch zu drehen ist, damit die Schrift gerade steht. */
    private static final class Versuch {
        final List<String> zeilen;
        final int drehen;

        Versuch(List<String> zeilen, int drehen) { this.zeilen = zeilen; this.drehen = drehen; }

        boolean gut() { return drehen == 0 && Leser.betraege(zeilen) >= 2; }
    }

    /** Liegt der Bon quer oder auf dem Kopf, wird er gedreht noch einmal gelesen. Es gewinnt die Lage, die am besten aufgeht. */
    private static List<String> bild(Bitmap b, TextRecognizer r) throws Exception {
        Versuch v = lies(b, 0, r);
        if (v.gut() || v.zeilen.isEmpty()) return v.zeilen; // ganz ohne Wörter ist es kein Bon
        List<String> beste = v.zeilen;
        double hoechst = Leser.guete(beste);
        // Zuerst in die Richtung drehen, die die Schrift verrät. Meist stimmt sie, dann ist hier Schluss.
        List<Integer> reihe = new ArrayList<>(Arrays.asList(90, 270, 180));
        if (v.drehen != 0) { reihe.remove((Integer) v.drehen); reihe.add(0, v.drehen); }
        for (int grad : reihe) {
            // Das Bild selbst drehen: Mit einer Drehangabe liefert ML Kit die Eckpunkte der Zeilen weiter ungedreht.
            Matrix m = new Matrix();
            m.postRotate(grad);
            Bitmap g = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            try { v = lies(g, grad, r); } finally { if (g != b) g.recycle(); }
            if (v.gut()) return v.zeilen;
            double gut = Leser.guete(v.zeilen);
            if (gut > hoechst) { beste = v.zeilen; hoechst = gut; }
        }
        return beste;
    }

    private static Versuch lies(Bitmap b, int grad, TextRecognizer r) throws Exception {
        Text t = Tasks.await(r.process(InputImage.fromBitmap(b, 0)));
        int[] richtung = new int[4]; // Buchstaben, die nach rechts, unten, links und oben laufen
        List<Leser.Wort> w = new ArrayList<>();
        int nr = 0;
        for (Text.TextBlock block : t.getTextBlocks()) for (Text.Line z : block.getLines()) {
            nr++;
            double n = Double.NaN;
            Point[] e = z.getCornerPoints();
            if (e != null && e.length == 4) {
                // Nach Textlänge gewichtet, denn bei einzelnen Zeichen ist die Richtung geraten
                int dx = e[1].x - e[0].x, dy = e[1].y - e[0].y;
                richtung[Math.abs(dx) >= Math.abs(dy) ? dx >= 0 ? 0 : 2 : dy > 0 ? 1 : 3] += z.getText().length();
                double breit = e[1].x - e[0].x, hoch = Math.hypot(e[3].x - e[0].x, e[3].y - e[0].y);
                if (breit > 3 * hoch) n = (e[1].y - e[0].y) / breit;
            }
            for (Text.Element x : z.getElements()) {
                Rect k = x.getBoundingBox();
                if (k != null) w.add(new Leser.Wort(x.getText(), k.left, k.top, k.right, k.bottom, n, e == null ? k.left : e[0].x, e == null ? k.right : e[1].x, nr));
            }
        }
        if (BuildConfig.TEST) android.util.Log.i("Bonblick", "Drehung " + grad + ", Bild " + b.getWidth() + " x " + b.getHeight() + ", " + w.size() + " Wörter, Richtung " + Arrays.toString(richtung));
        if (BuildConfig.TEST && mitschrift != null) {
            mitschrift.append("B\t").append(grad).append('\t').append(b.getWidth()).append('\t').append(b.getHeight()).append('\n');
            for (Leser.Wort x : w) mitschrift.append("W\t").append(x.l).append('\t').append(x.o).append('\t').append(x.r).append('\t').append(x.u).append('\t').append(x.neigung).append('\t').append(x.zl).append('\t').append(x.zr).append('\t').append(x.zeile).append('\t').append(x.text).append('\n');
        }
        int wo = 0;
        for (int i = 1; i < 4; i++) if (richtung[i] > richtung[wo]) wo = i;
        return new Versuch(Leser.zeilen(w), (360 - 90 * wo) % 360);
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
