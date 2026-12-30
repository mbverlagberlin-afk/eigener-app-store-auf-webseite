package de.onemultimedia.rundumheldmobil;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;

/** Merkt sich, welche Dateien schon übertragen sind. Bleibt nur auf dem Handy. */
final class Gesichert {
    private static final String OHNE_ORT = "ohne Ort|";
    private static Set<String> menge;

    private Gesichert() {}

    private static File ort(Context c) { return new File(c.getNoBackupFilesDir(), "gesichert.txt"); }

    static boolean leer(Context c) { return ort(c).length() == 0; }

    static synchronized boolean ist(Context c, Datei d) {
        if (menge == null) {
            menge = new HashSet<>();
            try { menge.addAll(Files.readAllLines(ort(c).toPath(), StandardCharsets.UTF_8)); } catch (IOException e) { /* noch nichts gesichert */ }
        }
        return menge.contains(zeile(d));
    }

    /** Löschen nur, wenn die Datei vollständig ankam. Ohne Aufnahmeort übertragene Fotos bleiben auf dem Handy. */
    static synchronized boolean darfWeg(Context c, Datei d) { return ist(c, d) && !menge.contains(OHNE_ORT + zeile(d)) && d.vollstaendig(c); }

    static synchronized void merke(Context c, Datei d) {
        boolean neu = !ist(c, d);
        if (!d.vollstaendig(c)) { if (neu) schreibe(c, OHNE_ORT + zeile(d)); }
        else if (menge.contains(OHNE_ORT + zeile(d))) {
            // Jetzt mit Aufnahmeort angekommen: Der alte Vermerk gilt nicht mehr.
            menge.remove(OHNE_ORT + zeile(d));
            try { Files.write(ort(c).toPath(), menge, StandardCharsets.UTF_8); } catch (IOException e) { /* nur eine Merkhilfe */ }
        }
        if (neu) schreibe(c, zeile(d));
    }

    private static void schreibe(Context c, String zeile) {
        menge.add(zeile);
        try (FileOutputStream o = new FileOutputStream(ort(c), true)) { o.write((zeile + "\n").getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* nur eine Merkhilfe */ }
    }

    private static String zeile(Datei d) { return d.schluessel().replace('\n', ' '); }
}
