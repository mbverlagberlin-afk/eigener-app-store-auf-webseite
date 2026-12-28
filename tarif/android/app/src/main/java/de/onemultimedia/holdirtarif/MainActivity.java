package de.onemultimedia.holdirtarif;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Öffnet direkt den Telekom-Shop des Beraters und hält sich selbst aktuell. */
public final class MainActivity extends Activity {
    private static final String SHOP = "https://0100292764.telekom-profis.de/";
    static volatile boolean sichtbar;

    private float dichte;
    private static final float KLEIN = .6f;
    private WebView web, banner;
    private LinearLayout werbung;
    private Werbung anzeige;
    private int werbungHoehe;
    private boolean werbungZu, tippt;
    private ProgressBar balken;
    private LinearLayout fehlt, band;
    private boolean kaputt, nochmal, wollteUpdate;
    private long zurueckUm;

    private int dp(float x) { return Math.round(x * dichte); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dichte = getResources().getDisplayMetrics().density;
        LinearLayout alles = new LinearLayout(this);
        alles.setOrientation(LinearLayout.VERTICAL);
        alles.setBackgroundColor(Color.WHITE);

        band = new LinearLayout(this);
        band.setGravity(Gravity.CENTER_VERTICAL);
        band.setPadding(dp(16), dp(8), dp(10), dp(8));
        band.setBackgroundColor(getColor(R.color.gelb));
        band.setVisibility(View.GONE);
        alles.addView(band);

        FrameLayout mitte = new FrameLayout(this);
        web = new WebView(this);
        mitte.addView(web);
        fehlt = seiteFehlt();
        mitte.addView(fehlt);
        balken = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        balken.setProgressTintList(ColorStateList.valueOf(getColor(R.color.gelb)));
        mitte.addView(balken, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));
        werbung = new LinearLayout(this);
        werbung.setOrientation(LinearLayout.VERTICAL);
        werbung.setBackgroundColor(getColor(R.color.hell));
        werbung.setVisibility(View.GONE);
        alles.addView(werbung);

        setContentView(alles);
        raender(alles);

        richteWebEin(web);
        web.setWebChromeClient(new Rahmen());
        web.setWebViewClient(new Seiten());
        if (b == null || web.restoreState(b) == null) web.loadUrl(SHOP);
        Updater.anzeige = this::zeigeUpdate;
        Updater.suche(this, true);
        ladeWerbung();
    }

    @SuppressWarnings("deprecation")
    private void raender(View alles) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController w = getWindow().getInsetsController();
            int hell = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (w != null) w.setSystemBarsAppearance(hell, hell);
            alles.setOnApplyWindowInsetsListener((v, i) -> {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), t = i.getInsets(WindowInsets.Type.ime());
                tippt = t.bottom > s.bottom;
                zeigeWerbung();
                v.setPadding(s.left, s.top, s.right, Math.max(s.bottom, t.bottom));
                return WindowInsets.CONSUMED;
            });
        } else {
            alles.setFitsSystemWindows(true);
            alles.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    // ---- Oberfläche ----

    private Typeface schrift(boolean fett) {
        Typeface t = getResources().getFont(R.font.onest);
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(t, fett ? 700 : 400, false) : Typeface.create(t, fett ? Typeface.BOLD : Typeface.NORMAL);
    }

    private TextView text(String s, float sp, boolean fett, int farbe) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(schrift(fett));
        if (fett) t.setFontVariationSettings("'wght' 700");
        t.setTextColor(getColor(farbe));
        return t;
    }

    private TextView taste(String s, boolean rot, View.OnClickListener l) {
        TextView t = text(s, 16, true, rot ? android.R.color.white : R.color.text);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(rot ? getColor(R.color.rot) : Color.WHITE);
        if (!rot) g.setStroke(dp(1), getColor(R.color.linie));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), g, null));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(52));
        t.setPadding(dp(22), 0, dp(22), 0);
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout seiteFehlt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Color.WHITE);
        l.setPadding(dp(32), 0, dp(32), 0);
        l.setVisibility(View.GONE);
        TextView t = text("Keine Verbindung", 24, true, R.color.text), u = text("Prüf dein Internet und versuch es noch einmal.", 16, false, R.color.leise);
        u.setGravity(Gravity.CENTER);
        u.setPadding(0, dp(8), 0, dp(22));
        l.addView(t);
        l.addView(u);
        l.addView(taste("Noch einmal versuchen", true, v -> { kaputt = false; if (web.getUrl() == null) web.loadUrl(SHOP); else web.reload(); }), new LinearLayout.LayoutParams(-2, -2));
        return l;
    }

    // ---- Updates ----

    private void zeigeUpdate() {
        Updater.Stand s = Updater.stand;
        band.removeAllViews();
        boolean zeigen = s == Updater.Stand.BEREIT || s == Updater.Stand.LAEDT;
        band.setVisibility(zeigen ? View.VISIBLE : View.GONE);
        if (zeigen) {
            band.addView(text(s == Updater.Stand.BEREIT ? "Version " + Updater.version + " ist da" : "Update wird geladen: " + Updater.prozent + " %", 15, true, R.color.text), new LinearLayout.LayoutParams(0, -2, 1));
            if (s == Updater.Stand.BEREIT) {
                TextView t = taste("Einspielen", true, v -> update());
                t.setMinHeight(dp(44));
                band.addView(t);
            }
        }
    }

    private void update() {
        if (Updater.darf(this)) Updater.installiere(this);
        else { wollteUpdate = true; erlauben(); }
    }

    private void erlauben() {
        try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    // ---- Werbung ----

    /** Banner nur auf der Startseite des Shops, nie beim Bestellen, beim Tippen oder auf sehr flachen Bildschirmen. */
    private boolean werbungPasst() {
        String u = web.getUrl();
        return !kaputt && !tippt && u != null && istStart(Uri.parse(u)) && getResources().getConfiguration().screenHeightDp >= 600;
    }

    /** Solange die Höhe fehlt, liegt das Banner einen Punkt hoch in der Seite, damit es sich ausmessen kann. */
    private void zeigeWerbung() {
        if (banner == null) { werbung.setVisibility(View.GONE); return; }
        boolean fertig = werbungHoehe > 0, da = !fertig || werbungPasst();
        werbung.getChildAt(0).setVisibility(fertig ? View.VISIBLE : View.GONE);
        werbung.setVisibility(da ? View.VISIBLE : View.GONE);
        if (fertig && da && !BuildConfig.TEST) anzeige.gesehen();
    }

    private void ladeWerbung() {
        Werbung.hole(w -> {
            if (isFinishing() || isDestroyed()) return;
            Werbung.fenster(this, this::werbungPasst, u -> draussen(Uri.parse(u)));
            if (w == null || werbungZu || banner != null) return;
            FrameLayout rahmen = new FrameLayout(this);
            banner = w.ansicht(this, () -> draussen(Uri.parse(w.url)), h -> {
                if (banner == null || banner.getLayoutParams() == null) return;
                werbungHoehe = h;
                banner.getLayoutParams().height = Math.max(1, dp(h));
                rahmen.getLayoutParams().height = Math.max(1, Math.round(dp(h) * KLEIN));
                rahmen.requestLayout();
                banner.requestLayout();
                zeigeWerbung();
            }, this::schliesseWerbung);
            if (banner == null) return;
            anzeige = w;
            banner.setContentDescription(w.titel);
            LinearLayout zeile = new LinearLayout(this);
            zeile.setGravity(Gravity.CENTER_VERTICAL);
            zeile.setPadding(dp(16), 0, dp(4), 0);
            zeile.addView(text(w.marke, 12, false, R.color.leise), new LinearLayout.LayoutParams(0, -2, 1));
            TextView zu = text("Schließen", 14, true, R.color.text);
            zu.setGravity(Gravity.CENTER);
            zu.setMinHeight(dp(44));
            zu.setPadding(dp(12), 0, dp(12), 0);
            zu.setOnClickListener(v -> schliesseWerbung());
            zeile.addView(zu);
            werbung.addView(zeile);
            // Verkleinert, damit vom Telekom-Shop genug zu sehen bleibt.
            int breit = Math.min(getResources().getDisplayMetrics().widthPixels, dp(420));
            banner.setPivotX(0);
            banner.setPivotY(0);
            banner.setScaleX(KLEIN);
            banner.setScaleY(KLEIN);
            rahmen.addView(banner, new FrameLayout.LayoutParams(breit, 1, Gravity.TOP | Gravity.START));
            LinearLayout.LayoutParams mittig = new LinearLayout.LayoutParams(Math.round(breit * KLEIN), 1);
            mittig.gravity = Gravity.CENTER_HORIZONTAL;
            werbung.addView(rahmen, mittig);
            zeigeWerbung();
        });
    }

    private void schliesseWerbung() {
        werbungZu = true;
        WebView b = banner;
        banner = null;
        werbung.setVisibility(View.GONE);
        if (b != null) { werbung.removeAllViews(); b.destroy(); }
    }

    private static boolean istStart(Uri u) {
        String h = String.valueOf(u.getHost()), p = String.valueOf(u.getPath());
        return h.endsWith("telekom-profis.de") && (p.isEmpty() || p.equals("/") || p.equals("/shop/") || p.equals("/shop/index.html"));
    }

    // ---- Webseite ----

    @SuppressLint("SetJavaScriptEnabled")
    private void richteWebEin(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true); // für Anmeldung und Bestellung im Shop
    }

    /** Der Shop bleibt in der App, alles andere öffnet der Browser. */
    static boolean bleibt(Uri u) {
        String h = u.getHost();
        if (h == null || !"https".equals(u.getScheme())) return false;
        for (String d : new String[]{"telekom-profis.de", "telekom.de"})
            if (h.equals(d) || h.endsWith("." + d)) return true;
        return false;
    }

    private void draussen(Uri u) {
        String s = u.getScheme();
        if (!"https".equals(s) && !"http".equals(s) && !"mailto".equals(s) && !"tel".equals(s)) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { /* keine passende App */ }
    }

    private final class Seiten extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            if (!r.isForMainFrame() || bleibt(r.getUrl())) return false;
            draussen(r.getUrl());
            return true;
        }
        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap b) { kaputt = false; }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean neu) { zeigeWerbung(); }
        @Override public void onPageFinished(WebView v, String url) {
            fehlt.setVisibility(kaputt ? View.VISIBLE : View.GONE);
            zeigeWerbung();
            if (!kaputt) nochmal = false;
            CookieManager.getInstance().flush();
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame()) return;
            kaputt = true;
            fehlt.setVisibility(View.VISIBLE);
            if (!nochmal) { nochmal = true; v.postDelayed(() -> { if (kaputt && !isDestroyed()) v.loadUrl(r.getUrl().toString()); }, 2000); } // kurze Aussetzer
        }
        @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
            if (r.isForMainFrame() && e.getStatusCode() >= 500) { kaputt = true; fehlt.setVisibility(View.VISIBLE); }
        }
        @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
            v.destroy();
            recreate();
            return true;
        }
    }

    private class Rahmen extends WebChromeClient {
        @Override public void onProgressChanged(WebView v, int p) {
            balken.setProgress(p);
            balken.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
        }

        /** Neue Fenster: Bezahlfenster bleiben in der App, andere Links gehen in den Browser. */
        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean getippt, Message m) {
            WebView neu = new WebView(MainActivity.this);
            richteWebEin(neu);
            Dialog d = new Dialog(MainActivity.this, android.R.style.Theme_Material_Light_NoActionBar);
            neu.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                    if (!r.isForMainFrame()) return false;
                    if (!bleibt(r.getUrl())) { draussen(r.getUrl()); d.dismiss(); return true; }
                    if (!d.isShowing()) d.show();
                    return false;
                }
                @Override public void onPageStarted(WebView w, String url, android.graphics.Bitmap b) {
                    if (!isFinishing() && !d.isShowing() && url.startsWith("https")) d.show();
                }
            });
            neu.setWebChromeClient(new WebChromeClient() { @Override public void onCloseWindow(WebView w) { d.dismiss(); } });
            neu.setFitsSystemWindows(true);
            d.setContentView(neu);
            d.setOnDismissListener(x -> neu.destroy());
            ((WebView.WebViewTransport) m.obj).setWebView(neu);
            m.sendToTarget();
            return true;
        }
    }

    // ---- Ablauf ----

    @Override protected void onResume() {
        super.onResume();
        sichtbar = true;
        web.onResume();
        if (banner != null) banner.onResume();
        zeigeUpdate();
        if (wollteUpdate) { wollteUpdate = false; if (Updater.darf(this)) Updater.installiere(this); }
    }

    @Override protected void onPause() {
        sichtbar = false;
        web.onPause();
        if (banner != null) banner.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    @Override protected void onDestroy() {
        if (isFinishing()) Updater.anzeige = null;
        if (banner != null) { banner.destroy(); banner = null; }
        super.onDestroy();
    }

    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack()) { web.goBack(); return; }
        if (SystemClock.elapsedRealtime() - zurueckUm > 2500) {
            zurueckUm = SystemClock.elapsedRealtime();
            android.widget.Toast.makeText(this, "Noch einmal zurück beendet die App", android.widget.Toast.LENGTH_SHORT).show();
        } else super.onBackPressed();
    }
}
