package de.onemultimedia.holdirapps;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/** Prüft eine geladene Datei, bevor sie installiert wird: Prüfsumme, Paketname und Signatur. */
@SuppressWarnings("deprecation")
final class Pruefer {
    private Pruefer() {}

    static void pruefe(Context c, App a, File f) throws IOException {
        if (a.sha256 != null && !a.sha256.equalsIgnoreCase(sha256(f))) throw new IOException("Die Datei ist beschädigt. Versuch es noch einmal.");
        PackageManager pm = c.getPackageManager();
        PackageInfo p = pm.getPackageArchiveInfo(f.getPath(), 0);
        if (p == null) throw new IOException("Die Datei ist beschädigt. Versuch es noch einmal.");
        if (!a.paket.equals(p.packageName)) throw new IOException("Die Datei gehört nicht zu dieser App.");
        List<String> s = signaturen(pm, f.getPath());
        if (s.isEmpty() || !a.signatur.containsAll(s)) throw new IOException("Die Signatur stimmt nicht. Zur Sicherheit wird die App nicht installiert.");
    }

    private static List<String> signaturen(PackageManager pm, String pfad) {
        List<String> l = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 28) {
            PackageInfo p = pm.getPackageArchiveInfo(pfad, PackageManager.GET_SIGNING_CERTIFICATES);
            if (p != null && p.signingInfo != null) l = summen(p.signingInfo.getApkContentsSigners());
        }
        if (l.isEmpty()) {
            PackageInfo p = pm.getPackageArchiveInfo(pfad, PackageManager.GET_SIGNATURES);
            if (p != null) l = summen(p.signatures);
        }
        return l;
    }

    static List<String> eigene(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            if (Build.VERSION.SDK_INT >= 28) return summen(pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners());
            return summen(pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES).signatures);
        } catch (PackageManager.NameNotFoundException e) { return new ArrayList<>(); }
    }

    private static List<String> summen(Signature[] s) {
        List<String> l = new ArrayList<>();
        if (s != null) for (Signature x : s) l.add(hex(md().digest(x.toByteArray())));
        return l;
    }

    static String sha256(File f) throws IOException {
        MessageDigest m = md();
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) m.update(b, 0, n);
        }
        return hex(m.digest());
    }

    private static MessageDigest md() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }
}
