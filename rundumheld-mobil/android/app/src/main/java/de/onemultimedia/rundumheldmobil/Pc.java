package de.onemultimedia.rundumheldmobil;

import android.os.SystemClock;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.LongConsumer;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Verbindung zu Rundumheld auf dem PC, verschlüsselt und nur im eigenen Netz. Beim ersten Mal beweisen beide Seiten,
 * dass sie den Code kennen. Danach zählt nur noch genau das Zertifikat dieses PCs.
 */
final class Pc {
    static final int PORT = 47800, SUCHPORT = 47801;

    /** Eine Antwort des PCs, die kein Verbindungsfehler ist. */
    static final class Fehler extends IOException {
        final int nr;
        Fehler(int nr, String s) { super(s); this.nr = nr; }
    }

    static final class Fund {
        final String name, adresse;
        final int port;
        Fund(String name, String adresse, int port) { this.name = name; this.adresse = adresse; this.port = port; }
    }

    final String name;
    private final String zugang, finger;
    private String adresse;
    private int port;

    private Pc(String name, String adresse, int port, String zugang, String finger) { this.name = name; this.adresse = adresse; this.port = port; this.zugang = zugang; this.finger = finger; }

    private static SharedPreferences werte(Context c) { return c.getSharedPreferences("pc", Context.MODE_PRIVATE); }

    static Pc gespeichert(Context c) {
        SharedPreferences w = werte(c);
        return w.contains("zugang") ? new Pc(w.getString("name", "PC"), w.getString("adresse", ""), w.getInt("port", PORT), w.getString("zugang", ""), w.getString("finger", "")) : null;
    }

    static void vergiss(Context c) { werte(c).edit().remove("zugang").apply(); }

    // ---- Suchen ----

    /** Fragt im WLAN nach PCs mit Rundumheld. Dauert höchstens drei Sekunden, auch wenn das Netz klemmt. */
    static List<Fund> suche(Context c) {
        List<Fund> l = Collections.synchronizedList(new ArrayList<>());
        List<DatagramSocket> offen = Collections.synchronizedList(new ArrayList<>());
        List<Thread> faeden = new ArrayList<>();
        // Zwei Wege zugleich: ans WLAN gebunden und so, wie Android es selbst wählt
        for (boolean gebunden : new boolean[]{true, false}) {
            Thread t = new Thread(() -> frage(c, gebunden, l, offen), "suche");
            t.start();
            faeden.add(t);
        }
        long ende = SystemClock.elapsedRealtime() + 3000;
        for (Thread t : faeden) {
            try { t.join(Math.max(1, ende - SystemClock.elapsedRealtime())); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            if (BuildConfig.TEST && t.isAlive()) android.util.Log.w("Suche", "hängt: " + java.util.Arrays.toString(t.getStackTrace()));
        }
        for (DatagramSocket s : new ArrayList<>(offen)) new Thread(s::close).start();
        return new ArrayList<>(l);
    }

    private static void frage(Context c, boolean gebunden, List<Fund> l, List<DatagramSocket> offen) {
        try (DatagramSocket s = new DatagramSocket()) {
            offen.add(s);
            Network n = gebunden ? wlan(c) : null;
            if (gebunden && n == null) return;
            if (n != null) n.bindSocket(s);
            s.setBroadcast(true);
            s.setSoTimeout(400);
            byte[] f = "RundumheldMobil?1".getBytes(StandardCharsets.UTF_8), b = new byte[1024];
            List<InetAddress> ziele = new ArrayList<>();
            ziele.add(InetAddress.getByName("255.255.255.255"));
            if (BuildConfig.TEST) ziele.add(InetAddress.getByName("10.0.2.2")); // der Rechner hinter dem Testgerät
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (i.isUp() && !i.isLoopback()) for (InterfaceAddress a : i.getInterfaceAddresses()) if (a.getBroadcast() != null) ziele.add(a.getBroadcast());
            long ende = SystemClock.elapsedRealtime() + 2000;
            for (int runde = 0; SystemClock.elapsedRealtime() < ende; runde++) {
                if (runde % 2 == 0) for (InetAddress z : ziele) try { s.send(new DatagramPacket(f, f.length, z, SUCHPORT)); } catch (IOException e) { /* dieses Netz geht nicht */ }
                try {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    s.receive(p);
                    JSONObject j = new JSONObject(new String(b, 0, p.getLength(), StandardCharsets.UTF_8));
                    String a = p.getAddress().getHostAddress();
                    int port = j.optInt("port");
                    synchronized (l) {
                        if ("Rundumheld".equals(j.optString("app")) && port > 0 && port < 65536 && l.stream().noneMatch(x -> x.adresse.equals(a))) l.add(new Fund(j.optString("name", "PC"), a, port));
                    }
                } catch (SocketTimeoutException | JSONException e) { /* weiter warten */ }
            }
        } catch (IOException e) { /* kein WLAN oder Zeit um */ }
    }

    /** Das WLAN oder Kabelnetz, damit nichts über mobile Daten läuft. */
    private static Network wlan(Context c) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        for (Network n : m.getAllNetworks()) {
            NetworkCapabilities k = m.getNetworkCapabilities(n);
            if (k != null && !k.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && (k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) return n;
        }
        return null;
    }

    // ---- Verbinden ----

    static Pc verbinde(Context c, String adresse, int port, String code) throws IOException {
        try {
            code = code.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
            if (code.length() != 10) throw new Fehler(400, "Der Code hat zehn Zeichen.");
            String meine = zufall();
            String[] finger = new String[1];
            JSONObject a = frage(c, adresse, port, null, finger, null, "/koppeln", new JSONObject().put("nonce", meine));
            byte[] vor = "RundumheldMobil".getBytes(StandardCharsets.UTF_8), salz = new byte[vor.length + 32];
            System.arraycopy(vor, 0, salz, 0, vor.length);
            for (int i = 0; i < 32; i++) salz[vor.length + i] = (byte) Integer.parseInt(finger[0].substring(2 * i, 2 * i + 2), 16);
            byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(code.toCharArray(), salz, 200000, 256)).getEncoded();
            String ihre = a.getString("nonce");
            boolean echt = MessageDigest.isEqual(beweis(k, "pc|" + meine + "|" + ihre).getBytes(StandardCharsets.UTF_8), a.getString("beweis").getBytes(StandardCharsets.UTF_8));
            SharedPreferences w = werte(c);
            String kennung = w.getString("kennung", null);
            if (kennung == null) w.edit().putString("kennung", kennung = UUID.randomUUID().toString()).apply();
            // Auch bei falschem Code antworten, damit der PC die Fehlversuche zählt. Der Beweis verrät den Code nicht.
            JSONObject b = frage(c, adresse, port, finger[0], null, null, "/koppeln/fertig", new JSONObject().put("nonce", ihre)
                    .put("beweis", echt ? beweis(k, "handy|" + meine + "|" + ihre) : "falsch").put("geraet", geraet()).put("kennung", kennung));
            if (!echt) throw new Fehler(403, "Der Code stimmt nicht.");
            Pc p = new Pc(a.optString("name", "PC"), adresse, port, b.getString("token"), finger[0]);
            w.edit().putString("name", p.name).putString("adresse", adresse).putInt("port", port).putString("zugang", p.zugang).putString("finger", p.finger).apply();
            return p;
        } catch (GeneralSecurityException | JSONException | RuntimeException e) { throw new IOException("Der PC antwortet nicht wie erwartet.", e); }
    }

    private static String geraet() {
        String h = Build.MANUFACTURER, m = Build.MODEL;
        return m.toLowerCase().startsWith(h.toLowerCase()) ? m : Character.toUpperCase(h.charAt(0)) + h.substring(1) + " " + m;
    }

    private static String zufall() { byte[] b = new byte[16]; new SecureRandom().nextBytes(b); return hex(b); }

    private static String beweis(byte[] k, String s) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(k, "HmacSHA256"));
        return hex(m.doFinal(s.getBytes(StandardCharsets.UTF_8)));
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    // ---- Senden ----

    /** Prüft die Verbindung und sucht den PC neu, wenn er inzwischen eine andere Adresse hat. */
    void pruefe(Context c) throws IOException {
        try { frage(c, adresse, port, finger, null, zugang, "/status", null); return; }
        catch (Fehler e) { throw e; }
        catch (IOException e) { /* vielleicht eine neue Adresse */ }
        for (Fund f : suche(c)) try {
            frage(c, f.adresse, f.port, finger, null, zugang, "/status", null);
            adresse = f.adresse; port = f.port;
            werte(c).edit().putString("adresse", adresse).putInt("port", port).apply();
            return;
        } catch (Fehler e) { throw e; } catch (IOException e) { /* ein anderer PC */ }
        throw new IOException("„" + name + "“ ist nicht erreichbar. Öffne auf dem PC Rundumheld und schalte unter „Daten vom Handy“ den Empfang ein. Handy und PC müssen im selben WLAN sein.");
    }

    /** Überträgt eine Datei und vergleicht die Prüfsumme mit dem, was auf dem PC liegt. */
    void sende(Context c, Datei d, LongConsumer stand) throws IOException {
        try (ParcelFileDescriptor p = d.oeffne(c); InputStream in = new FileInputStream(p.getFileDescriptor())) {
            long groesse = p.getStatSize();
            if (groesse < 0) throw new Fehler(0, "Die Datei ist nicht lesbar.");
            HttpURLConnection v = verbindung(c, adresse, port, finger, null, zugang, "/datei");
            try {
                v.setRequestMethod("POST");
                v.setDoOutput(true);
                v.setReadTimeout(120000);
                v.setFixedLengthStreamingMode(groesse);
                v.setRequestProperty("Content-Type", "application/octet-stream");
                v.setRequestProperty("X-Name", Uri.encode(d.name));
                v.setRequestProperty("X-Datum", "" + d.datum);
                MessageDigest m = MessageDigest.getInstance("SHA-256");
                try (OutputStream o = v.getOutputStream()) {
                    byte[] b = new byte[1 << 16];
                    long da = 0;
                    for (int n; da < groesse && (n = in.read(b, 0, (int) Math.min(b.length, groesse - da))) > 0; ) { o.write(b, 0, n); m.update(b, 0, n); stand.accept(da += n); }
                }
                if (!hex(m.digest()).equals(antwort(v).optString("sha256"))) throw new Fehler(0, "Die Datei kam beschädigt an.");
            } catch (GeneralSecurityException e) { throw new IOException(e); }
            finally { v.disconnect(); }
        }
    }

    // ---- Leitung ----

    private static JSONObject frage(Context c, String adresse, int port, String finger, String[] gesehen, String zugang, String pfad, JSONObject daten) throws IOException {
        HttpURLConnection v = verbindung(c, adresse, port, finger, gesehen, zugang, pfad);
        try {
            if (daten != null) {
                byte[] b = daten.toString().getBytes(StandardCharsets.UTF_8);
                v.setRequestMethod("POST");
                v.setDoOutput(true);
                v.setFixedLengthStreamingMode(b.length);
                v.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = v.getOutputStream()) { o.write(b); }
            }
            return antwort(v);
        } finally { v.disconnect(); }
    }

    private static JSONObject antwort(HttpURLConnection v) throws IOException {
        int s = v.getResponseCode();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        InputStream in = s < 400 ? v.getInputStream() : v.getErrorStream();
        if (in != null) try (InputStream i = in) { Netz.kopiere(i, b, 65536); }
        JSONObject j;
        try { j = new JSONObject(new String(b.toByteArray(), StandardCharsets.UTF_8)); } catch (JSONException e) { throw new IOException("Der PC antwortet nicht wie erwartet."); }
        if (s != 200) throw new Fehler(s, j.optString("fehler", "Der PC meldet einen Fehler."));
        return j;
    }

    /** finger: nur dieses Zertifikat gilt. Ohne finger (nur beim ersten Schritt) landet das gesehene in gesehen[0]. */
    @SuppressLint({"CustomX509TrustManager", "BadHostnameVerifier"})
    private static HttpURLConnection verbindung(Context c, String adresse, int port, String finger, String[] gesehen, String zugang, String pfad) throws IOException {
        if (finger == null && gesehen == null) throw new IOException("Kein Zertifikat bekannt");
        URL u = new URL("https", adresse, port, pfad);
        Network n = wlan(c);
        HttpsURLConnection v = (HttpsURLConnection) (n != null ? n.openConnection(u) : u.openConnection());
        try {
            SSLContext s = SSLContext.getInstance("TLS");
            s.init(null, new TrustManager[]{new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] k, String a) throws CertificateException { throw new CertificateException(); }
                @Override public void checkServerTrusted(X509Certificate[] k, String a) throws CertificateException {
                    String f;
                    try { f = hex(MessageDigest.getInstance("SHA-256").digest(k[0].getEncoded())); } catch (GeneralSecurityException e) { throw new CertificateException(e); }
                    if (finger == null) gesehen[0] = f;
                    else if (!finger.equals(f)) throw new CertificateException("Das ist nicht der verbundene PC.");
                }
                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }}, null);
            v.setSSLSocketFactory(s.getSocketFactory());
        } catch (GeneralSecurityException e) { throw new IOException(e); }
        v.setHostnameVerifier((h, s) -> true); // Es zählt der Fingerabdruck, nicht der Name.
        v.setConnectTimeout(5000);
        v.setReadTimeout(20000);
        v.setInstanceFollowRedirects(false);
        if (zugang != null) v.setRequestProperty("Authorization", "Bearer " + zugang);
        return v;
    }
}
