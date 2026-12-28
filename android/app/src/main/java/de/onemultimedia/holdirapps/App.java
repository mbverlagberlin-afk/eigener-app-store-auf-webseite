package de.onemultimedia.holdirapps;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Eine App aus dem Katalog samt ihrem Zustand auf diesem Gerät. */
final class App {
    static final class Abschnitt { String titel, text, link; }
    static final class Bild { String datei, text; }

    String id, name, kurz, kategorie, suche, symbol, paket, version, groesse, bewertung;
    int minSdk;
    /** Echte Zahlen von der Webseite, -1 solange unbekannt. */
    volatile int downloads = -1, bewertungen;
    volatile double sterne;

    String sterneText() { return bewertungen == 0 ? "neu" : String.format(Locale.GERMAN, "%.1f", sterne); }

    /** Kurze Zeile für die Liste, null solange unbekannt. */
    String zahlen() { return downloads < 0 ? null : "★ " + sterneText() + " · " + String.format(Locale.GERMAN, "%,d", downloads) + (downloads == 1 ? " Download" : " Downloads"); }

    final List<String> signatur = new ArrayList<>();
    final List<Bild> bilder = new ArrayList<>();
    final List<Abschnitt> abschnitte = new ArrayList<>();
    String github, datei, json;

    /** Von der Quelle gemeldete Version, sonst die aus dem Katalog. */
    volatile String neu, url, sha256;
    /** Installierte Version oder null. */
    volatile String installiert;

    /** -1: nichts läuft, 0 bis 100: lädt, 101: wartet in der Reihe, 102: wird installiert. */
    volatile int fortschritt = -1;
    volatile String fehler;

    static final int WARTET = 101, INSTALLIERT_GERADE = 102;

    boolean laeuft() { return fortschritt >= 0; }

    String aktuelle() { return neu != null ? neu : version; }

    boolean hatUpdate() { return installiert != null && Version.neuer(aktuelle(), installiert); }

    boolean passt(String kat, String wort) {
        if (kat != null && !kat.equals(kategorie)) return false;
        String alles = (name + ' ' + kurz + ' ' + kategorie + ' ' + suche).toLowerCase(Locale.GERMAN);
        for (String w : wort.toLowerCase(Locale.GERMAN).trim().split("\\s+")) if (!alles.contains(w)) return false;
        return true;
    }

    static App lies(JSONObject o) throws JSONException {
        App a = new App();
        a.id = o.getString("id");
        a.name = o.getString("name");
        a.kurz = o.optString("kurz");
        a.kategorie = o.optString("kategorie");
        a.suche = o.optString("suche");
        a.symbol = o.optString("symbol");
        a.paket = o.getString("paket");
        a.version = o.getString("version");
        a.groesse = o.optString("groesse");
        a.bewertung = o.optString("bewertung");
        a.minSdk = o.optInt("minSdk", 26);
        JSONArray s = o.getJSONArray("signatur");
        for (int i = 0; i < s.length(); i++) a.signatur.add(s.getString(i).toLowerCase(Locale.ROOT));
        JSONArray b = o.optJSONArray("bilder");
        for (int i = 0; b != null && i < b.length(); i++) {
            Bild x = new Bild();
            x.datei = b.getJSONObject(i).getString("datei");
            x.text = b.getJSONObject(i).optString("text");
            a.bilder.add(x);
        }
        JSONArray t = o.optJSONArray("abschnitte");
        for (int i = 0; t != null && i < t.length(); i++) {
            Abschnitt x = new Abschnitt();
            x.titel = t.getJSONObject(i).getString("titel");
            x.text = t.getJSONObject(i).optString("text");
            x.link = t.getJSONObject(i).optString("link", null);
            a.abschnitte.add(x);
        }
        JSONObject q = o.getJSONObject("quelle");
        a.github = q.optString("github", null);
        a.datei = q.optString("datei", null);
        a.json = q.optString("json", null);
        return a;
    }
}
