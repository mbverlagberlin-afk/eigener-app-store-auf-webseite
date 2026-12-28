package de.onemultimedia.bonblick;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Werbebanner von oneberlinmedia.de, genau so wie dort angelegt: mit Bewegung, Video, als Popup, Einschub oder Leiste.
 * Jedes Banner ist eine kleine Seite der Webseite. Höhe und Schließen meldet sie über den Seitentitel.
 * Übertragen werden keine Daten aus der App.
 */
final class Werbung {
    private static final String HEIM = "https://oneberlinmedia.de/";
    private static JSONObject jetzt;
    private static long bis, fensterFuer;
    private static final Set<Integer> GEZAEHLT = new HashSet<>(), GEZEIGT = new HashSet<>();

    final int nr;
    final String marke, titel, url, seite;

    private Werbung(JSONObject j) {
        nr = j.optInt("ad"); marke = j.optString("label", "Anzeige"); titel = j.optString("title"); url = j.optString("url"); seite = j.optString("seite");
    }

    private static Werbung aus(String platz) {
        JSONObject j = jetzt == null ? null : jetzt.optJSONObject(platz);
        Werbung w = j == null ? null : new Werbung(j);
        return w != null && w.url.startsWith(HEIM) && w.seite.startsWith(HEIM) ? w : null;
    }

    /** Meldet sich im Hauptfaden, sofort wenn das Banner schon da ist, null ohne Banner. Gefragt wird höchstens alle 10 Minuten. */
    static void hole(Consumer<Werbung> da) {
        if (System.currentTimeMillis() < bis) { da.accept(aus("banner")); return; }
        Handler haupt = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            JSONObject j = null;
            long gilt = 5 * 60_000L;
            try {
                j = new JSONObject(new String(ruf("holdir-plus/v1/banner", "{\"form\":\"handy\",\"live\":true}"), StandardCharsets.UTF_8));
                gilt = 10 * 60_000L;
            } catch (Exception e) { log("Abfrage: " + e); /* ohne Netz kein Banner */ }
            JSONObject fertig = j;
            long ende = System.currentTimeMillis() + gilt;
            haupt.post(() -> { jetzt = fertig; bis = ende; da.accept(aus("banner")); });
        }).start();
    }

    /** Die Bannerseite. Höhe in dp, 0 wenn nichts zu zeigen ist. Links öffnen nie im Banner, sondern rufen tippen. */
    @SuppressLint("SetJavaScriptEnabled")
    WebView ansicht(Context c, Runnable tippen, IntConsumer hoehe, Runnable zu) {
        WebView w;
        try {
            w = new WebView(c) {
                // Beim Entfernen oder Ersetzen der App wirft die Webansicht hier sonst einen Fehler, der die App beendet.
                @Override public void onWindowFocusChanged(boolean da) { try { super.onWindowFocusChanged(da); } catch (SecurityException e) { /* App geht gerade */ } }
            };
        } catch (Exception e) { return null; } // Auf manchen Geräten fehlt die Android-Webansicht.
        w.setBackgroundColor(Color.TRANSPARENT);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setMediaPlaybackRequiresUserGesture(false);
        w.getSettings().setAllowFileAccess(false);
        w.getSettings().setAllowContentAccess(false);
        w.getSettings().setTextZoom(100);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false);
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { if (r.hasGesture()) tippen.run(); return true; }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) { log("Fehler " + e.getErrorCode() + " " + e.getDescription()); hoehe.accept(0); } }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse a) { if (r.isForMainFrame()) { log("Antwort " + a.getStatusCode()); hoehe.accept(0); } }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { log("Webansicht weg, abgestürzt: " + d.didCrash()); hoehe.accept(0); return true; }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView v, String t) {
                log("Titel " + t);
                if ("zu:1".equals(t)) zu.run();
                else if (t != null && t.matches("hoehe:\\d{1,5}")) hoehe.accept(Math.min(2000, Integer.parseInt(t.substring(6))));
            }
        });
        w.loadUrl(seite);
        return w;
    }

    /** Popup, Einschub oder Leiste, falls eins läuft: zur angelegten Zeit und so oft wie dort eingestellt. */
    static void fenster(Activity a, BooleanSupplier passt, Consumer<String> oeffnen) {
        Werbung w = aus("fenster");
        if (w == null || fensterFuer == bis) return;
        fensterFuer = bis;
        JSONObject o = jetzt.optJSONObject("fenster");
        int pause = o.optInt("pause", -1);
        SharedPreferences ablage = a.getSharedPreferences("werbefenster", Context.MODE_PRIVATE);
        long zuletzt = ablage.getLong("" + w.nr, 0);
        boolean dran = pause == 0 || (pause == -1 ? !GEZEIGT.contains(w.nr) : pause == -2 ? zuletzt == 0 : System.currentTimeMillis() - zuletzt > pause * 60_000L);
        if (!dran) return;
        View wurzel = a.getWindow().getDecorView();
        wurzel.postDelayed(new Runnable() {
            int versuche;
            @Override public void run() {
                if (a.isFinishing() || a.isDestroyed()) return;
                // Nicht über andere Fenster, in den Hintergrund oder in eine Bestellung legen.
                if (!a.hasWindowFocus() || !passt.getAsBoolean()) { if (versuche++ < 60) wurzel.postDelayed(this, 2000); return; }
                w.zeige(a, o, () -> oeffnen.accept(w.url), () -> {
                    GEZEIGT.add(w.nr);
                    ablage.edit().putLong("" + w.nr, System.currentTimeMillis()).apply();
                    w.gesehen();
                });
            }
        }, Math.max(1, Math.min(600, o.optInt("nach", 1))) * 1000L);
    }

    private void zeige(Activity a, JSONObject o, Runnable tippen, Runnable da) {
        String art = o.optString("art");
        boolean popup = art.equals("popup"), einschub = art.equals("slide_in");
        Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar);
        Window f = d.getWindow();
        float dp = a.getResources().getDisplayMetrics().density;
        boolean[] offen = {false};
        WebView v = ansicht(a, () -> { tippen.run(); d.dismiss(); }, h -> {
            if (h == 0) { d.dismiss(); return; }
            if (!popup) f.setLayout(f.getAttributes().width, (int) (h * dp));
            if (!offen[0]) { 
                offen[0] = true; da.run();
                // Wer gerade tippen wollte, trifft noch die App und nicht versehentlich die Werbung.
                a.getWindow().getDecorView().postDelayed(() -> { if (d.isShowing()) f.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE); }, 700);
            }
        }, d::dismiss);
        if (v == null) return;
        v.setContentDescription(titel);
        d.setContentView(v);
        View wurzel = a.getWindow().getDecorView();
        View.OnAttachStateChangeListener weg = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) {}
            @Override public void onViewDetachedFromWindow(View x) { d.dismiss(); }
        };
        wurzel.addOnAttachStateChangeListener(weg);
        d.setOnDismissListener(x -> { wurzel.removeOnAttachStateChangeListener(weg); v.destroy(); });
        f.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        f.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        // Bis das Banner da ist, bleibt die App bedienbar. Leisten und Einschub sperren sie nie.
        f.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if (!popup) f.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        int voll = WindowManager.LayoutParams.MATCH_PARENT, breit = (int) ((o.optInt("breite", 340) + 32) * dp);
        f.setLayout(einschub && breit < a.getResources().getDisplayMetrics().widthPixels ? breit : voll, popup ? voll : 1);
        f.setGravity(popup ? Gravity.CENTER : art.equals("sticky_top") ? Gravity.TOP : !einschub ? Gravity.BOTTOM : Gravity.BOTTOM | (o.optBoolean("seite_rechts", true) ? Gravity.END : Gravity.START));
        d.show();
    }

    private static void log(String s) { if (BuildConfig.TEST) android.util.Log.i("Bonblick", "Werbung: " + s); }

    /** Zählt die Einblendung, je Banner einmal pro Start der App. */
    void gesehen() {
        if (!GEZAEHLT.add(nr)) return;
        new Thread(() -> { try { ruf("onestream/v1/hit", "{\"kind\":\"view\",\"id\":" + nr + "}"); } catch (Exception e) { /* nur Statistik */ } }).start();
    }

    private static byte[] ruf(String pfad, String daten) throws Exception {
        HttpURLConnection c = Netz.auf(HEIM + "wp-json/" + pfad);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) { o.write(daten.getBytes(StandardCharsets.UTF_8)); }
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { Netz.kopiere(in, b, 1 << 20); } finally { c.disconnect(); }
        return b.toByteArray();
    }
}
