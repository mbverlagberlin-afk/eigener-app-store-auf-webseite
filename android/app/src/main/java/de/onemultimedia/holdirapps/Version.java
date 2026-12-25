package de.onemultimedia.holdirapps;

/** Vergleicht Versionsnummern wie 2.4.0 oder v2.10. */
final class Version {
    private Version() {}

    static boolean neuer(String a, String b) { return vergleiche(a, b) > 0; }

    static int vergleiche(String a, String b) {
        String[] x = teile(a), y = teile(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long d = zahl(x, i) - zahl(y, i);
            if (d != 0) return d > 0 ? 1 : -1;
        }
        return 0;
    }

    static String ohneV(String s) { return s.replaceFirst("^[vV]", ""); }

    private static String[] teile(String s) { return ohneV(s.trim()).split("[-+ ]")[0].split("\\."); }

    private static long zahl(String[] t, int i) {
        if (i >= t.length) return 0;
        String z = t[i].replaceAll("\\D.*$", "");
        return z.isEmpty() || z.length() > 15 ? 0 : Long.parseLong(z);
    }
}
