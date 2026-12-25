package de.onemultimedia.holdirapps;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Abrufe aus dem Internet, ausschließlich verschlüsselt. */
final class Netz {
    interface Stand { void prozent(int p); }

    private Netz() {}

    private static HttpURLConnection auf(String url) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("Nur https erlaubt");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "HolDirApps/" + BuildConfig.VERSION_NAME);
        return c;
    }

    /** Öffnet die Adresse und folgt Weiterleitungen, solange jede Station verschlüsselt ist. */
    private static HttpURLConnection hole(String url) throws IOException {
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = auf(url);
            c.setInstanceFollowRedirects(false);
            int s = c.getResponseCode();
            if (s == 200) return c;
            String l = c.getHeaderField("Location"), wo = c.getURL().getHost(), wer = c.getHeaderField("Server");
            c.disconnect();
            if (s < 300 || s > 399 || l == null) throw new IOException("Antwort " + s + " von " + wo + " (" + wer + ")");
            url = new URL(new URL(url), l).toString();
        }
        throw new IOException("Zu viele Weiterleitungen");
    }

    static String text(String url) throws IOException {
        HttpURLConnection c = hole(url);
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) { kopiere(in, b, 4 << 20); }
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    /** Ziel einer Weiterleitung, ohne ihr zu folgen. */
    static String ziel(String url) throws IOException {
        HttpURLConnection c = auf(url);
        try {
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("HEAD");
            int s = c.getResponseCode();
            String l = c.getHeaderField("Location");
            if (s < 300 || s > 399 || l == null) throw new IOException("Antwort " + s);
            return l;
        } finally { c.disconnect(); }
    }

    static void lade(String url, File ziel, Stand stand) throws IOException {
        HttpURLConnection c = hole(url);
        File teil = new File(ziel.getPath() + ".teil");
        try {
            long ganz = c.getContentLengthLong(), da = 0;
            int zuletzt = -1;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(teil)) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) {
                    out.write(b, 0, n);
                    da += n;
                    int p = ganz > 0 ? (int) (da * 100 / ganz) : 0;
                    if (stand != null && p != zuletzt) stand.prozent(zuletzt = p);
                }
            }
            if (ganz > 0 && da != ganz) throw new IOException("Download abgebrochen");
            if (!teil.renameTo(ziel)) throw new IOException("Speichern nicht möglich");
        } finally {
            c.disconnect();
            teil.delete();
        }
    }

    static void kopiere(InputStream in, OutputStream out, int hoechstens) throws IOException {
        byte[] b = new byte[16384];
        int summe = 0;
        for (int n; (n = in.read(b)) > 0; ) {
            if ((summe += n) > hoechstens) throw new IOException("Datei zu groß");
            out.write(b, 0, n);
        }
    }
}
