package de.onemultimedia.holdirapps;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;

/** Werbebanner von oneberlinmedia.de. Welches läuft, entscheidet die Webseite. Übertragen werden keine Daten aus der App. */
final class Werbung {
    interface Da { void zeige(Werbung w); }

    private static final String API = "https://oneberlinmedia.de/wp-json/";
    private static Werbung jetzt;
    private static long bis;
    private static int gezaehlt;

    final int nr;
    final String marke, titel, url;
    final Bitmap bild;

    private Werbung(JSONObject j, Bitmap b) {
        nr = j.optInt("ad"); marke = j.optString("label", "Anzeige"); titel = j.optString("title"); url = j.optString("url"); bild = b;
    }

    /** Meldet sich im Hauptfaden, sofort wenn das Banner schon da ist. Ohne Banner bleibt es still. */
    static void hole(Da da) {
        if (System.currentTimeMillis() < bis) { if (jetzt != null) da.zeige(jetzt); return; }
        Handler haupt = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Werbung w = null;
            long gilt = 5 * 60_000L;
            try {
                JSONObject j = new JSONObject(new String(ruf("holdir-plus/v1/banner", "{\"form\":\"handy\"}"), StandardCharsets.UTF_8)).optJSONObject("banner");
                gilt = 30 * 60_000L;
                if (j != null && j.optString("url").startsWith("https://")) {
                    byte[] b = lies(Netz.hole(j.getString("image")));
                    Bitmap bild = BitmapFactory.decodeByteArray(b, 0, b.length);
                    if (bild != null) w = new Werbung(j, bild);
                }
            } catch (Exception e) { /* ohne Netz kein Banner */ }
            Werbung fertig = w;
            long ende = System.currentTimeMillis() + gilt;
            haupt.post(() -> { jetzt = fertig; bis = ende; if (fertig != null) da.zeige(fertig); });
        }).start();
    }

    /** Zählt die Einblendung, je Banner einmal pro Start der App. */
    void gesehen() {
        if (gezaehlt == nr) return;
        gezaehlt = nr;
        new Thread(() -> { try { ruf("onestream/v1/hit", "{\"kind\":\"view\",\"id\":" + nr + "}"); } catch (Exception e) { /* nur Statistik */ } }).start();
    }

    private static byte[] ruf(String pfad, String daten) throws Exception {
        HttpURLConnection c = Netz.auf(API + pfad);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) { o.write(daten.getBytes(StandardCharsets.UTF_8)); }
        return lies(c);
    }

    private static byte[] lies(HttpURLConnection c) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { Netz.kopiere(in, b, 4 << 20); } finally { c.disconnect(); }
        return b.toByteArray();
    }
}
