package de.onemultimedia.bonblick;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Ein Einkauf mit seinen Zeilen. Geld steht immer in Cent. */
final class Bon {
    static final int WARE = 0, PFAND = 1, RABATT = 2;

    static final class Posten {
        String text, einheit = "";
        double menge = 1;
        /** Preis für ein Stück oder ein Kilo. */
        int einzel, betrag, art;

        Posten(String text, int betrag, int art) { this.text = text; this.betrag = betrag; this.einzel = betrag; this.art = art; }
    }

    long nr;
    String laden = "";
    /** Tage seit 1970, 0 wenn nicht erkannt. */
    long tag;
    /** Summe laut Bon, -1 wenn nicht erkannt. */
    int summe = -1;
    /** Nur beim Lesen: Beträge und Mengen, die zu keiner Ware passten. */
    int offen;
    /** Nur beim Lesen: erste Zeile mit einer Ware. Darüber steht der Laden. */
    int kopf;
    final List<Posten> posten = new ArrayList<>();

    int gerechnet() { int s = 0; for (Posten p : posten) s += p.betrag; return s; }

    String json() {
        try {
            JSONArray a = new JSONArray();
            for (Posten p : posten) a.put(new JSONArray().put(p.text).put(p.einheit).put(p.menge).put(p.einzel).put(p.betrag).put(p.art));
            return new JSONObject().put("laden", laden).put("tag", tag).put("summe", summe).put("posten", a).toString();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static Bon aus(String s) throws JSONException {
        JSONObject j = new JSONObject(s);
        Bon b = new Bon();
        b.laden = j.getString("laden");
        b.tag = j.getLong("tag");
        b.summe = j.getInt("summe");
        JSONArray a = j.getJSONArray("posten");
        for (int i = 0; i < a.length(); i++) {
            JSONArray z = a.getJSONArray(i);
            Posten p = new Posten(z.getString(0), z.getInt(4), z.getInt(5));
            p.einheit = z.getString(1);
            p.menge = z.getDouble(2);
            p.einzel = z.getInt(3);
            b.posten.add(p);
        }
        return b;
    }
}
