package de.onemultimedia.rundumheldmobil;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.File;
import java.io.IOException;

/** Eine Datei auf dem Handy: aus der Mediensammlung (uri) oder direkt aus einem Ordner (pfad). */
final class Datei {
    static final int FOTO = 0, VIDEO = 1, MUSIK = 2, DOKUMENT = 3;

    final Uri uri;
    final File pfad;
    final String name, ordner, ort;
    final int art;
    final long groesse, datum;

    Datei(Uri uri, File pfad, String ort, String name, String ordner, int art, long groesse, long datum) {
        this.ort = ort != null ? ort : uri.toString(); this.uri = uri; this.pfad = pfad; this.name = name; this.ordner = ordner; this.art = art; this.groesse = groesse; this.datum = datum;
    }

    /** Bleibt gleich, solange sich die Datei nicht ändert, egal in welchem Bereich sie auftaucht. */
    String schluessel() { return ort + "|" + groesse + "|" + datum / 1000; }

    ParcelFileDescriptor oeffne(Context c) throws IOException {
        if (pfad != null) return ParcelFileDescriptor.open(pfad, ParcelFileDescriptor.MODE_READ_ONLY);
        // Ohne setRequireOriginal nimmt Android den Aufnahmeort aus den Fotos.
        Uri u = art <= VIDEO && mitOrt(c) ? MediaStore.setRequireOriginal(uri) : uri;
        ParcelFileDescriptor p = c.getContentResolver().openFileDescriptor(u, "r");
        if (p == null) throw new IOException("Datei nicht lesbar");
        return p;
    }

    /** Kommt das Foto vollständig an, also mit Aufnahmeort? Sonst wird es nie zum Löschen angeboten. */
    boolean vollstaendig(Context c) { return art > VIDEO || mitOrt(c); }

    private static boolean mitOrt(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_MEDIA_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Vor dem Löschen: Ist es noch genau die Datei, die gesichert wurde? */
    boolean unveraendert(Context c) {
        if (pfad != null) return pfad.length() == groesse && pfad.lastModified() / 1000 == datum / 1000;
        try (Cursor k = c.getContentResolver().query(uri, new String[]{MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED}, null, null, null)) {
            return k != null && k.moveToFirst() && k.getLong(0) == groesse && k.getLong(1) == datum / 1000;
        } catch (RuntimeException e) { return false; }
    }

    @Override public boolean equals(Object o) { return o instanceof Datei && ((Datei) o).schluessel().equals(schluessel()); }
    @Override public int hashCode() { return schluessel().hashCode(); }
}
