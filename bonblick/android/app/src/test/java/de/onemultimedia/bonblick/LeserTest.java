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
        assertEquals(Leser.verbinde(a, b), Leser.verbinde(b, a)); // Reihenfolge der Fotos ist egal
        Bon x = Leser.lies(Leser.verbinde(a, b), HEUTE);
        assertEquals(5, x.posten.size());
        assertEquals(1255, x.gerechnet());
        assertEquals(1255, x.summe);
        assertEquals(4, Leser.verbinde(Arrays.asList("Milch 1,29", "Brot 2,49"), Arrays.asList("Seife 0,95", "Nudeln 0,79")).size());
    }

    private static final String[] REWE = {"REWE", "Musterstr. 12", "|EUR", "BIO VOLLMILCH 3,8%|2,58 B", "   2 Stk x    1,29", "PFAND 0,25 EURO|0,50 A *", "   2 Stk x    0,25", "BANANEN|1,23 B", "   0,616 kg x    1,99 EUR/kg", "DINKELBROT 500G|2,79 B",
            "GOUDA JUNG SCHEIBEN|2,49 B", "KAFFEE CREMA 1KG|11,99 B", "SPUELMITTEL ZITRONE|0,95 A", "Rabatt|-1,00 B", "", "SUMME            EUR|21,53", "", "Geg. Mastercard  EUR|21,53", "Steuer  %    Netto  Steuer  Brutto", "A= 19,0%      1,22    0,23    1,45", "22.12.2026   18:22   Bon-Nr.:4711"};
    private static final String[] LIDL = {"Lidl", "Hauptstraße 5", "|EUR", "Bio Vollmilch 3,8%   1,15 x 2|2,30 A", "Eier Freiland 10er|2,99 A", "Bananen|1,16 A", "   0,616 kg x 1,89   EUR/kg", "Butter mild 250g|1,79 A", "Preisvorteil|-0,30", "Tomaten Rispe|1,98 A", "Mineralwasser still|0,29 B", "",
            "zu zahlen|10,21", "Karte|10,21", "MWST%   MWST  +  Netto  =  Brutto", "A  7 %   0,65    9,27     9,92", "4711 012345/03  27.12.26 09:12"};

    /** Setzt einen Bon mit fester Schrift, wölbt und dreht ihn und liefert die Wörter so, wie die Texterkennung sie sieht. */
    private static List<Leser.Wort> foto(String[] zeilen, double grad, double bogen, java.util.Random r) {
        List<Leser.Wort> alle = new java.util.ArrayList<>();
        double c = Math.cos(Math.toRadians(grad)), s = Math.sin(Math.toRadians(grad));
        int spalten = 38, z = 20, hoch = 48, nr = 0;
        for (int i = 0; i < zeilen.length; i++) {
            int t = zeilen[i].indexOf('|');
            String links = t < 0 ? zeilen[i] : zeilen[i].substring(0, t), rechts = t < 0 ? "" : zeilen[i].substring(t + 1);
            StringBuilder voll = new StringBuilder(links);
            while (voll.length() < spalten - rechts.length()) voll.append(' ');
            voll.append(rechts);
            // Lücken ab drei Zeichen trennen für die Texterkennung zwei Zeilen
            java.util.regex.Matcher teil = java.util.regex.Pattern.compile("\\S+(?: {1,2}\\S+)*").matcher(voll);
            while (teil.find()) {
                nr++;
                double[] a = dreh(teil.start() * z, i * hoch, c, s, bogen, spalten * z), b = dreh(teil.end() * z, i * hoch, c, s, bogen, spalten * z);
                double n = b[0] - a[0] > 3 * 30 ? (b[1] - a[1]) / (b[0] - a[0]) + r.nextGaussian() * .004 : Double.NaN;
                java.util.regex.Matcher wort = java.util.regex.Pattern.compile("\\S+").matcher(teil.group());
                while (wort.find()) {
                    double[] p = dreh((teil.start() + wort.start()) * z, i * hoch, c, s, bogen, spalten * z), q = dreh((teil.start() + wort.end()) * z, i * hoch, c, s, bogen, spalten * z);
                    int zittern = (int) Math.round(r.nextGaussian() * 1.5);
                    alle.add(new Leser.Wort(wort.group(), (int) p[0], (int) Math.min(p[1], q[1]) + zittern, (int) q[0], (int) Math.max(p[1], q[1]) + 30 + zittern, n, (int) a[0], (int) b[0], nr));
                }
            }
        }
        return alle;
    }
    private static double[] dreh(double x, double y, double c, double s, double bogen, double breit) { y += bogen * Math.sin(x / breit * Math.PI); return new double[]{500 + x * c - y * s, 500 + x * s + y * c}; }

    /** Lange Bons ohne Mengenangaben: Hier verraten nur Neigung und Summe, welcher Preis wohin gehört. */
    @Test public void vieleZufaelligeBons() {
        java.util.Random r = new java.util.Random(7);
        int gut = 0, still = 0;
        for (int n = 0; n < 200; n++) {
            int zahl = 3 + r.nextInt(25), summe = 0;
            String[] z = new String[zahl + 5];
            z[0] = "PENNY"; z[1] = "|EUR";
            StringBuilder soll = new StringBuilder();
            for (int i = 0; i < zahl; i++) {
                String name = ("Ware" + (char) ('A' + i) + (char) ('a' + r.nextInt(26)) + " natur fein gross extra").substring(0, 7 + r.nextInt(17)).trim();
                int c = 29 + r.nextInt(900);
                summe += c;
                z[i + 2] = name + "|" + String.format("%d,%02d B", c / 100, c % 100);
                soll.append(name).append("|1.0|").append(c).append('|').append(c).append("|0\n");
            }
            z[zahl + 2] = "SUMME|" + String.format("%d,%02d", summe / 100, summe % 100); z[zahl + 3] = "Karte|" + String.format("%d,%02d", summe / 100, summe % 100); z[zahl + 4] = "22.12.2026   18:22   Bon-Nr.:4711";
            Bon b = Leser.lies(Leser.zeilen(foto(z, r.nextDouble() * 10 - 5, r.nextDouble() * 40 - 20, r)), HEUTE);
            if (soll.toString().equals(kurz(b)) && b.summe == summe) gut++; else if (b.summe == b.gerechnet()) still++;
        }
        System.out.println("Zufällige Bons richtig: " + gut + " von 200, falsch trotz passender Summe: " + still);
        assertTrue("" + gut, gut >= 196);
        assertEquals(0, still);
    }

    /** Der erste Teil eines langen Bons: ohne Summe, ohne Mengen. */
    @Test public void teileOhneSumme() {
        java.util.Random r = new java.util.Random(11);
        int gut = 0;
        long zeit = System.nanoTime();
        for (int n = 0; n < 200; n++) {
            int zahl = 8 + r.nextInt(18);
            String[] z = new String[zahl + 3];
            z[0] = "ALDI"; z[1] = "12345 Berlin"; z[2] = "|EUR";
            StringBuilder soll = new StringBuilder();
            for (int i = 0; i < zahl; i++) {
                String name = ("Ware" + (char) ('A' + i) + (char) ('a' + r.nextInt(26)) + " natur fein gross extra").substring(0, 7 + r.nextInt(17)).trim();
                int c = 29 + r.nextInt(900);
                z[i + 3] = name + "|" + String.format("%d,%02d A", c / 100, c % 100);
                soll.append(name).append("|1.0|").append(c).append('|').append(c).append("|0\n");
            }
            if (soll.toString().equals(kurz(Leser.lies(Leser.zeilen(foto(z, r.nextDouble() * 10 - 5, r.nextDouble() * 40 - 20, r)), HEUTE)))) gut++;
        }
        System.out.println("Teile ohne Summe richtig: " + gut + " von 200, je " + (System.nanoTime() - zeit) / 200_000_000.0 + " ms");
        assertTrue("" + gut, gut >= 190);
    }

    @Test public void verwechselteZeichen() {
        Bon b = Leser.lies(java.util.Arrays.asList("ALDI", "0livenöl nativ 7,77 A", "Zwiebeln lkg 0,59 A", "Cola 0,5l 0,99 A", "Kaffee 100g 1,50 A", "Summe 10,85"), HEUTE);
        assertEquals("Olivenöl nativ|1.0|777|777|0\nZwiebeln 1kg|1.0|59|59|0\nCola 0,5l|1.0|99|99|0\nKaffee 100g|1.0|150|150|0\n", kurz(b));
    }

    @Test public void schiefUndGewoelbt() {
        int alle = 0, gut = 0;
        StringBuilder schlecht = new StringBuilder();
        for (String[] bon : new String[][]{REWE, LIDL}) for (int grad = -7; grad <= 7; grad++) for (int bogen = -30; bogen <= 30; bogen += 10) {
            Bon b = Leser.lies(Leser.zeilen(foto(bon, grad, bogen, new java.util.Random(grad * 100 + bogen))), HEUTE);
            String soll = bon == REWE ? "BIO VOLLMILCH 3,8%|2.0|129|258|0\nPFAND 0,25 EURO|2.0|25|50|1\nBANANEN|0.616kg|199|123|0\nDINKELBROT 500G|1.0|279|279|0\nGOUDA JUNG SCHEIBEN|1.0|249|249|0\nKAFFEE CREMA 1KG|1.0|1199|1199|0\nSPUELMITTEL ZITRONE|1.0|95|95|0\nRabatt|1.0|-100|-100|2\n"
                    : "Bio Vollmilch 3,8%|2.0|115|230|0\nEier Freiland 10er|1.0|299|299|0\nBananen|0.616kg|189|116|0\nButter mild 250g|1.0|179|179|0\nPreisvorteil|1.0|-30|-30|2\nTomaten Rispe|1.0|198|198|0\nMineralwasser still|1.0|29|29|0\n";
            alle++;
            if (soll.equals(kurz(b)) && b.summe == b.gerechnet()) gut++; else schlecht.append(bon[0]).append(' ').append(grad).append("°/").append(bogen).append("  ");
        }
        System.out.println("Schieflagen richtig gelesen: " + gut + " von " + alle + "  " + schlecht);
        assertEquals(schlecht.toString(), alle, gut);
    }

    private static Bon echt(String s) {
        Bon b = Leser.lies(Leser.zeilen(EchteBons.worte(s)), HEUTE);
        assertEquals(b.gerechnet(), b.summe);
        assertEquals(0, b.offen);
        return b;
    }

    @Test public void echterBonGerade() {
        Bon b = echt(EchteBons.GERADE);
        assertEquals("ZIEGENFRISCHKAES|1.0|219|219|0\nWURZELBROT HELL|1.0|119|119|0\nJA! EIERSALAT|1.0|89|89|0\nHUMMUS TAHINI|1.0|199|199|0\nFEIGE BLAU|2.0|49|98|0\nKAROTTE M. GRUEN|1.0|99|99|0\nBIO EIER M/L|1.0|329|329|0\nSCHLEFI BORDEL..|2.0|219|438|0\nPESTO ROSSO|1.0|199|199|0\nLEERGUT EINWEG|3.0|-25|-75|1\nLEERG. MW V. ST|6.0|-8|-48|1\n", kurz(b));
        assertEquals(1666, b.summe);
    }

    @Test public void echterBonSehrSchief() {
        Bon b = echt(EchteBons.SCHIEF);
        assertEquals(3364, b.summe);
        assertEquals("CALIFORNIA TERIY X01|1.0|695|695|0\nHERBSTBOX X01|1.0|1995|1995|0\nTOMATE DIVINO|1.0|249|249|0\nJA! MARKENBUTTER|2.0|135|270|0\nNIVEA|1.0|155|155|0\n", kurz(b));
    }

    @Test public void echterBonMitZwischensummeUndGesperrterSumme() { Bon b = echt(EchteBons.ALDI); assertEquals(1897, b.summe); assertEquals(3, b.posten.size()); }

    @Test public void echterBonMitUeberschriftenUndGewicht() {
        Bon b = echt(EchteBons.KAUFLAND);
        assertEquals(2364, b.summe);
        assertEquals(13, b.posten.size());
        assertTrue(kurz(b).contains("Schweineschnitzel|0.329kg|380|125|0"));
    }

    @Test public void nurWasUeberDerSummeSteht() {
        Bon b = lies("ALDI SÜD", "Milch 1,19 A", "Brot 2,29 A", "S u m m e 3,48", "Kartenzahlung 3,48", "Pfandbon 4,00", "Rabattkarte 9,99", "A 7,0% Netto 3,25 MwSt 0,23");
        assertEquals(2, b.posten.size());
        assertEquals(348, b.summe);
    }

    @Test public void bereiche() {
        String[][] w = {{"BIO VOLLMILCH 3,8%", "Milch, Käse und Eier"}, {"Apfelsaft", "Getränke"}, {"Schweineschnitzel", "Fleisch, Wurst und Fisch"}, {"Vollmilchschokolade", "Süßes und Snacks"}, {"Riesling", "Getränke"}, {"ZIEGENFRISCHKAES", "Milch, Käse und Eier"},
                {"WURZELBROT HELL", "Brot und Backwaren"}, {"KAROTTE M. GRUEN", "Obst und Gemüse"}, {"Eisbergsalat", "Obst und Gemüse"}, {"K.XXL.Katzennahr.", "Tierbedarf"}, {"Super E5", "Tanken"}, {"Toilettenpapier", "Haushalt und Drogerie"}, {"Basmatireis", "Vorräte und Fertiges"}, {"Gutschein", "Sonstiges"}};
        for (String[] x : w) assertEquals(x[0], x[1], Gruppen.von(x[0], "REWE"));
        assertEquals(Gruppen.DROGERIE, Gruppen.von("Balea XY", "dm"));
    }

    @Test public void internetpreisNurWennEindeutig() {
        List<Preisnetz.Produkt> vorher = Preisnetz.alle;
        try {
            Preisnetz.alle = Arrays.asList(new Preisnetz.Produkt("ja! Markenbutter", "250 g"), new Preisnetz.Produkt("Bio Eier", "6 Stück"), new Preisnetz.Produkt("Bio Eier", "10 Stück"), new Preisnetz.Produkt("Barilla Pesto Rosso", "200 g"));
            assertEquals("ja! Markenbutter", Preisnetz.sicher("JA! MARKENBUTTER 250G").name);
            org.junit.Assert.assertNull(Preisnetz.sicher("BIO EIER M/L"));
            org.junit.Assert.assertNull(Preisnetz.sicher("PESTO ROSSO"));
            assertEquals("Barilla Pesto Rosso", Preisnetz.aehnlich("PESTO ROSSO").get(0).name);
        } finally { Preisnetz.alle = vorher; }
    }
}
