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
    private static Set<String> menge;

    private Gesichert() {}

    private static File ort(Context c) { return new File(c.getNoBackupFilesDir(), "gesichert.txt"); }

    static synchronized boolean ist(Context c, Datei d) {
        if (menge == null) {
            menge = new HashSet<>();
            try { menge.addAll(Files.readAllLines(ort(c).toPath(), StandardCharsets.UTF_8)); } catch (IOException e) { /* noch nichts gesichert */ }
        }
        return menge.contains(zeile(d));
    }

    static synchronized void merke(Context c, Datei d) {
        if (ist(c, d)) return;
        menge.add(zeile(d));
        try (FileOutputStream o = new FileOutputStream(ort(c), true)) { o.write((zeile(d) + "\n").getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* nur eine Merkhilfe */ }
    }

    private static String zeile(Datei d) { return d.schluessel().replace('\n', ' '); }
}
