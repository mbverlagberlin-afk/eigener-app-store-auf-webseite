package de.onemultimedia.bonblick;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Die Wochenangebote der Läden. Wie bei Preisnetz kommt immer die ganze Liste aufs Handy, gesucht wird nur dort. */
final class Angebote {
    static final class Angebot {
        String name, menge, laden, gruppe;
        int cent;
        long von, bis;
        private String[] worte;
        String ganz() { return menge.isEmpty() ? name : name + ", " + menge; }
        boolean gilt() { long h = LocalDate.now().toEpochDay(); return von <= h && h <= bis; }
        Daten.Preis preis() { return Preisnetz.preis(laden, cent, von); }
    }

    private static volatile List<Angebot> liste = Collections.emptyList();
    private static final long HALBER_TAG = 12 * 3600_000L;

    private Angebote() {}

    /** Alles, was heute oder später gilt. Abgelaufenes verschwindet auch ohne Internet. */
    static List<Angebot> alle() {
        long heute = LocalDate.now().toEpochDay();
        List<Angebot> l = new ArrayList<>();
        for (Angebot a : liste) if (a.bis >= heute) l.add(a);
        return l;
    }

    static synchronized boolean lade(Context c) {
        File f = new File(c.getFilesDir(), "angebote.json"), frisch = new File(c.getFilesDir(), "angebote.neu");
        boolean neu = false;
        if (liste.isEmpty() && f.exists()) try { liste = lies(f); neu = true; } catch (IOException | JSONException | RuntimeException e) { f.delete(); }
        if (f.exists() && Math.abs(System.currentTimeMillis() - f.lastModified()) < HALBER_TAG) return neu;
        try {
            Netz.lade(BuildConfig.PREISE.replace("preise.json", "angebote.json"), frisch, null);
            List<Angebot> l = lies(frisch);
            if (l.isEmpty() || !frisch.renameTo(f)) return neu;
            liste = l;
            return true;
        } catch (IOException | JSONException | RuntimeException e) { return neu; }
        finally { frisch.delete(); }
    }

    private static List<Angebot> lies(File f) throws IOException, JSONException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) { Netz.kopiere(in, b, 10 << 20); }
        JSONArray q = new JSONObject(new String(b.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("angebote");
        List<Angebot> l = new ArrayList<>(q.length());
        for (int i = 0; i < q.length(); i++) {
            JSONArray x = q.getJSONArray(i);
            l.add(angebot(x.getString(0), x.getString(1), x.getString(2), x.getInt(3), LocalDate.parse(x.getString(4)).toEpochDay(), LocalDate.parse(x.getString(5)).toEpochDay()));
        }
        return l;
    }

    static Angebot angebot(String name, String menge, String laden, int cent, long von, long bis) {
        Angebot a = new Angebot();
        a.name = name; a.menge = menge; a.laden = laden; a.cent = cent; a.von = von; a.bis = bis;
        a.gruppe = Gruppen.von(name, laden);
        a.worte = worte(name);
        return a;
    }

    static Set<String> laeden() { Set<String> s = new LinkedHashSet<>(); for (Angebot a : alle()) s.add(a.laden); return s; }

    static List<Angebot> suche(String s) { return suche(alle(), s); }

    /** Jedes gesuchte Wort muss als ganzes Wort, in der Mehrzahl oder am Ende eines Wortes stehen: „Milch“ findet „H-Milch“ und „Vollmilch“, aber keinen „Milchreis“. */
    static List<Angebot> suche(List<Angebot> alle, String s) {
        String[] w = worte(s);
        List<Angebot> l = new ArrayList<>();
        if (w.length == 0) return l;
        for (Angebot a : alle) {
            boolean ja = true;
            for (String x : w) { boolean da = false; for (String y : a.worte) da |= passt(x, y); ja &= da; }
            if (ja) l.add(a);
        }
        l.sort((a, b) -> a.cent - b.cent);
        return l;
    }

    private static boolean passt(String x, String y) {
        if (x.equals(y)) return true;
        if (x.length() < 4) return false;
        return y.endsWith(x) || mehrzahl(x, y) || mehrzahl(y, x);
    }

    private static boolean mehrzahl(String kurz, String lang) { return kurz.length() >= 4 && lang.startsWith(kurz) && lang.substring(kurz.length()).matches("e|n|en|er|s"); }

    /** Vom Zettel übernommene Angebote stehen dort mit ihrem ganzen Namen. */
    static Angebot genau(String name, String laden) {
        Angebot r = null;
        for (Angebot a : alle()) if (a.ganz().equalsIgnoreCase(name) && (r == null || a.laden.equals(laden) || !r.laden.equals(laden) && a.von < r.von)) r = a;
        return r;
    }

    private static String[] worte(String s) {
        List<String> l = new ArrayList<>();
        for (String t : Gruppen.flach(s).split("[^a-z0-9]+")) if (t.length() > 1 && !l.contains(t)) l.add(t);
        return l.toArray(new String[0]);
    }
}
