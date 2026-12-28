package de.onemultimedia.bonblick;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Einkaufszettel, Bons und Preise. Liegt nur auf dem Handy. */
final class Daten extends SQLiteOpenHelper {
    private static final String NAME = "bonblick.db";
    private static final int STAND = 2;

    static final class Preis { long tag; String laden, einheit; int cent; }

    static final class Ware {
        long nr;
        String name;
        /** Neuester Preis zuerst. */
        final List<Preis> preise = new ArrayList<>();

        Preis neu() { return preise.isEmpty() ? null : preise.get(0); }
        /** Neuester Preis in diesem Laden, sonst null. */
        Preis in(String laden) { for (Preis p : preise) if (p.laden.equals(laden)) return p; return null; }
        /** Der jeweils neueste Preis pro Laden. */
        Map<String, Preis> laeden() { Map<String, Preis> m = new LinkedHashMap<>(); for (Preis p : preise) m.putIfAbsent(p.laden, p); return m; }
    }

    static final class Eintrag {
        long nr; String name, einheit; Ware ware; double menge; boolean erledigt;

        /** „kg“ oder leer für Stück. Steht nur „Bananen“ da, zählt die Einheit vom Preis: ein Kilo. */
        String einheit(Preis p) { return p != null && einheit.isEmpty() && menge == 1 ? p.einheit : einheit; }
        /** Drei Bananen sind keine drei Kilo: Ohne passende Einheit gibt es keinen Betrag, dann -1. */
        int betrag(Preis p) { return p == null || !einheit(p).equals(p.einheit) ? -1 : (int) Math.round(p.cent * menge); }
    }

    private final Context c;
    /** Nach Name sortiert. */
    final Map<Long, Ware> waren = new LinkedHashMap<>();
    final List<Eintrag> zettel = new ArrayList<>();
    final List<Bon> bons = new ArrayList<>();
    final Set<String> laeden = new LinkedHashSet<>();
    private final Map<String, Long> schluessel = new HashMap<>(), gemerkt = new HashMap<>();
    private final Map<String, String> netz = new HashMap<>();
    private final Map<Long, String> gruppen = new HashMap<>();

    Daten(Context c) { super(c, NAME, null, STAND); this.c = c; }

    @Override public void onConfigure(SQLiteDatabase d) { d.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE ware(nr INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        // Schreibweisen auf den Bons, die zu dieser Ware gehören
        d.execSQL("CREATE TABLE schluessel(text TEXT PRIMARY KEY, ware INTEGER NOT NULL REFERENCES ware ON DELETE CASCADE)");
        // Was der Nutzer auf dem Zettel damit meint, etwa „Milch“
        d.execSQL("CREATE TABLE gemerkt(text TEXT PRIMARY KEY, ware INTEGER NOT NULL REFERENCES ware ON DELETE CASCADE)");
        d.execSQL("CREATE TABLE bon(nr INTEGER PRIMARY KEY, laden TEXT NOT NULL, tag INTEGER NOT NULL, summe INTEGER NOT NULL)");
        d.execSQL("CREATE TABLE posten(nr INTEGER PRIMARY KEY, bon INTEGER NOT NULL REFERENCES bon ON DELETE CASCADE, ware INTEGER REFERENCES ware ON DELETE SET NULL, text TEXT NOT NULL, menge REAL NOT NULL, einheit TEXT NOT NULL, einzel INTEGER NOT NULL, betrag INTEGER NOT NULL, art INTEGER NOT NULL)");
        d.execSQL("CREATE INDEX posten_bon ON posten(bon)");
        d.execSQL("CREATE INDEX posten_ware ON posten(ware)");
        d.execSQL("CREATE TABLE zettel(nr INTEGER PRIMARY KEY, name TEXT NOT NULL, ware INTEGER REFERENCES ware ON DELETE SET NULL, menge REAL NOT NULL, einheit TEXT NOT NULL, erledigt INTEGER NOT NULL)");
        zwei(d);
    }

    @Override public void onUpgrade(SQLiteDatabase d, int alt, int neu) { if (alt < 2) zwei(d); }

    private static void zwei(SQLiteDatabase d) {
        // Welches Produkt aus der Internetliste gemeint ist. Leer: keines davon
        d.execSQL("CREATE TABLE netz(text TEXT PRIMARY KEY, produkt TEXT NOT NULL)");
        // Bereich für die Auswertung, wenn der Nutzer ihn geändert hat
        d.execSQL("CREATE TABLE gruppe(ware INTEGER PRIMARY KEY REFERENCES ware ON DELETE CASCADE, name TEXT NOT NULL)");
    }

    void lade() {
        SQLiteDatabase d = getReadableDatabase();
        waren.clear(); zettel.clear(); bons.clear(); laeden.clear(); schluessel.clear(); gemerkt.clear(); netz.clear(); gruppen.clear();
        try (Cursor q = d.rawQuery("SELECT nr, name FROM ware ORDER BY name COLLATE LOCALIZED", null)) {
            while (q.moveToNext()) { Ware w = new Ware(); w.nr = q.getLong(0); w.name = q.getString(1); waren.put(w.nr, w); }
        }
        try (Cursor q = d.rawQuery("SELECT p.ware, b.tag, b.laden, p.einheit, p.einzel FROM posten p JOIN bon b ON b.nr = p.bon WHERE p.art = 0 AND p.ware NOT NULL ORDER BY b.tag DESC, b.nr DESC, p.nr DESC", null)) {
            while (q.moveToNext()) {
                Ware w = waren.get(q.getLong(0));
                if (w == null) continue;
                Preis p = new Preis();
                p.tag = q.getLong(1); p.laden = q.getString(2); p.einheit = q.getString(3); p.cent = q.getInt(4);
                w.preise.add(p);
            }
        }
        try (Cursor q = d.rawQuery("SELECT text, ware FROM schluessel", null)) { while (q.moveToNext()) schluessel.put(q.getString(0), q.getLong(1)); }
        try (Cursor q = d.rawQuery("SELECT text, ware FROM gemerkt", null)) { while (q.moveToNext()) gemerkt.put(q.getString(0), q.getLong(1)); }
        try (Cursor q = d.rawQuery("SELECT text, produkt FROM netz", null)) { while (q.moveToNext()) netz.put(q.getString(0), q.getString(1)); }
        try (Cursor q = d.rawQuery("SELECT ware, name FROM gruppe", null)) { while (q.moveToNext()) gruppen.put(q.getLong(0), q.getString(1)); }
        try (Cursor q = d.rawQuery("SELECT nr, laden, tag, summe FROM bon ORDER BY tag DESC, nr DESC", null)) {
            while (q.moveToNext()) { Bon b = new Bon(); b.nr = q.getLong(0); b.laden = q.getString(1); b.tag = q.getLong(2); b.summe = q.getInt(3); bons.add(b); if (!b.laden.isEmpty()) laeden.add(b.laden); }
        }
        try (Cursor q = d.rawQuery("SELECT nr, name, ware, menge, erledigt, einheit FROM zettel ORDER BY erledigt, nr", null)) {
            while (q.moveToNext()) {
                Eintrag e = new Eintrag();
                e.nr = q.getLong(0); e.name = q.getString(1); e.ware = q.isNull(2) ? null : waren.get(q.getLong(2)); e.menge = q.getDouble(3); e.erledigt = q.getInt(4) == 1; e.einheit = q.getString(5);
                zettel.add(e);
            }
        }
    }

    // ---- Zettel ----

    /** Waren, in deren Namen alle eingetippten Wörter vorkommen. Beginnt ein Wort damit, steht die Ware weiter oben. */
    List<Ware> suche(String s) {
        String[] woerter = s.toLowerCase(Locale.GERMANY).trim().split("\\s+");
        List<Ware> vorn = new ArrayList<>(), hinten = new ArrayList<>();
        for (Ware w : waren.values()) {
            String n = " " + w.name.toLowerCase(Locale.GERMANY).replace('-', ' ');
            boolean alle = true, anfang = true;
            for (String t : woerter) { alle &= n.contains(t); anfang &= n.contains(" " + t); }
            if (alle) (anfang ? vorn : hinten).add(w);
        }
        vorn.addAll(hinten);
        return vorn;
    }

    /** Die Ware, die sicher gemeint ist: früher so zugeordnet oder genau gleich geschrieben, auf dem Bon oder als Name der Ware. */
    private Ware gemeint(String name) {
        String k = Leser.schluessel(name);
        Long nr = gemerkt.containsKey(k) ? gemerkt.get(k) : schluessel.get(k);
        if (nr != null) return waren.get(nr);
        if (!k.isEmpty()) for (Ware w : waren.values()) if (!w.preise.isEmpty() && Leser.schluessel(w.name).equals(k)) return w;
        return null;
    }

    /** Steht die Sache schon offen auf dem Zettel, wird nur die Menge größer. */
    void aufZettel(String name, Ware ware, double menge, String einheit) {
        if (ware == null) ware = gemeint(name);
        if (einheit.isEmpty() && menge == 1 && ware != null && ware.neu() != null) einheit = ware.neu().einheit;
        for (Eintrag e : zettel) if (!e.erledigt && e.einheit.equals(einheit) && (ware != null ? e.ware == ware : e.ware == null && Leser.schluessel(e.name).equals(Leser.schluessel(name)))) { menge(e, e.menge + menge, einheit); return; }
        ContentValues v = new ContentValues();
        v.put("name", name); v.put("ware", ware == null ? null : ware.nr); v.put("menge", menge); v.put("einheit", einheit); v.put("erledigt", 0);
        getWritableDatabase().insertOrThrow("zettel", null, v);
        lade();
    }

    void menge(Eintrag e, double m, String einheit) {
        getWritableDatabase().execSQL("UPDATE zettel SET menge = ?, einheit = ? WHERE nr = ?", new Object[]{Math.round(m * 1000) / 1000.0, einheit, e.nr});
        lade();
    }
    void erledigt(Eintrag e, boolean ja) { aendere(e.nr, "erledigt", ja ? 1 : 0); }
    void benenne(Eintrag e, String name) { aendere(e.nr, "name", name); }
    private void aendere(long nr, String feld, Object wert) { getWritableDatabase().execSQL("UPDATE zettel SET " + feld + " = ? WHERE nr = ?", new Object[]{wert, nr}); lade(); }

    /** Ordnet dem Eintrag eine Ware zu und merkt sich das fürs nächste Mal. */
    void ordne(Eintrag e, Ware w) {
        ContentValues v = new ContentValues();
        v.put("text", Leser.schluessel(e.name)); v.put("ware", w.nr);
        if (!Leser.schluessel(e.name).isEmpty()) getWritableDatabase().insertWithOnConflict("gemerkt", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        aendere(e.nr, "ware", w.nr);
    }

    void loese(Eintrag e) {
        getWritableDatabase().delete("netz", "text = ?", new String[]{Leser.schluessel(e.name)});
        getWritableDatabase().delete("gemerkt", "text = ?", new String[]{Leser.schluessel(e.name)});
        aendere(e.nr, "ware", null);
    }

    void vomZettel(Eintrag e) { getWritableDatabase().delete("zettel", "nr = ?", new String[]{"" + e.nr}); lade(); }
    void raeumeZettel() { getWritableDatabase().delete("zettel", "erledigt = 1", null); lade(); }

    // ---- Bons ----

    List<Bon.Posten> posten(long bon) {
        List<Bon.Posten> l = new ArrayList<>();
        try (Cursor q = getReadableDatabase().rawQuery("SELECT p.text, p.betrag, p.art, p.menge, p.einheit, p.einzel, w.name FROM posten p LEFT JOIN ware w ON w.nr = p.ware WHERE p.bon = ? ORDER BY p.nr", new String[]{"" + bon})) {
            while (q.moveToNext()) {
                Bon.Posten p = new Bon.Posten(q.isNull(6) ? q.getString(0) : q.getString(6), q.getInt(1), q.getInt(2));
                p.menge = q.getDouble(3); p.einheit = q.getString(4); p.einzel = q.getInt(5);
                l.add(p);
            }
        }
        return l;
    }

    /** Derselbe Bon noch einmal? */
    boolean gibtEs(Bon b) {
        for (Bon x : bons) if (x.tag == b.tag && x.laden.equals(b.laden) && x.summe == b.summe && posten(x.nr).size() == b.posten.size()) return true;
        return false;
    }

    /** Speichert den Bon und hakt auf dem Zettel ab, was darauf steht. Gibt zurück, wie viel abgehakt wurde. */
    int speichere(Bon b) {
        SQLiteDatabase d = getWritableDatabase();
        int haken = 0;
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("laden", b.laden); v.put("tag", b.tag); v.put("summe", b.summe);
            long nr = d.insertOrThrow("bon", null, v);
            for (Bon.Posten p : b.posten) {
                Long ware = p.art == Bon.WARE ? ware(d, p.text) : null;
                v = new ContentValues();
                v.put("bon", nr); v.put("ware", ware); v.put("text", p.text); v.put("menge", p.menge); v.put("einheit", p.einheit); v.put("einzel", p.einzel); v.put("betrag", p.betrag); v.put("art", p.art);
                d.insertOrThrow("posten", null, v);
                if (ware == null) continue;
                v = new ContentValues();
                v.put("erledigt", 1);
                haken += d.update("zettel", v, "ware = ? AND erledigt = 0", new String[]{"" + ware});
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        lade();
        return haken;
    }

    private long ware(SQLiteDatabase d, String name) {
        String k = Leser.schluessel(name);
        if (k.isEmpty()) k = name;
        Long da = schluessel.get(k);
        if (da != null) return da;
        ContentValues v = new ContentValues();
        v.put("name", name);
        long nr = d.insertOrThrow("ware", null, v);
        v = new ContentValues();
        v.put("text", k); v.put("ware", nr);
        d.insertWithOnConflict("schluessel", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        schluessel.put(k, nr);
        return nr;
    }

    void loesche(Bon b) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("bon", "nr = ?", new String[]{"" + b.nr});
            // Waren ohne Preis und ohne Platz auf dem Zettel braucht niemand mehr
            d.execSQL("DELETE FROM ware WHERE nr NOT IN (SELECT ware FROM posten WHERE ware NOT NULL) AND nr NOT IN (SELECT ware FROM zettel WHERE ware NOT NULL)");
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        lade();
    }

    // ---- Waren ----

    /** Gibt es den neuen Namen schon, werden beide Waren zu einer. Gibt die Nummer der Ware zurück. */
    long benenne(Ware w, String name) {
        Ware ziel = null;
        for (Ware x : waren.values()) if (x != w && x.name.equalsIgnoreCase(name)) ziel = x;
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            if (ziel == null) d.execSQL("UPDATE ware SET name = ? WHERE nr = ?", new Object[]{name, w.nr});
            else {
                for (String t : new String[]{"posten", "schluessel", "gemerkt", "zettel"}) d.execSQL("UPDATE " + t + " SET ware = ? WHERE ware = ?", new Object[]{ziel.nr, w.nr});
                d.execSQL("DELETE FROM ware WHERE nr = ?", new Object[]{w.nr});
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        String k = netz.get(Leser.schluessel(w.name));
        if (k != null && !netz.containsKey(Leser.schluessel(name))) merkeProdukt(name, k.isEmpty() ? null : Preisnetz.mit(k));
        lade();
        return ziel == null ? w.nr : ziel.nr;
    }

    /** Laden für den Preis: gewünschter Laden zuerst, sonst der neueste Preis überhaupt. */
    static Preis preis(Ware w, String laden) {
        if (w == null) return null;
        Preis p = laden == null ? null : w.in(laden);
        return p != null ? p : w.neu();
    }

    // ---- Preise aus dem Internet ----

    /** Das Produkt aus der Internetliste: vom Nutzer gewählt oder eindeutig, sonst null. */
    Preisnetz.Produkt produkt(String name) {
        String k = netz.get(Leser.schluessel(name));
        if (k == null) return Preisnetz.sicher(name);
        return k.isEmpty() ? null : Preisnetz.mit(k);
    }

    void merkeProdukt(String name, Preisnetz.Produkt p) {
        ContentValues v = new ContentValues();
        v.put("text", Leser.schluessel(name)); v.put("produkt", p == null ? "" : p.kennung);
        getWritableDatabase().insertWithOnConflict("netz", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        lade();
    }

    // ---- Ausgaben ----

    static final class Ausgabe { Ware ware; String name, laden, gruppe; int betrag; long tag; }

    /** Alle Zeilen der Bons von diesem bis zu jenem Tag, beide eingeschlossen. */
    List<Ausgabe> ausgaben(long von, long bis) {
        List<Ausgabe> l = new ArrayList<>();
        long bon = -1;
        String zuletzt = Gruppen.SONST;
        try (Cursor q = getReadableDatabase().rawQuery("SELECT p.bon, p.ware, p.text, p.betrag, p.art, b.laden, b.tag FROM posten p JOIN bon b ON b.nr = p.bon WHERE b.tag BETWEEN ? AND ? ORDER BY b.tag DESC, p.bon, p.nr", new String[]{"" + von, "" + bis})) {
            while (q.moveToNext()) {
                Ausgabe a = new Ausgabe();
                a.ware = q.isNull(1) ? null : waren.get(q.getLong(1));
                a.name = a.ware == null ? q.getString(2) : a.ware.name;
                a.betrag = q.getInt(3); a.laden = q.getString(5); a.tag = q.getLong(6);
                if (q.getLong(0) != bon) { bon = q.getLong(0); zuletzt = Gruppen.SONST; }
                // Ein Rabatt gehört zur Ware darüber
                if (q.getInt(4) == Bon.PFAND) a.gruppe = Gruppen.PFAND;
                else if (q.getInt(4) == Bon.RABATT) a.gruppe = zuletzt;
                else a.gruppe = zuletzt = gruppe(a.ware, a.name, a.laden);
                l.add(a);
            }
        }
        return l;
    }

    String gruppe(Ware w, String name, String laden) {
        String g = w == null ? null : gruppen.get(w.nr);
        return g != null ? g : Gruppen.von(name, laden);
    }

    void setzeGruppe(Ware w, String name) {
        ContentValues v = new ContentValues();
        v.put("ware", w.nr); v.put("name", name);
        getWritableDatabase().insertWithOnConflict("gruppe", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        lade();
    }

    // ---- Sicherung ----

    void sichere(Uri ziel) throws IOException {
        close(); // schreibt alles in eine einzige Datei
        try (InputStream in = new FileInputStream(c.getDatabasePath(NAME)); OutputStream out = c.getContentResolver().openOutputStream(ziel, "wt")) {
            if (out == null) throw new IOException();
            Netz.kopiere(in, out, 500 << 20);
        }
    }

    /** Ersetzt alle Daten. Vorher wird geprüft, ob die Datei wirklich von Bonblick stammt. */
    void hole(Uri quelle) throws IOException {
        File neu = c.getDatabasePath("neu.db"), da = c.getDatabasePath(NAME), alt = c.getDatabasePath("alt.db");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(quelle); OutputStream out = new FileOutputStream(neu)) {
                if (in == null) throw new IOException();
                Netz.kopiere(in, out, 500 << 20);
            }
            byte[] kopf = new byte[15];
            try (InputStream in = new FileInputStream(neu)) { if (in.read(kopf) < 15 || !new String(kopf, java.nio.charset.StandardCharsets.US_ASCII).equals("SQLite format 3")) throw new IOException(); }
            try (SQLiteDatabase d = SQLiteDatabase.openDatabase(neu.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
                if (d.getVersion() < 1 || d.getVersion() > STAND || !d.isDatabaseIntegrityOk()) throw new IOException();
                for (String t : new String[]{"SELECT nr, name FROM ware", "SELECT text, ware FROM schluessel", "SELECT text, ware FROM gemerkt", "SELECT nr, laden, tag, summe FROM bon",
                        "SELECT nr, bon, ware, text, menge, einheit, einzel, betrag, art FROM posten", "SELECT nr, name, ware, menge, einheit, erledigt FROM zettel"}) d.rawQuery(t + " LIMIT 1", null).close();
            } catch (SQLiteException e) { throw new IOException(e); }
            close();
            alt.delete();
            if (da.exists() && !da.renameTo(alt)) throw new IOException();
            if (!neu.renameTo(da)) { alt.renameTo(da); throw new IOException(); }
            SQLiteDatabase.deleteDatabase(alt);
        } finally { SQLiteDatabase.deleteDatabase(neu); lade(); }
    }

    static List<Ware> liste(Collection<Ware> w) { List<Ware> l = new ArrayList<>(); for (Ware x : w) if (!x.preise.isEmpty()) l.add(x); return l; }
}
