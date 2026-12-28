package de.onemultimedia.bonblick;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** Nachgebaute Bons in der Schreibweise verschiedener Läden. */
public class LeserTest {
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);

    private static Bon lies(String... z) { return Leser.lies(Arrays.asList(z), HEUTE); }
    private static String kurz(Bon b) {
        StringBuilder s = new StringBuilder();
        for (Bon.Posten p : b.posten) s.append(p.text).append('|').append(p.menge).append(p.einheit).append('|').append(p.einzel).append('|').append(p.betrag).append('|').append(p.art).append('\n');
        return s.toString();
    }
    private static void passt(Bon b, String laden, String tag, int summe, String posten) {
        assertEquals(posten, kurz(b));
        assertEquals(laden, b.laden);
        assertEquals(summe, b.summe);
        assertEquals(summe, b.gerechnet());
        assertEquals(tag, LocalDate.ofEpochDay(b.tag).toString());
    }

    @Test public void rewe() {
        passt(lies("REWE", "Musterstr. 12", "12345 Berlin", "UID Nr.: DE812706034", "EUR", "BIO VOLLM. 3,8% 2,58 B", "2 Stk x 1,29", "PFAND 0,25 EURO 0,50 A *", "2 Stk x 0,25",
                "BANANE CHIQUITA 1,23 B", "0,616 kg x 1,99 EUR/kg", "COLA 1,5L 1,79 A", "Rabatt -0,30 A", "LEERGUT -0,75 A *", "--------------------", "SUMME EUR 5,05", "====================", "Geg. Mastercard EUR 5,05",
                "Steuer % Netto Steuer Brutto", "A= 19,0% 1,04 0,20 1,24", "Gesamtbetrag 4,75 0,40 5,05", "22.12.2026 18:22 Bon-Nr.:4711"),
                "REWE", "2026-12-22", 505,
                "BIO VOLLM. 3,8%|2.0|129|258|0\nPFAND 0,25 EURO|2.0|25|50|1\nBANANE CHIQUITA|0.616kg|199|123|0\nCOLA 1,5L|1.0|179|179|0\nRabatt|1.0|-30|-30|2\nLEERGUT|1.0|-75|-75|1\n");
    }

    @Test public void lidl() {
        passt(lies("Lidl", "Hauptstraße 5", "10827 Berlin", "EUR", "Vollmilch 3,5% 1,09 x 2 2,18 A", "Preisvorteil -0,20", "Bananen lose 1,23 A", "0,616 kg x 1,99 EUR/kg", "Weizenbrötchen 0,19 x 4 0,76 A", "zu zahlen 3,97",
                "Karte 3,97", "MWST% MWST + Netto = Brutto", "A 7 % 0,26 3,71 3,97", "0815 123456/01 23.12.26 09:12"),
                "Lidl", "2026-12-23", 397, "Vollmilch 3,5%|2.0|109|218|0\nPreisvorteil|1.0|-20|-20|2\nBananen lose|0.616kg|199|123|0\nWeizenbrötchen|4.0|19|76|0\n");
    }

    @Test public void aldiMitNummernUndMengeDavor() {
        passt(lies("ALDI SÜD", "Bahnhofstr. 1", "2 x 1,29", "481516 Haferdrink Barista 2,58 1", "708123 Eier Freiland 10er 2,99 1", "Summe EUR 5,57", "Datum 19.12.26 Uhrzeit 17:44:10 Uhr"),
                "ALDI", "2026-12-19", 557, "Haferdrink Barista|2.0|129|258|0\nEier Freiland 10er|1.0|299|299|0\n");
    }

    @Test public void edekaMitGewichtDavor() {
        passt(lies("EDEKA Müller", "Tel. 030/123456", "€", "0,412 kg x 14,90 €/kg", "Gouda jung 6,14 B", "2 x 0,99", "Joghurt Natur 1,98 B", "SUMME € 8,12", "Bar € 10,00", "Rückgeld € -1,88", "21.12.26 11:03 2 1 4711"),
                "EDEKA", "2026-12-21", 812, "Gouda jung|0.412kg|1490|614|0\nJoghurt Natur|2.0|99|198|0\n");
    }

    @Test public void dm() {
        passt(lies("dm-drogerie markt", "Karl-Marx-Str. 1", "20.12.2026 15:01 1234/1 567", "2x 0,95 Balea Handseife 1,90 1", "Denkmit Geschirrtabs 3,45 1", "SUMME EUR 5,35", "VISA EUR -5,35"),
                "dm", "2026-12-20", 535, "Balea Handseife|2.0|95|190|0\nDenkmit Geschirrtabs|1.0|345|345|0\n");
    }

    @Test public void kauflandMitNamenDarueber() {
        passt(lies("Kaufland", "Preis EUR", "K-Bio Tofu natur", "2 * 1,49 2,98 B", "Tomaten Rispe", "0,532 kg 2,49 EUR/kg 1,32 B", "K-Classic Mehl 0,79 B", "Zwischensumme 5,09", "Summe 5,09", "Kartenzahlung 5,09", "18.12.26 08:30"),
                "Kaufland", "2026-12-18", 509, "K-Bio Tofu natur|2.0|149|298|0\nTomaten Rispe|0.532kg|249|132|0\nK-Classic Mehl|1.0|79|79|0\n");
    }

    @Test public void nettoAlsLadenUndSummeMitAnzahl() {
        passt(lies("Netto Marken-Discount", "Butter 250g 1,79 B", "3 x Mineralwasser 0,87 A", "SUMME [4] 2,66", "Netto 2,40 Steuer 0,26", "17.12.2026 12:00"),
                "Netto", "2026-12-17", 266, "Butter 250g|1.0|179|179|0\nMineralwasser|3.0|29|87|0\n");
    }

    @Test public void verleseneZiffern() {
        passt(lies("PENNY", "Toast l,29 B", "Quark O,99 B", "Apfelsaft 1,5l 1 ,49 A", "Limo 1,0l 1.19 A*", "SUMME", "4,96", "16.12.26 10:10"),
                "PENNY", "2026-12-16", 496, "Toast|1.0|129|129|0\nQuark|1.0|99|99|0\nApfelsaft 1,5l|1.0|149|149|0\nLimo 1,0l|1.0|119|119|0\n");
    }

    @Test public void unbekannterLaden() {
        Bon b = lies("Obst & Gemüse Yilmaz", "Hermannstr. 10", "Oliven 3,50", "Fladenbrot 1,20", "Total 4,70", "15.12.2026");
        assertEquals("Obst & Gemüse Yilmaz", b.laden);
        assertEquals(470, b.summe);
        assertEquals(470, b.gerechnet());
    }

    @Test public void keinBon() { assertTrue(lies("Hallo Welt", "Ein Foto vom Hund").posten.isEmpty()); assertTrue(lies().posten.isEmpty()); }

    @Test public void datumInDerZukunftZaehltNicht() { assertEquals(0, lies("REWE", "Milch 1,29", "Mindestens haltbar 01.05.2027").tag); }

    @Test public void langerBonAufZweiFotos() {
        List<String> a = Arrays.asList("REWE", "Milch 1,29 B", "Brot 2,49 B", "Käse 3,99 B", "Butter 1,79 B", "But");
        List<String> b = Arrays.asList("ot 2,4", "Kase 3,99 B", "Butler 1,79 B", "Eier 2,99 B", "SUMME EUR 12,55");
        Bon x = Leser.lies(Leser.verbinde(a, b), HEUTE);
        assertEquals(5, x.posten.size());
        assertEquals(1255, x.gerechnet());
        assertEquals(1255, x.summe);
        assertEquals(4, Leser.verbinde(Arrays.asList("Milch 1,29", "Brot 2,49"), Arrays.asList("Seife 0,95", "Nudeln 0,79")).size());
    }

    @Test public void schieferBonWirdGerade() {
        double k = .06; // die rechte Spalte liegt eine ganze Zeile tiefer
        java.util.List<Leser.Wort> w = new java.util.ArrayList<>();
        String[][] z = {{"Milch", "1,29"}, {"Brot", "2,49"}, {"Eier", "2,99"}, {"Butter", "1,79"}};
        for (int i = 0; i < 4; i++) for (int s = 0; s < 2; s++) { int x = s * 700, y = (int) (i * 42 + k * x); w.add(new Leser.Wort(z[i][s], x, y, x + 120, y + 30, s == 0 ? k : Double.NaN)); }
        assertEquals(Arrays.asList("Milch 1,29", "Brot 2,49", "Eier 2,99", "Butter 1,79"), Leser.zeilen(w));
    }
}
