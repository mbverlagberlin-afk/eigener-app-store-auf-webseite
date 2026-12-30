package de.onemultimedia.holdirapps;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Der Katalog: laden, merken und mit den installierten Apps abgleichen. */
final class Laden {
    static final String SEITE = "https://oneberlinmedia.de";
    static final String BEWERTUNG = SEITE + "/wp-json/oneberlin-apps/v1/", ZAHLEN = SEITE + "/wp-json/holdirapps/v1/";
    static final String BASIS = BuildConfig.BASIS;
    /** Testversionen schicken Anfragen an den Testserver, nie an die Webseite. */
    static final String ANFRAGE = BuildConfig.TEST ? BASIS + "anfrage" : SEITE + "/wp-json/oneberlinmedia/v1/anfrage";
    /** Anmeldung zum App-Test. Welche Apps Tester suchen, stellt die Webseite ein. */
    static final String APPTEST = BuildConfig.TEST ? BASIS + "appvorkoster/" : SEITE + "/wp-json/appvorkoster/v1/";
    /** Der frühere Store. Ist er noch da, bietet die Startseite an, ihn zu entfernen. */
    static final String ALTER_STORE = "de.onemultimedia.holdirapps";
    private static final String KATALOG = "katalog/apps.json";

    static final class Partner { String id, name, von, symbol, url; }

    /** Wird im Hauptfaden gerufen, wenn sich etwas geändert hat. */
    interface Horcher { void geaendert(boolean nurFortschritt); }

    static Context ctx;
    static final Handler haupt = new Handler(Looper.getMainLooper());
    static final ExecutorService netz = Executors.newFixedThreadPool(5);
    private static final Set<Horcher> horcher = new CopyOnWriteArraySet<>();

    static volatile List<App> apps = new ArrayList<>();
    static volatile List<Partner> partner = new ArrayList<>();
    /** Preiszeile für Apps auf Bestellung, änderbar im Katalog ohne neue App-Version. */
    static volatile String bestellpreis = "Bezahlter Service: fester Pauschalpreis für die ganze App";
    static volatile String wartungspreis = "Kostet extra, mit fester Laufzeit.";
    /** Der Store selbst, damit er sich genauso aktualisiert wie alle anderen Apps. */
    static App selbst;
    static volatile boolean prueft, offline;
    /** Zählt mit jedem neuen Katalog hoch, damit die Oberfläche ihn übernimmt. */
    static volatile int fassung;
    private static String gesetzt;

    private Laden() {}

    static void start(Context c) {
        ctx = c.getApplicationContext();
        selbst = new App();
        selbst.id = "oneberlinapps";
        selbst.name = "OneBerlinApps";
        selbst.kurz = "Dieser App Store";
        selbst.kategorie = "";
        selbst.suche = "";
        selbst.bewertung = "holdirapps";
        selbst.paket = ctx.getPackageName();
        selbst.version = BuildConfig.VERSION_NAME;
        selbst.minSdk = 26;
        selbst.json = BASIS + "oneberlinapps/version.json";
        selbst.signatur.addAll(Pruefer.eigene(ctx));
        String s = null;
        try (InputStream in = new FileInputStream(merker())) { s = liesAlles(in); setze(s); }
        catch (IOException | JSONException e) { s = null; }
        if (s == null) {
            try (InputStream in = ctx.getAssets().open("apps.json")) { setze(liesAlles(in)); }
            catch (IOException | JSONException e) { throw new IllegalStateException(e); }
        }
        setzeZahlen(werte().getString("zahlen", "{}"));
        abgleichen();
    }

    /** Downloads und Sterne den Apps zuordnen. */
    static void setzeZahlen(String s) {
        try {
            JSONObject o = new JSONObject(s).optJSONObject("apps");
            if (o == null) return;
            for (App a : alle()) {
                JSONObject x = o.optJSONObject(a.id);
                if (x == null) continue;
                a.bewertungen = x.optInt("bewertungen");
                a.sterne = x.optDouble("sterne", 0);
                a.downloads = x.optInt("downloads");
            }
        } catch (JSONException e) { /* ohne Zahlen */ }
    }

    static void holeZahlen() {
        try {
            String s = Netz.text(ZAHLEN + "zahlen");
            setzeZahlen(s);
            werte().edit().putString("zahlen", s).apply();
        } catch (IOException e) { setzeZahlen(werte().getString("zahlen", "{}")); }
    }

    static SharedPreferences werte() { return ctx.getSharedPreferences("werte", Context.MODE_PRIVATE); }

    private static File merker() { return new File(ctx.getFilesDir(), "apps-" + BuildConfig.VERSION_CODE + ".json"); }

    private static String liesAlles(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        Netz.kopiere(in, b, 4 << 20);
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }

    private static synchronized void setze(String s) throws JSONException {
        if (s.equals(gesetzt)) return;
        JSONObject o = new JSONObject(s);
        List<App> neu = new ArrayList<>();
        JSONArray l = o.getJSONArray("apps");
        for (int i = 0; i < l.length(); i++) {
            App a = App.lies(l.getJSONObject(i));
            if (a.paket.equals(ctx.getPackageName())) continue; // der Katalog bietet diesen Store im früheren Store an
            App alt = finde(a.id);
            if (alt != null) {
                if (alt.laeuft()) a = alt; // laufende Downloads nicht unterbrechen
                else { a.neu = alt.neu; a.url = alt.url; a.sha256 = alt.sha256; a.fehler = alt.fehler; }
            }
            neu.add(a);
        }
        if (neu.isEmpty()) throw new JSONException("Katalog leer");
        List<Partner> pl = new ArrayList<>();
        JSONArray p = o.optJSONArray("partner");
        for (int i = 0; p != null && i < p.length(); i++) {
            JSONObject x = p.getJSONObject(i);
            Partner y = new Partner();
            y.id = x.getString("id");
            y.name = x.getString("name");
            y.von = x.optString("von");
            y.symbol = x.optString("symbol");
            y.url = x.getString("url");
            pl.add(y);
        }
        apps = neu;
        partner = pl;
        if (!o.optString("bestellpreis").isEmpty()) bestellpreis = o.optString("bestellpreis");
        if (!o.optString("wartungspreis").isEmpty()) wartungspreis = o.optString("wartungspreis");
        gesetzt = s;
        fassung++;
    }

    static App finde(String id) {
        if (selbst != null && selbst.id.equals(id)) return selbst;
        for (App a : apps) if (a.id.equals(id)) return a;
        return null;
    }

    /** Welche Apps sind installiert, und in welcher Version? */
    static void abgleichen() {
        for (App a : alle()) {
            try { a.installiert = ctx.getPackageManager().getPackageInfo(a.paket, 0).versionName; if (a.installiert == null) a.installiert = "0"; }
            catch (PackageManager.NameNotFoundException e) { a.installiert = null; }
        }
        melde(false);
    }

    static List<App> alle() {
        List<App> l = new ArrayList<>(apps);
        l.add(selbst);
        return l;
    }

    static boolean alterStoreDa() {
        try { ctx.getPackageManager().getPackageInfo(ALTER_STORE, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    static List<App> updates() {
        List<App> l = new ArrayList<>();
        for (App a : alle()) if (a.hatUpdate() && Build.VERSION.SDK_INT >= a.minSdk) l.add(a);
        return l;
    }

    /** Holt Katalog und Versionen neu. */
    static void pruefen(Runnable danach) {
        if (prueft) { if (danach != null) haupt.post(danach); return; }
        prueft = true;
        melde(false);
        netz.execute(() -> {
            pruefenJetzt();
            prueft = false;
            haupt.post(() -> { abgleichen(); if (danach != null) danach.run(); });
        });
    }

    /** Wie oben, aber im aufrufenden Hintergrundfaden. */
    static void pruefenJetzt() {
        int gut = 0;
        try {
            String s = Netz.text(BASIS + KATALOG);
            setze(s);
            try (FileOutputStream o = new FileOutputStream(merker())) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
            gut++;
        } catch (IOException | JSONException e) { /* der gemerkte Katalog bleibt */ }
        for (App a : alle()) if (!a.laeuft()) try { quelle(a); gut++; } catch (IOException | JSONException | RuntimeException e) { /* Version aus dem Katalog bleibt */ }
        holeZahlen();
        offline = gut == 0;
        if (gut > 0) werte().edit().putLong("geprueft", System.currentTimeMillis()).apply();
    }

    /** Fragt die Quelle der App nach der neuesten Version und der Adresse der Datei. */
    static void quelle(App a) throws IOException, JSONException {
        if (a.github != null) {
            String repo = "https://github.com/mbverlagberlin-afk/" + a.github + "/releases/";
            // Leitet auf .../download/<Marke>/<Datei> weiter, ganz ohne Abfragelimit
            String z = Netz.ziel(repo + "latest/download/" + a.datei);
            int i = z.indexOf("/releases/download/"), j = z.lastIndexOf('/');
            if (i < 0 || j <= i + 19) throw new IOException("Noch keine Veröffentlichung");
            String marke = z.substring(i + 19, j);
            a.url = repo + "download/" + marke + "/" + a.datei;
            a.sha256 = null;
            a.neu = Version.ohneV(marke);
        } else {
            JSONObject o = new JSONObject(Netz.text(a.json));
            JSONArray d = o.optJSONArray("assets");
            String v = o.optString("version", o.optString("tag_name"));
            if (v.isEmpty()) throw new JSONException("Version fehlt");
            String u = d != null ? d.getJSONObject(0).getString("browser_download_url") : o.getString("apk");
            String h = d != null ? d.getJSONObject(0).optString("digest").replaceFirst("^sha256:", "") : o.optString("sha256");
            a.url = new URL(new URL(a.json), u).toString();
            a.sha256 = h.length() == 64 ? h : null;
            a.neu = Version.ohneV(v);
        }
    }

    /** Apps, die seit dem letzten Mal neu im Katalog sind. Beim ersten Mal gilt alles als bekannt. */
    static List<App> neueApps() {
        Set<String> bekannt = werte().getStringSet("bekannt", null), jetzt = new HashSet<>();
        List<App> l = new ArrayList<>();
        for (App a : apps) { jetzt.add(a.id); if (bekannt != null && !bekannt.contains(a.id)) l.add(a); }
        if (bekannt != null) jetzt.addAll(bekannt);
        werte().edit().putStringSet("bekannt", jetzt).apply();
        return l;
    }

    static void dazu(Horcher h) { horcher.add(h); }
    static void weg(Horcher h) { horcher.remove(h); }
    static void melde(boolean nurFortschritt) { haupt.post(() -> { for (Horcher h : horcher) h.geaendert(nurFortschritt); }); }
}
