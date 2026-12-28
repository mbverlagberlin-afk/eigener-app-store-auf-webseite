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
import java.util.List;

/**
 * Preise aus dem Internet. Die Läden selbst bieten keine offene Schnittstelle an, die Preise stammen von Freiwilligen (Open Prices, Lizenz ODbL).
 * Geladen wird immer die ganze Liste. Verglichen wird auf dem Handy, deshalb erfährt niemand, was eingekauft wurde.
 */
final class Preisnetz {
    static final class Produkt {
        final String name, menge, kennung;
        /** Neuester Preis je Laden, günstigster zuerst. */
        final List<Daten.Preis> preise = new ArrayList<>();
        private final String flach;
        private final String[] worte;

        Produkt(String name, String menge) { this.name = name; this.menge = menge; kennung = name + "|" + menge; flach = " " + Gruppen.flach(name).replaceAll("[^a-z0-9]+", " ").trim(); worte = worte(name); }
        String ganz() { return menge.isEmpty() || flach.contains(" " + menge.toLowerCase().replace(" ", "")) ? name : name + ", " + menge; }
        Daten.Preis in(String laden) { for (Daten.Preis p : preise) if (p.laden.equals(laden)) return p; return null; }
        /** Im gewünschten Laden, sonst der günstigste. */
        Daten.Preis preis(String laden) { Daten.Preis p = laden == null ? null : in(laden); return p != null ? p : preise.isEmpty() ? null : preise.get(0); }
    }

    static volatile List<Produkt> alle = Collections.emptyList();
    private static final long TAG = 24 * 3600_000L;

    private Preisnetz() {}

    /** Liest die Liste vom Handy und holt höchstens einmal am Tag eine neue. Gibt zurück, ob es etwas Neues gibt. */
    static synchronized boolean lade(Context c) {
        File f = new File(c.getFilesDir(), "preise.json");
        boolean neu = false;
        if (alle.isEmpty() && f.exists()) try { alle = lies(f); neu = true; } catch (IOException | JSONException | RuntimeException e) { f.delete(); }
        if (f.exists() && Math.abs(System.currentTimeMillis() - f.lastModified()) < TAG) return neu;
        File frisch = new File(c.getFilesDir(), "preise.neu");
        try {
            Netz.lade(BuildConfig.PREISE, frisch, null);
            List<Produkt> l = lies(frisch);
            if (l.isEmpty() || !frisch.renameTo(f)) return neu;
            alle = l;
            return true;
        } catch (IOException | JSONException | RuntimeException e) { return neu; }
        finally { frisch.delete(); }
    }

    private static List<Produkt> lies(File f) throws IOException, JSONException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) { Netz.kopiere(in, b, 20 << 20); }
        JSONArray a = new JSONObject(new String(b.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("waren");
        List<Produkt> l = new ArrayList<>(a.length());
        for (int i = 0; i < a.length(); i++) {
            JSONArray w = a.getJSONArray(i), q = w.getJSONArray(2);
            Produkt p = new Produkt(w.getString(0), w.getString(1));
            for (int j = 0; j < q.length(); j++) p.preise.add(preis(q.getJSONArray(j).getString(0), q.getJSONArray(j).getInt(1), LocalDate.parse(q.getJSONArray(j).getString(2)).toEpochDay()));
            p.preise.sort((x, y) -> x.cent - y.cent);
            l.add(p);
        }
        return l;
    }

    static Daten.Preis preis(String laden, int cent, long tag) { Daten.Preis p = new Daten.Preis(); p.laden = laden; p.cent = cent; p.tag = tag; p.einheit = ""; return p; }

    static Produkt mit(String kennung) { for (Produkt p : alle) if (p.kennung.equals(kennung)) return p; return null; }

    /** Alle eingetippten Wörter müssen vorkommen. Wo sie am Wortanfang stehen, zuerst. */
    static List<Produkt> suche(String s) {
        String[] w = Gruppen.flach(s).replaceAll("[^a-z0-9]+", " ").trim().split(" ");
        List<Produkt> vorn = new ArrayList<>(), hinten = new ArrayList<>();
        if (w[0].isEmpty()) return vorn;
        for (Produkt p : alle) {
            boolean ja = true, anfang = true;
            for (String t : w) { ja &= p.flach.contains(t); anfang &= p.flach.contains(" " + t); }
            if (ja) (anfang ? vorn : hinten).add(p);
        }
        vorn.sort((a, b) -> a.worte.length - b.worte.length);
        vorn.addAll(hinten);
        return vorn;
    }

    /** Was gemeint sein könnte, auch bei Abkürzungen vom Bon. Das Beste zuerst. */
    static List<Produkt> aehnlich(String bon) {
        String[] w = worte(bon);
        List<Object[]> l = new ArrayList<>();
        for (Produkt p : alle) {
            double gut = 0;
            for (String a : w) for (String b : p.worte) if (passt(a, b)) { gut += Math.min(a.length(), 8); break; }
            if (gut >= 4) l.add(new Object[]{gut - p.worte.length * .5, p});
        }
        l.sort((a, b) -> Double.compare((double) b[0], (double) a[0]));
        List<Produkt> r = new ArrayList<>();
        for (Object[] o : l.subList(0, Math.min(30, l.size()))) r.add((Produkt) o[1]);
        return r;
    }

    /** Nur wenn jedes Wort auf beiden Seiten passt und genau ein Produkt übrig bleibt. Ein falscher Vergleich wäre schlimmer als keiner. */
    static Produkt sicher(String bon) {
        String[] w = worte(bon);
        if (w.length < 2) return null;
        Produkt r = null;
        for (Produkt p : alle) {
            if (p.worte.length != w.length) continue;
            boolean ja = true;
            for (String a : w) { boolean da = false; for (String b : p.worte) da |= passt(a, b); ja &= da; }
            for (String b : p.worte) { boolean da = false; for (String a : w) da |= passt(a, b); ja &= da; }
            if (!ja) continue;
            if (r != null) return null;
            r = p;
        }
        return r;
    }

    private static boolean passt(String bon, String b) { return bon.equals(b) || bon.length() >= 4 && b.startsWith(bon) || b.length() >= 4 && bon.startsWith(b); }

    /** Wörter ohne Mengen: „JA! Markenbutter 250g“ wird zu „ja“, „markenbutter“. */
    private static String[] worte(String s) {
        List<String> l = new ArrayList<>();
        for (String t : Gruppen.flach(s).replaceAll("\\d+(?:[.,]\\d+)?\\s*(?:g|kg|ml|l|cl|er|stk|st|%)?(?![a-z])", " ").split("[^a-z0-9]+")) if (t.length() > 1 && !l.contains(t)) l.add(t);
        return l.toArray(new String[0]);
    }
}
