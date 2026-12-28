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

    /** Ein Stück Text, das die Texterkennung am Stück gelesen hat: ein Name, ein Preis. */
    private static final class Stueck {
        final List<Wort> w = new ArrayList<>();
        double x1, y1, x2, y2, neigung = Double.NaN, y;
        int l = Integer.MAX_VALUE, r = Integer.MIN_VALUE;

        void fertig() {
            w.sort(Comparator.comparingInt(a -> a.l));
            Wort a = w.get(0), b = w.get(w.size() - 1);
            x1 = (a.l + a.r) / 2.0; y1 = a.mitte(); x2 = (b.l + b.r) / 2.0; y2 = b.mitte();
            for (Wort q : w) { l = Math.min(l, q.l); r = Math.max(r, q.r); }
            neigung = a.neigung;
        }
    }

    private static final class Reihe { double y; final List<Stueck> s = new ArrayList<>(); }

    /**
     * Fasst zusammen, was auf gleicher Höhe steht: links die Ware, rechts der Preis.
     * Bons liegen schief und wellen sich. Jedes Stück wird deshalb entlang der Schräge, die der Text rundherum hat, in die Mitte des Bons verlängert.
     * Stehen die Preise dann immer noch versetzt, wird die Preisspalte etwas verschoben, aber nur, wenn die Rechnung auf dem Bon danach genau aufgeht.
     */
    static List<String> zeilen(List<Wort> alle) {
        if (alle.isEmpty()) return new ArrayList<>();
        Map<Integer, Stueck> m = new LinkedHashMap<>();
        for (Wort w : alle) m.computeIfAbsent(w.zeile, n -> new Stueck()).w.add(w);
        List<Stueck> stuecke = new ArrayList<>(m.values());
        int l = Integer.MAX_VALUE, r = 0;
        for (Stueck q : stuecke) { q.fertig(); l = Math.min(l, q.l); r = Math.max(r, q.r); }
        List<Double> n = new ArrayList<>(), hoehen = new ArrayList<>();
        for (Stueck q : stuecke) if (!Double.isNaN(q.neigung)) n.add(q.neigung);
        n.sort(null);
        double mitte = n.isEmpty() ? 0 : n.get(n.size() / 2), mx = (l + r) / 2.0;
        // Bei schräger Schrift ist der Kasten um ein Wort höher als die Schrift
        for (Wort w : alle) hoehen.add(Math.max(w.hoch() * .4, w.hoch() - Math.abs(mitte) * (w.r - w.l)));
        hoehen.sort(null);
        double h = Math.max(1, hoehen.get(hoehen.size() / 2));
        for (Stueck q : stuecke) {
            boolean links = q.x2 < mx, rechts = q.x1 > mx;
            double x = links ? q.x2 : rechts ? q.x1 : mx, y = links ? q.y2 : rechts ? q.y1 : q.x2 - q.x1 < 1 ? q.y1 : q.y1 + (q.y2 - q.y1) * (mx - q.x1) / (q.x2 - q.x1);
            q.y = y + schraege(stuecke, mitte, (x + mx) / 2, y + mitte * (mx - x), mx, h) * (mx - x);
        }
        List<String> erste = reihen(stuecke, mx, h, 0, 0);
        Bon b = lies(erste);
        if (geht(b) || b.summe < 0 && !mitSumme(erste)) return erste;
        double oben = Double.MAX_VALUE, unten = -Double.MAX_VALUE;
        for (Stueck q : stuecke) { oben = Math.min(oben, q.y); unten = Math.max(unten, q.y); }
        List<double[]> lagen = new ArrayList<>();
        for (int i = -12; i <= 12; i++) for (int j = -4; j <= 4; j++) if (i != 0 || j != 0) lagen.add(new double[]{i * .15, j * .15});
        lagen.sort(Comparator.comparingDouble(a -> Math.abs(a[0]) + Math.abs(a[1])));
        for (double[] v : lagen) {
            List<String> z = reihen(stuecke, mx, h, v[0] * h, v[1] * h * 2 / Math.max(1, unten - oben));
            Bon a = lies(z);
            if (a.summe > 0 && geht(a)) return z;
        }
        return erste;
    }

    private static boolean mitSumme(List<String> zeilen) { for (String z : zeilen) { Matcher m = ZEILE.matcher(glatt(z)); if (SUMME.matcher(m.matches() ? m.group(1).trim() : glatt(z)).matches()) return true; } return false; }

    /** Schräge des Textes rund um diese Stelle. Lange Zeilen verraten sie am genauesten. */
    private static double schraege(List<Stueck> alle, double mitte, double x, double y, double mx, double h) {
        double summe = mitte * h * 2, gewicht = h * 2;
        for (Stueck q : alle) {
            if (Double.isNaN(q.neigung) || Math.abs(q.neigung - mitte) > .15) continue;
            double qx = (q.x1 + q.x2) / 2, dy = ((q.y1 + q.y2) / 2 + mitte * (mx - qx) - y) / (5 * h), dx = (qx - x) / (8 * h);
            double g = (q.r - q.l) * Math.exp(-dy * dy - dx * dx);
            summe += g * q.neigung;
            gewicht += g;
        }
        return summe / gewicht;
    }

    /** Die am besten passenden Stücke finden zuerst zusammen. Was sich nebeneinander nicht ausgeht, gehört nicht in eine Zeile. */
    private static List<String> reihen(List<Stueck> stuecke, double mx, double h, double versatz, double aenderung) {
        int n = stuecke.size();
        double my = 0;
        for (Stueck q : stuecke) my += q.y / n;
        double[] y = new double[n];
        Reihe[] wo = new Reihe[n];
        for (int i = 0; i < n; i++) {
            Stueck q = stuecke.get(i);
            y[i] = q.y + (q.l > mx ? versatz + aenderung * (q.y - my) : 0);
            wo[i] = new Reihe();
            wo[i].y = y[i];
            wo[i].s.add(q);
        }
        List<double[]> paare = new ArrayList<>();
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) { double d = Math.abs(y[i] - y[j]); if (d < .6 * h) paare.add(new double[]{d, i, j}); }
        paare.sort(Comparator.comparingDouble(a -> a[0]));
        for (double[] p : paare) {
            Reihe a = wo[(int) p[1]], b = wo[(int) p[2]];
            if (a == b || Math.abs(a.y - b.y) > .6 * h) continue;
            boolean frei = true;
            for (Stueck q : a.s) for (Stueck v : b.s) frei &= Math.min(q.r, v.r) - Math.max(q.l, v.l) < .5 * h;
            if (!frei) continue;
            a.y = (a.y * a.s.size() + b.y * b.s.size()) / (a.s.size() + b.s.size());
            a.s.addAll(b.s);
            for (int i = 0; i < n; i++) if (wo[i] == b) wo[i] = a;
        }
        List<Reihe> reihen = new ArrayList<>(new java.util.LinkedHashSet<>(java.util.Arrays.asList(wo)));
        reihen.sort(Comparator.comparingDouble(a -> a.y));
        List<String> fertig = new ArrayList<>();
        for (Reihe q : reihen) {
            q.s.sort(Comparator.comparingInt(a -> a.l));
            StringBuilder b = new StringBuilder();
            for (Stueck v : q.s) for (Wort w : v.w) b.append(b.length() == 0 ? "" : " ").append(w.text);
            fertig.add(b.toString());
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
    private static final Pattern ZEILE = Pattern.compile("^(.*?)(?<![\\d.,])([-–—]\\s?)?(" + GELD + ")\\s*([-–—])?\\s*(?:E[UL]{1,2}R?|€)?\\s*(?:[A-Z\\d]{1,2}|[A-Z]{1,2}\\s?[*#xXkK]?|[*#])?\\s*[*.]?$");
    private static final Pattern STUECK = Pattern.compile("(?i)^\\W*(\\d{1,3})[\\s.]*(?:st(?:k|ck|ück|uck)?\\.?)?" + MAL + "(?:EUR|€)?\\s*(" + GELD + ")\\s*(?:EUR|€)?(?:\\s*/?\\s*st(?:k|ck|ück)?\\.?)?[\\s.]*(.*)$");
    private static final Pattern STUECK_HINTEN = Pattern.compile("(?i)^(.*?)\\s+(" + GELD + ")\\s*(?:EUR|€)?" + MAL + "(\\d{1,3})\\s*(?:st(?:k|ck|ück)?\\.?)?$");
    private static final Pattern STUECK_MITTE = Pattern.compile("(?i)^(.*?\\p{L}.*?)\\s+(\\d{1,3})\\s*(?:st(?:k|ck|ück)?\\.?)?" + MAL + "(" + GELD + ")\\s*(?:EUR|€)?$");
    private static final Pattern STUECK_VORN = Pattern.compile("^(\\d{1,2})\\s*[xX×]\\s+(.*\\p{L}.*)$");
    private static final Pattern GEWICHT = Pattern.compile("(?i)^(.*?)(\\d{1,3}\\s?[.,]\\s?\\d{3})\\s*kg\\s*[x×*]?\\s*(?:EUR|€)?\\s*(" + GELD + ")\\s*(?:EUR|€)?\\s*(?:/\\s*(?:1\\s*)?kg)?\\s*(.*)$");
    /** Lidl schreibt den Preis zuerst: „1,15 x 2“. */
    private static final Pattern STUECK_ALLEIN = Pattern.compile("^\\W*(\\d{1,3}\\s?[.,]\\s?\\d{2})\\s*[xX×*]\\s*(\\d{1,2})\\W*$");
    /** Kaufland druckt nur Gewicht und Betrag: „0,329 kg 1,25 B“. */
    private static final Pattern NUR_GEWICHT = Pattern.compile("(?i)^(.*?)(\\d{1,3}[.,]\\d{3})\\s*kg\\W*$");
    private static final String SUMMENWORT = "(?:gesamt\\s?-?\\s?summe|gesamt\\s?betrag|gesamt|summe|s\\s?u\\s?[mnh]\\s?[mnh]\\s?e|m\\s?e|zu\\s?zah[l1i]en|zah[l1i]betrag|endbetrag|rechnungsbetrag|betrag|total)";
    private static final Pattern SUMME = Pattern.compile("(?i)^\\W*" + SUMMENWORT + "(?:\\s*(?:E[UL]{1,2}R|€|inkl\\.?|MwSt\\.?|\\[?\\(?\\d{1,3}\\)?\\]?(?:\\s*(?:art(?:ikel)?|pos(?:ten)?)\\.?)?|[:=]))*\\s*$");
    private static final Pattern ZWISCHEN = Pattern.compile("(?i)^\\W*(zwischen|zw\\W|z\\W?summe|netto\\s?summe|waren\\s?wert|teilsumme|subtotal|posten\\b|anzahl)");
    /** Ab hier kommen Bezahlung und Steuer, keine Waren mehr. */
    private static final Pattern SCHLUSS = Pattern.compile("(?i)^\\W*(geg\\b|gegeben|bar\\b|bargeld|r[üu]ckgeld|wechselgeld|mwst|steuer|girocard|ec[- ]|kartenzahlung|karte\\b|visa\\b|mastercard|kreditkarte|maestro|v ?pay|bezahlt|k ?u ?n ?d ?e ?n ?b ?e ?l ?e ?g|h[äa]ndlerbeleg|terminal|beleg-?nr|netto\\s+\\d|datum\\b|uhrzeit|vielen dank|zahlung)");
    private static final Pattern RABATT = Pattern.compile("(?i)rabatt|preisvorteil|nachlass|coupon|gutschein|ersparnis|storno|skonto|treuepunkte|aktionsvorteil");
    private static final Pattern PFAND = Pattern.compile("(?i)pfand|leerg");
    private static final Pattern KEIN_NAME = Pattern.compile("(?i)^\\W*(eur|euro|€|preis.*|bezeichnung.*|artikel|menge.*|kasse.*|bon\\b.*|beleg.*|uid.*|tel.*|ust.*|st\\.?-?nr.*|\\d{5} .*|.*stra(ß|ss)e.*|.*str\\. ?\\d+.*)\\W*$");
    private static final Pattern TAG = Pattern.compile("(?<!\\d)(\\d{1,2})\\s?[.,/-]\\s?(\\d{1,2})\\s?[./-]\\s?(20\\d{2}|\\d{2})(?!\\d)"), ISO = Pattern.compile("(?<!\\d)(20\\d{2})-(\\d{2})-(\\d{2})(?!\\d)"), ZEIT = Pattern.compile("\\d{1,2}:\\d{2}");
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

    private static final Pattern GESPERRT = Pattern.compile("(?<!\\S)(?:\\p{L} ){3,}\\p{L}(?!\\S)");

    static String glatt(String s) {
        Matcher g = GESPERRT.matcher(s);
        if (g.find()) s = s.substring(0, g.start()) + g.group().replace(" ", "") + s.substring(g.end());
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
        boolean summeFolgt = false, fertig = false, zu = false;
        int kopf = zeilen.size();
        for (int i = 0; i < zeilen.size() && !fertig; i++) {
            String s = glatt(zeilen.get(i));
            Matcher z = ZEILE.matcher(s);
            boolean preis = z.matches() && !(TAG.matcher(s).find() && ZEIT.matcher(s).find());
            // Hinter den Waren stehen Bezahlung, Steuer und Kartenbeleg. Dort wird nur noch die Summe gesucht, falls sie erst dann kommt.
            if (zu) {
                if (summeFolgt && preis && buchstaben(z.group(1)) == 0 || preis && SUMME.matcher(z.group(1).trim()).matches()) { b.summe = cent(z.group(3)); fertig = true; }
                summeFolgt = SUMME.matcher(s).matches();
                continue;
            }
            if (!preis) {
                if (SUMME.matcher(s).matches()) { summeFolgt = !b.posten.isEmpty(); continue; }
                // Gewicht oder Stückzahl ohne Betrag am Ende, etwa „0,616 kg x 1,99 EUR/kg“
                Menge m = menge(s, null);
                if (m != null) { if (!passend(b, m)) { if (vorab != null) b.offen++; vorab = m; } name = null; continue; }
                if (!b.posten.isEmpty() && SCHLUSS.matcher(s).find()) { zu = true; continue; }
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
            if (!b.posten.isEmpty() && SCHLUSS.matcher(vorn).find()) { zu = true; continue; }
            if (b.posten.isEmpty()) kopf = Math.min(kopf, i);

            // Reine Mengenzeile: „2 Stk x 0,65“, auch mit Betrag dahinter „2 x 0,65 1,30 A“
            Menge nur = menge(s, null), mit = menge(vorn, betrag);
            Matcher kg = NUR_GEWICHT.matcher(vorn);
            if (mit == null && kg.matches() && betrag > 0 && !s.toLowerCase(Locale.ROOT).contains("/kg")) {
                double wie = Double.parseDouble(kg.group(2).replace(',', '.'));
                if (wie > 0) { mit = new Menge(); mit.wie = wie; mit.einheit = "kg"; mit.einzel = (int) Math.round(betrag / wie); mit.rest = buchstaben(kg.group(1)) >= 2 ? kg.group(1).trim() : ""; }
            }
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
        } else if (betrag == null && (k = STUECK_ALLEIN.matcher(s)).matches()) {
            m.wie = Integer.parseInt(k.group(2));
            m.einheit = "";
            m.einzel = cent(k.group(1));
            m.rest = "";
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
        // Ein Buchstabe falsch oder eine Lücke im Logo: „Kauiland“, „Kauf land“
        for (int i = 0; i < Math.min(kopf, zeilen.size()); i++) {
            String k = schluessel(zeilen.get(i));
            for (String[] l : LAEDEN) { String n = schluessel(l[1]); if (n.length() >= 5 && k.length() >= 5 && gleich(k, n) >= .8) return l[1]; }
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
