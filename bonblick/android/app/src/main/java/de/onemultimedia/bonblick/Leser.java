package de.onemultimedia.bonblick;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Versteht den Text eines Kassenbons: Laden, Datum, Waren mit Preis und Menge, Pfand, Rabatte und die Summe. */
final class Leser {
    private Leser() {}

    // ---- Vom Foto zu Zeilen ----

    static final class Wort {
        final String text;
        final int l, o, r, u;
        /** Neigung der Zeile, aus der das Wort stammt, oder NaN bei kurzen Zeilen. Dazu ihr linkes und rechtes Ende. */
        final double neigung;
        final int zl, zr;
        /** Wörter mit gleicher Nummer hat die Texterkennung schon als eine Zeile erkannt. Sie bleiben zusammen. */
        final int zeile;

        Wort(String text, int l, int o, int r, int u, double neigung, int zl, int zr, int zeile) { this.text = text; this.l = l; this.o = o; this.r = r; this.u = u; this.neigung = neigung; this.zl = zl; this.zr = zr; this.zeile = zeile; }
        double mitte() { return (o + u) / 2.0; }
        int hoch() { return u - o; }
    }

    private static final class Reihe {
        double y;
        final List<Wort> w = new ArrayList<>();
    }

    /**
     * Fasst zusammen, was auf gleicher Höhe steht: links die Ware, rechts der Preis.
     * Fotos sind schief und Bons wölben sich. Aus der Neigung der Zeilen folgt ungefähr, wie weit die Preise verrutscht sind.
     * Rund um diesen Wert werden mehrere Lagen probiert. Es gewinnt die, bei der Mengen und Summe am besten aufgehen.
     */
    static List<String> zeilen(List<Wort> alle) {
        if (alle.isEmpty()) return new ArrayList<>();
        int l = Integer.MAX_VALUE, r = 0, o = Integer.MAX_VALUE, u = 0;
        List<Integer> hoehen = new ArrayList<>();
        for (Wort w : alle) { l = Math.min(l, w.l); r = Math.max(r, w.r); o = Math.min(o, w.o); u = Math.max(u, w.u); hoehen.add(w.hoch()); }
        hoehen.sort(null);
        double mx = (l + r) / 2.0, my = (o + u) / 2.0, breit = Math.max(1, r - l), hoch = Math.max(1, u - o), h = Math.max(1, hoehen.get(hoehen.size() / 2));
        double[] k = lage(alle, mx, my, breit, hoch);
        // Von der wahrscheinlichsten Lage nach außen. Geht alles auf, ist sofort Schluss.
        List<double[]> lagen = new ArrayList<>();
        for (int i = -9; i <= 9; i++) for (int j = -3; j <= 3; j++) lagen.add(new double[]{i * .2, j * .5, .25 * Math.abs(i * .2) + .15 * Math.abs(j * .5)});
        lagen.sort(Comparator.comparingDouble(a -> a[2]));
        List<String> beste = null;
        double hoechst = 0;
        Set<List<String>> bekannt = new HashSet<>();
        for (double[] p : lagen) {
            List<String> z = reihen(alle, k[0] + p[0] * h, k[1], k[2] + p[1] * h, mx, my, breit, hoch);
            if (!bekannt.add(z)) continue;
            Bon b = lies(z);
            if (geht(b)) return z;
            double wert = guete(b) - p[2];
            if (beste == null || wert > hoechst) { beste = z; hoechst = wert; }
        }
        return beste;
    }

    /** Schräge, ihre Änderung von oben nach unten und Wölbung, geschätzt aus der Neigung aller längeren Zeilen. */
    private static double[] lage(List<Wort> alle, double mx, double my, double breit, double hoch) {
        List<Double> n = new ArrayList<>();
        for (Wort w : alle) if (!Double.isNaN(w.neigung)) n.add(w.neigung);
        if (n.isEmpty()) return new double[3];
        n.sort(null);
        double mitte = n.get(n.size() / 2);
        // Kleinste Quadrate. Der Zusatz auf der Diagonale hält Änderung und Wölbung klein, wenn wenige Zeilen da sind.
        double[][] m = new double[3][4];
        m[1][1] = 1; m[2][2] = 1;
        for (Wort w : alle) {
            if (Double.isNaN(w.neigung) || Math.abs(w.neigung - mitte) > .12) continue;
            double[] x = {1, (w.mitte() - my) / hoch, 2 * ((w.zl + w.zr) / 2.0 - mx) / breit};
            for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) m[i][j] += x[i] * x[j]; m[i][3] += x[i] * w.neigung * breit; }
        }
        if (m[0][0] == 0) return new double[]{mitte * breit, 0, 0};
        for (int i = 0; i < 3; i++) {
            for (int z = i + 1; z < 3; z++) { double f = m[z][i] / m[i][i]; for (int j = i; j < 4; j++) m[z][j] -= f * m[i][j]; }
        }
        double[] e = new double[3];
        for (int i = 2; i >= 0; i--) { e[i] = m[i][3]; for (int j = i + 1; j < 3; j++) e[i] -= m[i][j] * e[j]; e[i] /= m[i][i]; }
        return e;
    }

    private static List<String> reihen(List<Wort> alle, double schraeg, double aenderung, double bogen, double mx, double my, double breit, double hoch) {
        Map<Integer, Reihe> stuecke = new LinkedHashMap<>();
        for (Wort w : alle) {
            double x = ((w.l + w.r) / 2.0 - mx) / breit, y = w.mitte() - (schraeg + aenderung * (w.mitte() - my) / hoch) * x - bogen * x * x;
            Reihe t = stuecke.computeIfAbsent(w.zeile, n -> new Reihe());
            t.w.add(w);
            t.y += (y - t.y) / t.w.size();
        }
        List<Reihe> lage = new ArrayList<>(stuecke.values()), reihen = new ArrayList<>();
        lage.sort(Comparator.comparingDouble(a -> a.y));
        int teile = 0;
        for (Reihe t : lage) {
            Reihe r = reihen.isEmpty() ? null : reihen.get(reihen.size() - 1);
            if (r == null || t.y - r.y > Math.min(t.w.get(0).hoch(), r.w.get(r.w.size() - 1).hoch()) * .55) { r = new Reihe(); reihen.add(r); teile = 0; }
            r.w.addAll(t.w);
            r.y += (t.y - r.y) / ++teile;
        }
        List<String> fertig = new ArrayList<>();
        for (Reihe r : reihen) {
            r.w.sort(Comparator.comparingInt(a -> a.l));
            StringBuilder s = new StringBuilder();
            for (Wort w : r.w) s.append(s.length() == 0 ? "" : " ").append(w.text);
            fertig.add(s.toString());
        }
        return fertig;
    }

    private static boolean geht(Bon b) { return b.posten.size() > 1 && b.offen == 0 && (b.summe == b.gerechnet() || b.summe < 0 && b.posten.size() > 4); }

    /** Wie gut die Zeilen als Bon aufgehen. */
    static double guete(List<String> zeilen) { return guete(lies(zeilen)); }
    private static double guete(Bon b) { return (b.posten.size() > 1 && b.summe == b.gerechnet() ? 30 : 0) + b.posten.size() - 1.5 * b.offen; }

    /** Hängt den nächsten Teil eines langen Bons an. Was auf beiden Fotos steht, zählt nur einmal. */
    static List<String> verbinde(List<String> a, List<String> b) {
        List<String> l = naht(a, b);
        // Die Dateiauswahl liefert mehrere Fotos in beliebiger Reihenfolge
        if (l == null) l = naht(b, a);
        if (l != null) return l;
        l = new ArrayList<>(a);
        l.addAll(b);
        return l;
    }

    /** Fügt an der Stelle zusammen, an der das Ende von a und der Anfang von b gleich sind. Null, wenn es keine gibt. */
    private static List<String> naht(List<String> a, List<String> b) {
        // Angeschnittene Zeilen am Rand dürfen fehlen
        for (int k = Math.min(25, Math.min(a.size(), b.size())); k > 0; k--)
            for (int ende = 0; ende <= 2; ende++)
                for (int anfang = 0; anfang <= 2; anfang++) {
                    int von = a.size() - ende - k;
                    if (von < 0 || anfang + k > b.size()) continue;
                    double summe = 0;
                    boolean passt = true;
                    for (int i = 0; i < k && passt; i++) {
                        double g = gleich(a.get(von + i), b.get(anfang + i));
                        summe += g;
                        passt = g > .55;
                    }
                    if (!passt || summe / k < (k == 1 ? .9 : .8) || k == 1 && a.get(von).length() < 8) continue;
                    List<String> l = new ArrayList<>(a.subList(0, a.size() - ende));
                    l.addAll(b.subList(anfang + k, b.size()));
                    return l;
                }
        return null;
    }

    static double gleich(String a, String b) {
        a = schluessel(a);
        b = schluessel(b);
        int n = Math.max(a.length(), b.length());
        if (n == 0) return 0;
        int[] v = new int[b.length() + 1];
        for (int j = 0; j < v.length; j++) v[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int schraeg = v[0];
            v[0] = i;
            for (int j = 1; j < v.length; j++) {
                int neu = Math.min(Math.min(v[j], v[j - 1]) + 1, schraeg + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                schraeg = v[j];
                v[j] = neu;
            }
        }
        return 1 - (double) v[b.length()] / n;
    }

    /** Gleiche Ware, gleicher Schlüssel: ohne Groß und Klein, Satzzeichen und die üblichen Verwechslungen beim Lesen. */
    static String schluessel(String s) {
        s = s.toLowerCase(Locale.GERMANY).replace('ä', 'a').replace('ö', 'o').replace('ü', 'u').replace("ß", "ss")
                .replace('0', 'o').replace('1', 'l').replace('i', 'l').replace('|', 'l').replace('5', 's').replace('8', 'b');
        return s.replaceAll("[^a-z0-9]", "");
    }

    // ---- Von Zeilen zum Einkauf ----

    private static final String GELD = "\\d{1,4}\\s?[.,]\\s?\\d{2}", MAL = "\\s*[xX×*]\\s*";
    /** Am Ende steht der Betrag, dahinter oft ein Buchstabe für die Steuer. */
    private static final Pattern ZEILE = Pattern.compile("^(.*?)(?<![\\d.,])([-–—]\\s?)?(" + GELD + ")\\s*([-–—])?\\s*(?:EUR|€)?\\s*(?:[A-Z\\d]{1,2}|[A-Z]{1,2}\\s?[*#]?|[*#])?\\s*[*.]?$");
    private static final Pattern STUECK = Pattern.compile("(?i)^\\W*(\\d{1,3})\\s*(?:st(?:k|ck|ück|uck)?\\.?)?" + MAL + "(?:EUR|€)?\\s*(" + GELD + ")\\s*(?:EUR|€)?(?:\\s*/?\\s*st(?:k|ck|ück)?\\.?)?\\s*(.*)$");
    private static final Pattern STUECK_HINTEN = Pattern.compile("(?i)^(.*?)\\s+(" + GELD + ")\\s*(?:EUR|€)?" + MAL + "(\\d{1,3})\\s*(?:st(?:k|ck|ück)?\\.?)?$");
    private static final Pattern STUECK_MITTE = Pattern.compile("(?i)^(.*?\\p{L}.*?)\\s+(\\d{1,3})\\s*(?:st(?:k|ck|ück)?\\.?)?" + MAL + "(" + GELD + ")\\s*(?:EUR|€)?$");
    private static final Pattern STUECK_VORN = Pattern.compile("^(\\d{1,2})\\s*[xX×]\\s+(.*\\p{L}.*)$");
    private static final Pattern GEWICHT = Pattern.compile("(?i)^(.*?)(\\d{1,3}\\s?[.,]\\s?\\d{3})\\s*kg\\s*[x×*]?\\s*(?:EUR|€)?\\s*(" + GELD + ")\\s*(?:EUR|€)?\\s*(?:/\\s*(?:1\\s*)?kg)?\\s*(.*)$");
    private static final String SUMMENWORT = "(?:gesamt\\s?-?\\s?summe|gesamt\\s?betrag|gesamt|summe|su[mn]{2}e|zu\\s?zah[l1i]en|zah[l1i]betrag|endbetrag|rechnungsbetrag|betrag|total)";
    private static final Pattern SUMME = Pattern.compile("(?i)^\\W*" + SUMMENWORT + "(?:\\s*(?:EUR|€|inkl\\.?|MwSt\\.?|\\[?\\(?\\d{1,3}\\)?\\]?(?:\\s*(?:art(?:ikel)?|pos(?:ten)?)\\.?)?|[:=]))*\\s*$");
    private static final Pattern ZWISCHEN = Pattern.compile("(?i)^\\W*(zwischen|zw\\W|z\\W?summe|netto\\s?summe|waren\\s?wert|teilsumme|subtotal|posten\\b|anzahl)");
    /** Ab hier kommen Bezahlung und Steuer, keine Waren mehr. */
    private static final Pattern SCHLUSS = Pattern.compile("(?i)^\\W*(geg\\b|gegeben|bar\\b|bargeld|r[üu]ckgeld|wechselgeld|mwst|steuer|girocard|ec[- ]|kartenzahlung|karte\\b|visa\\b|mastercard|kreditkarte|maestro|v ?pay|bezahlt)");
    private static final Pattern RABATT = Pattern.compile("(?i)rabatt|preisvorteil|nachlass|coupon|gutschein|ersparnis|storno|skonto|treuepunkte|aktionsvorteil");
    private static final Pattern PFAND = Pattern.compile("(?i)pfand|leergut");
    private static final Pattern KEIN_NAME = Pattern.compile("(?i)^\\W*(eur|euro|€|preis.*|bezeichnung.*|artikel|menge.*|kasse.*|bon\\b.*|beleg.*|uid.*|tel.*|ust.*|st\\.?-?nr.*|\\d{5} .*|.*stra(ß|ss)e.*|.*str\\. ?\\d+.*)\\W*$");
    private static final Pattern TAG = Pattern.compile("(?<!\\d)(\\d{1,2})\\s?[./-]\\s?(\\d{1,2})\\s?[./-]\\s?(20\\d{2}|\\d{2})(?!\\d)"), ISO = Pattern.compile("(20\\d{2})-(\\d{2})-(\\d{2})"), ZEIT = Pattern.compile("\\d{1,2}:\\d{2}");
    /** Muster und Name. Die mit ! kommen auch in Warennamen vor und zählen nur im Kopf des Bons. */
    private static final String[][] LAEDEN = {
            {"rewe", "REWE"}, {"nahkauf", "nahkauf"}, {"marktkauf", "Marktkauf"}, {"edeka|e ?center|e ?neukauf", "EDEKA"}, {"lidl", "Lidl"}, {"aldi", "ALDI"}, {"penny", "PENNY"}, {"kaufland", "Kaufland"},
            {"rossmann", "ROSSMANN"}, {"tegut", "tegut"}, {"alnatura", "Alnatura"}, {"bio ?company", "BIO COMPANY"}, {"denn'?s", "denns BioMarkt"}, {"famila", "famila"}, {"budni\\w*", "BUDNI"},
            {"getr[äa]nke ?hoffmann", "Getränke Hoffmann"}, {"trinkgut", "trinkgut"}, {"woolworth", "Woolworth"}, {"tedi", "TEDi"}, {"ikea", "IKEA"}, {"bauhaus", "BAUHAUS"}, {"hornbach", "HORNBACH"},
            {"!netto", "Netto"}, {"!dm", "dm"}, {"!norma", "NORMA"}, {"!globus", "GLOBUS"}, {"!m[üu]ller", "Müller"}, {"!hit", "HIT"}, {"!action", "Action"}, {"!obi", "OBI"}, {"!toom", "toom"}, {"!combi", "Combi"}, {"!real", "real"}};

    private static final Map<String, Pattern> LADENMUSTER = new ConcurrentHashMap<>();

    static int cent(String s) {
        s = s.replaceAll("\\s", "").replace(',', '.');
        return (int) Math.round(Double.parseDouble(s) * 100);
    }

    /** Verwechselt das Lesen O mit 0 oder l mit 1, lässt sich das nur im Betrag am Zeilenende sicher sagen. */
    private static final Pattern VERLESEN = Pattern.compile("(?<![\\p{L}\\d.,])([\\dOoIl|]{1,4})\\s?[.,]\\s?([\\dOo]{2})(?=\\s*(?:EUR|€)?\\s*[A-Z\\d]?\\s?[*#]?\\s*$)");

    static String glatt(String s) {
        s = s.replaceAll("(?<=\\d[.,]) (?=\\d)|(?<=\\d) (?=[.,]\\d{2}(?!\\d))", "").replaceAll("\\s+", " ").trim();
        Matcher m = VERLESEN.matcher(s);
        if (m.find() && m.group(1).matches(".*\\d.*|[OoIl|]") )
            s = s.substring(0, m.start()) + m.group(1).replaceAll("[Oo]", "0").replaceAll("[Il|]", "1") + "," + m.group(2).replaceAll("[Oo]", "0") + s.substring(m.end());
        return s;
    }

    private static final Pattern ZWEI = Pattern.compile("\\s" + GELD + "$");

    private static final class Menge { double wie; String einheit, rest = ""; int einzel; }

    static Bon lies(List<String> zeilen, LocalDate heute) {
        Bon b = lies(zeilen);
        b.laden = laden(zeilen, b.kopf);
        b.tag = tag(zeilen, heute);
        return b;
    }

    /** Nur Waren und Summe, ohne Laden und Datum. */
    private static Bon lies(List<String> zeilen) {
        Bon b = new Bon();
        Menge vorab = null;
        String name = null;
        boolean summeFolgt = false, fertig = false;
        int kopf = zeilen.size();
        for (int i = 0; i < zeilen.size() && !fertig; i++) {
            String s = glatt(zeilen.get(i));
            Matcher z = ZEILE.matcher(s);
            boolean preis = z.matches() && !(TAG.matcher(s).find() && ZEIT.matcher(s).find());
            if (!preis) {
                if (SUMME.matcher(s).matches()) { summeFolgt = !b.posten.isEmpty(); continue; }
                // Gewicht oder Stückzahl ohne Betrag am Ende, etwa „0,616 kg x 1,99 EUR/kg“
                Menge m = menge(s, null);
                if (m != null) { if (!passend(b, m)) { if (vorab != null) b.offen++; vorab = m; } name = null; continue; }
                if (!b.posten.isEmpty() && SCHLUSS.matcher(s).find()) break;
                if (name != null && !b.posten.isEmpty()) b.offen++;
                name = buchstaben(s) >= 3 && !KEIN_NAME.matcher(s).matches() ? s : null;
                continue;
            }
            String vorn = z.group(1).trim();
            int betrag = cent(z.group(3));
            boolean minus = z.group(2) != null || z.group(4) != null;
            if (summeFolgt && buchstaben(vorn) == 0) { b.summe = betrag; break; }
            summeFolgt = false;
            if (SUMME.matcher(vorn).matches()) {
                // Manche Kassen drucken vor den Waren schon „Betrag“ als Überschrift
                if (b.posten.isEmpty()) continue;
                b.summe = minus ? -betrag : betrag;
                fertig = true;
                continue;
            }
            if (ZWISCHEN.matcher(vorn).find()) continue;
            if (!b.posten.isEmpty() && SCHLUSS.matcher(vorn).find()) break;
            if (b.posten.isEmpty()) kopf = Math.min(kopf, i);

            // Reine Mengenzeile: „2 Stk x 0,65“, auch mit Betrag dahinter „2 x 0,65 1,30 A“
            Menge nur = menge(s, null), mit = menge(vorn, betrag);
            if (mit == null && nur != null) { if (!passend(b, nur)) { if (vorab != null) b.offen++; vorab = nur; } name = null; continue; }
            Bon.Posten p;
            if (mit != null && mit.rest.isEmpty()) {
                if (name == null) { if (!passend(b, mit)) { b.offen++; vorab = mit; } continue; }
                p = new Bon.Posten(sauber(name), betrag, Bon.WARE);
                setze(p, mit);
            } else {
                String text = mit != null ? mit.rest : vorn;
                Matcher m;
                p = new Bon.Posten("", betrag, Bon.WARE);
                if (mit != null) setze(p, mit);
                else if ((m = STUECK_HINTEN.matcher(text)).matches() && cent(m.group(2)) * Integer.parseInt(m.group(3)) == betrag) { text = m.group(1); stueck(p, Integer.parseInt(m.group(3)), cent(m.group(2))); }
                else if ((m = STUECK_MITTE.matcher(text)).matches() && cent(m.group(3)) * Integer.parseInt(m.group(2)) == betrag) { text = m.group(1); stueck(p, Integer.parseInt(m.group(2)), cent(m.group(3))); }
                else if ((m = STUECK_VORN.matcher(text)).matches() && Integer.parseInt(m.group(1)) > 0 && betrag % Integer.parseInt(m.group(1)) == 0) { text = m.group(2); stueck(p, Integer.parseInt(m.group(1)), betrag / Integer.parseInt(m.group(1))); }
                p.text = sauber(text);
                // Der Name steht bei manchen Läden eine Zeile höher
                if (buchstaben(p.text) < 2) { if (name == null) { b.offen++; continue; } p.text = sauber(name); name = null; }
                // Zwei Beträge in einer Zeile, die nichts miteinander zu tun haben
                if (ZWEI.matcher(text).find() && !PFAND.matcher(text).find()) b.offen++;
            }
            if (vorab != null && p.menge == 1 && Math.abs(vorab.wie * vorab.einzel - betrag) <= 1.01) setze(p, vorab);
            else if (vorab != null) b.offen++;
            vorab = null;
            name = null;
            if (PFAND.matcher(p.text).find()) p.art = Bon.PFAND;
            else if (minus || RABATT.matcher(p.text).find()) { p.art = Bon.RABATT; minus = true; }
            if (minus) { p.betrag = -betrag; p.einzel = -p.einzel; }
            b.posten.add(p);
        }
        if (vorab != null) b.offen++;
        b.kopf = kopf;
        return b;
    }

    private static void stueck(Bon.Posten p, int wie, int einzel) { p.menge = wie; p.einzel = einzel; }
    private static void setze(Bon.Posten p, Menge m) { p.menge = m.wie; p.einheit = m.einheit; p.einzel = m.einzel; }

    /** Gehört die Mengenzeile zur Ware darüber? */
    private static boolean passend(Bon b, Menge m) {
        if (b.posten.isEmpty()) return false;
        Bon.Posten p = b.posten.get(b.posten.size() - 1);
        if (p.menge != 1 || !p.einheit.isEmpty() || Math.abs(m.wie * m.einzel - Math.abs(p.betrag)) > 1.01) return false;
        setze(p, m);
        if (p.betrag < 0) p.einzel = -p.einzel;
        return true;
    }

    /** Erkennt Gewicht und Stückzahl. Mit Betrag muss die Rechnung aufgehen. Was sonst in der Zeile steht, kommt in rest. */
    private static Menge menge(String s, Integer betrag) {
        Matcher g = GEWICHT.matcher(s), k = STUECK.matcher(s);
        Menge m = new Menge();
        if (g.matches()) {
            m.wie = Double.parseDouble(g.group(2).replaceAll("\\s", "").replace(',', '.'));
            m.einheit = "kg";
            m.einzel = cent(g.group(3));
            m.rest = buchstaben(g.group(1)) >= 2 ? g.group(1).trim() : buchstaben(g.group(4)) >= 2 ? g.group(4).trim() : "";
        } else if (k.matches()) {
            m.wie = Integer.parseInt(k.group(1));
            m.einheit = "";
            m.einzel = cent(k.group(2));
            m.rest = buchstaben(k.group(3)) >= 2 ? k.group(3).trim() : "";
        } else return null;
        if (m.wie <= 0) return null;
        if (betrag == null) return m.rest.isEmpty() || m.rest.length() < 3 ? m : null;
        return Math.abs(m.wie * m.einzel - betrag) <= 1.01 ? m : null;
    }

    private static int buchstaben(String s) { int n = 0; for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) n++; return n; }

    private static String sauber(String s) {
        s = s.replaceAll("^\\W*\\d{4,}\\s+(?=.*\\p{L})", "").replaceAll("^[^\\p{L}\\d]+|[^\\p{L}\\d%.)]+$", "").replaceAll("(?i)\\s+(EUR|€)$", "").trim();
        // Die Texterkennung verwechselt gern Null und O sowie Eins und l
        s = s.replaceAll("(?<![\\p{L}\\d.,])0(?=\\p{Ll}{2})", "O").replaceAll("\\bl(?=(?:kg|KG|Kg)\\b)", "1");
        return s.length() > 60 ? s.substring(0, 60).trim() : s;
    }

    private static String laden(List<String> zeilen, int kopf) {
        for (int lauf = 0; lauf < 2; lauf++)
            for (int i = 0; i < (lauf == 0 ? Math.min(kopf, zeilen.size()) : zeilen.size()); i++) {
                String wer = null;
                int wo = Integer.MAX_VALUE;
                for (String[] l : LAEDEN) {
                    boolean kopfnur = l[0].startsWith("!");
                    if (kopfnur && lauf == 1) continue;
                    Matcher m = LADENMUSTER.computeIfAbsent(l[0], x -> Pattern.compile("(?i)(?<!\\p{L})(?:" + (kopfnur ? x.substring(1) : x) + ")(?!\\p{L})")).matcher(zeilen.get(i));
                    if (m.find() && m.start() < wo) { wo = m.start(); wer = l[1]; }
                }
                if (wer != null) return wer;
            }
        for (int i = 0; i < Math.min(kopf, 6); i++) {
            String s = zeilen.get(i).trim();
            if (buchstaben(s) >= 3 && buchstaben(s) * 2 > s.length() && !KEIN_NAME.matcher(s).matches()) return s.length() > 30 ? s.substring(0, 30).trim() : s;
        }
        return "";
    }

    private static long tag(List<String> zeilen, LocalDate heute) {
        long sonst = 0;
        for (String s : zeilen) {
            Matcher m = TAG.matcher(s);
            while (m.find()) {
                int j = Integer.parseInt(m.group(3));
                long t = gueltig(j < 100 ? 2000 + j : j, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), heute);
                if (t == 0) continue;
                if (ZEIT.matcher(s).find()) return t;
                if (sonst == 0) sonst = t;
            }
        }
        if (sonst != 0) return sonst;
        for (String s : zeilen) {
            Matcher m = ISO.matcher(s);
            if (m.find()) { long t = gueltig(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), heute); if (t != 0) return t; }
        }
        return 0;
    }

    private static long gueltig(int j, int m, int t, LocalDate heute) {
        try {
            LocalDate d = LocalDate.of(j, m, t);
            return d.isAfter(heute.plusDays(1)) || d.isBefore(heute.minusYears(5)) ? 0 : d.toEpochDay();
        } catch (DateTimeException e) { return 0; }
    }

    /** Wie viele Zeilen mit einem Betrag enden. Daran zeigt sich, ob das Foto richtig herum liegt. */
    static int betraege(List<String> zeilen) { int n = 0; for (String s : zeilen) if (ZEILE.matcher(glatt(s)).matches()) n++; return n; }
}
