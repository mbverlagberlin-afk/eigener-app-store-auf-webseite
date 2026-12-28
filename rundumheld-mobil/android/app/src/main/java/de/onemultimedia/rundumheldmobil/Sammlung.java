package de.onemultimedia.rundumheldmobil;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Sucht die Dateien auf dem Handy, neueste zuerst. */
final class Sammlung {
    static final int WHATSAPP = 4;
    private static final Set<String> BILD = new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "avif")),
            FILM = new HashSet<>(Arrays.asList("mp4", "mov", "mkv", "webm", "3gp", "avi", "m4v")),
            TON = new HashSet<>(Arrays.asList("mp3", "m4a", "ogg", "opus", "wav", "flac", "aac", "amr")),
            TEXT = new HashSet<>(Arrays.asList("pdf", "doc", "docx", "odt", "rtf", "txt", "md", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "epub", "zip", "rar", "7z", "vcf", "ics", "json", "xml", "html", "pages", "numbers", "key"));

    private Sammlung() {}

    static List<Datei> lade(Context c, int gruppe) {
        List<Datei> l = new ArrayList<>();
        if (gruppe == Datei.FOTO) medien(c, l, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Datei.FOTO);
        else if (gruppe == Datei.VIDEO) medien(c, l, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Datei.VIDEO);
        else if (gruppe == Datei.MUSIK) medien(c, l, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Datei.MUSIK);
        else {
            File haus = Environment.getExternalStorageDirectory();
            if (gruppe == Datei.DOKUMENT) {
                File[] f = haus.listFiles();
                if (f != null) for (File x : f) if (!x.getName().equals("Android") && !x.getName().equals("WhatsApp")) gehe(x, "Handy", false, 0, l);
            } else for (String p : new String[]{"Android/media/com.whatsapp/WhatsApp/Media", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media", "WhatsApp/Media", "WhatsApp Business/Media"})
                gehe(new File(haus, p), "WhatsApp", true, 0, l);
            l.sort((a, b) -> Long.compare(b.datum, a.datum));
        }
        return l;
    }

    private static void medien(Context c, List<Datei> l, Uri wo, int art) {
        String[] s = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME, MediaStore.MediaColumns.DATA};
        try (Cursor k = c.getContentResolver().query(wo, s, MediaStore.MediaColumns.SIZE + ">0", null, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            while (k != null && k.moveToNext()) {
                String n = k.getString(1), o = k.getString(4);
                l.add(new Datei(ContentUris.withAppendedId(wo, k.getLong(0)), null, k.getString(5), n == null ? "Datei" : n, o == null ? "Handy" : o, art, k.getLong(2), k.getLong(3) * 1000));
            }
        } catch (SecurityException e) { /* ohne Erlaubnis bleibt die Liste leer */ }
    }

    private static void gehe(File f, String ordner, boolean alles, int tiefe, List<Datei> l) {
        String n = f.getName();
        // Versteckte Ordner sind Zwischenspeicher, bei WhatsApp auch der Status anderer Leute.
        if (n.startsWith(".") || tiefe > 8) return;
        if (f.isDirectory()) {
            File[] k = f.listFiles();
            String o = tiefe == 0 && alles ? ordner : n.equals("Sent") || n.equals("Private") ? ordner : n.replace("WhatsApp ", "");
            if (k != null) for (File x : k) gehe(x, x.isDirectory() || tiefe > 0 || alles ? o : ordner, alles, tiefe + 1, l);
        } else if (f.length() > 0) {
            int a = art(n);
            if (alles ? a >= 0 || !n.startsWith("nomedia") : a == Datei.DOKUMENT) l.add(new Datei(null, f, f.getPath(), n, ordner, a < 0 ? Datei.DOKUMENT : a, f.length(), f.lastModified()));
        }
    }

    static int art(String name) {
        String e = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return BILD.contains(e) ? Datei.FOTO : FILM.contains(e) ? Datei.VIDEO : TON.contains(e) ? Datei.MUSIK : TEXT.contains(e) ? Datei.DOKUMENT : -1;
    }
}
