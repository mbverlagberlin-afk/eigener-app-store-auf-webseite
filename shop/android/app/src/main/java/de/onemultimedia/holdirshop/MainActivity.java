package de.onemultimedia.holdirshop;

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

/** Der Shop mit fester Leiste unten und eigenen Updates. */
public final class MainActivity extends Activity {
    static final String HAUS = "https://oneberlinmedia.de";
    private static final String SHOP = HAUS + "/shop/", ABOS = HAUS + "/abos/", KORB = HAUS + "/warenkorb/";
    static volatile boolean sichtbar;

    private float dichte;
    private WebView web, banner;
    private LinearLayout werbung;
    private Werbung anzeige;
    private int werbungHoehe;
    private boolean werbungZu, tippt;
    private ProgressBar balken;
    private ScrollView mehr;
    private LinearLayout fehlt, band, updateFeld;
    private final LinearLayout[] knoepfe = new LinearLayout[4];
    private boolean kaputt, wollteUpdate;
    private long zurueckUm;

    private int dp(float x) { return Math.round(x * dichte); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dichte = getResources().getDisplayMetrics().density;
        LinearLayout alles = new LinearLayout(this);
        alles.setOrientation(LinearLayout.VERTICAL);
        alles.setBackgroundColor(Color.WHITE);

        LinearLayout kopf = new LinearLayout(this);
        kopf.setGravity(Gravity.CENTER_VERTICAL);
        kopf.setPadding(dp(16), dp(10), dp(16), dp(10));
        ImageView symbol = new ImageView(this);
        symbol.setImageResource(R.drawable.symbol);
        kopf.addView(symbol, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView name = text("HolDirShop", 20, true, R.color.text);
        name.setLetterSpacing(-.03f);
        name.setPadding(dp(10), 0, 0, 0);
        kopf.addView(name);
        kopf.setOnClickListener(v -> gehe(SHOP));
        alles.addView(kopf);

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
        mehr = new ScrollView(this);
        mehr.setBackgroundColor(Color.WHITE);
        mehr.setVisibility(View.GONE);
        mehr.addView(mehrInhalt());
        mitte.addView(mehr);
        balken = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        balken.setProgressTintList(ColorStateList.valueOf(getColor(R.color.gelb)));
        mitte.addView(balken, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));
        werbung = new LinearLayout(this);
        werbung.setOrientation(LinearLayout.VERTICAL);
        werbung.setBackgroundColor(getColor(R.color.hell));
        werbung.setVisibility(View.GONE);
        alles.addView(werbung);

        View linie = new View(this);
        linie.setBackgroundColor(getColor(R.color.linie));
        alles.addView(linie, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout leiste = new LinearLayout(this);
        leiste.addView(knopf(0, R.drawable.i_shop, "Shop", v -> gehe(SHOP)));
        leiste.addView(knopf(1, R.drawable.i_abo, "Abos", v -> gehe(ABOS)));
        leiste.addView(knopf(2, R.drawable.i_korb, "Warenkorb", v -> gehe(KORB)));
        leiste.addView(knopf(3, R.drawable.i_mehr, "Mehr", v -> zeigeMehr(true)));
        alles.addView(leiste);
        setContentView(alles);
        raender(alles, linie, leiste);

        richteWebEin(web);
        web.setWebChromeClient(new Rahmen());
        web.setWebViewClient(new Seiten());
        if (b == null || web.restoreState(b) == null) web.loadUrl(SHOP);
        markiere(0);
        Updater.anzeige = this::zeigeUpdate;
        Updater.suche(this, true);
        ladeWerbung();
    }

    @SuppressWarnings("deprecation")
    private void raender(View alles, View linie, View leiste) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController w = getWindow().getInsetsController();
            int hell = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (w != null) w.setSystemBarsAppearance(hell, hell);
            alles.setOnApplyWindowInsetsListener((v, i) -> {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), t = i.getInsets(WindowInsets.Type.ime());
                tippt = t.bottom > s.bottom;
                v.setPadding(s.left, s.top, s.right, Math.max(s.bottom, t.bottom));
                leiste.setVisibility(tippt ? View.GONE : View.VISIBLE);
                linie.setVisibility(leiste.getVisibility());
                zeigeWerbung();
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

    private LinearLayout knopf(int nr, int bild, String name, View.OnClickListener l) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(Gravity.CENTER);
        k.setMinimumHeight(dp(60));
        k.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22D3091C), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        ImageView i = new ImageView(this);
        i.setImageResource(bild);
        k.addView(i, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = text(name, 12, true, R.color.leise);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(3), 0, 0);
        k.addView(t);
        k.setOnClickListener(l);
        k.setContentDescription(name);
        k.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return knoepfe[nr] = k;
    }

    private void markiere(int nr) {
        for (int i = 0; i < 4; i++) {
            int f = getColor(i == nr ? R.color.rot : R.color.leise);
            ((ImageView) knoepfe[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(f));
            ((TextView) knoepfe[i].getChildAt(1)).setTextColor(f);
            knoepfe[i].setSelected(i == nr);
        }
    }

    private void markiereNach(String url) {
        if (url == null || mehr.getVisibility() == View.VISIBLE) return;
        markiere(url.startsWith(ABOS) ? 1 : url.startsWith(KORB) || url.startsWith(HAUS + "/kasse") ? 2 : 0);
    }

    private void gehe(String url) {
        zeigeMehr(false);
        web.loadUrl(url);
    }

    private void zeigeMehr(boolean an) {
        mehr.setVisibility(an ? View.VISIBLE : View.GONE);
        if (an) { markiere(3); zeigeUpdate(); } else markiereNach(web.getUrl());
        zeigeWerbung();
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
        l.addView(taste("Noch einmal versuchen", true, v -> { if (web.getUrl() == null) web.loadUrl(SHOP); else web.reload(); }), new LinearLayout.LayoutParams(-2, -2));
        return l;
    }

    private View mehrInhalt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(20), dp(20), dp(28));
        l.addView(text("Mehr", 28, true, R.color.text));
        zeile(l, "Mein Konto und Bestellungen", HAUS + "/mein-konto/");
        zeile(l, "AGB und Widerruf", HAUS + "/agb-widerrufsbelehrung/");
        zeile(l, "Kontakt", HAUS + "/kontakt/");
        zeile(l, "Datenschutz", HAUS + "/datenschutzerklaerung/");
        zeile(l, "Impressum", HAUS + "/impressum/");
        TextView t = text("Updates", 20, true, R.color.text);
        t.setPadding(0, dp(28), 0, dp(6));
        l.addView(t);
        Switch s = new Switch(this);
        s.setText("Automatisch einspielen");
        s.setTextSize(16);
        s.setTypeface(schrift(false));
        s.setMinHeight(dp(52));
        s.setChecked(Updater.an(this));
        s.setOnCheckedChangeListener((v, an) -> { Updater.werte(this).edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); zeigeUpdate(); });
        l.addView(s, new LinearLayout.LayoutParams(-1, -2));
        updateFeld = new LinearLayout(this);
        updateFeld.setOrientation(LinearLayout.VERTICAL);
        l.addView(updateFeld);
        return l;
    }

    private void zeile(LinearLayout l, String name, String url) {
        TextView t = text(name, 17, false, R.color.text);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(56));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        t.setOnClickListener(v -> gehe(url));
        l.addView(t);
        View s = new View(this);
        s.setBackgroundColor(getColor(R.color.linie));
        l.addView(s, new LinearLayout.LayoutParams(-1, dp(1)));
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
        updateFeld.removeAllViews();
        String t = s == Updater.Stand.SUCHT ? "Suche nach Updates …" : s == Updater.Stand.AKTUELL ? "Du hast die neueste Version " + BuildConfig.VERSION_NAME + "."
                : s == Updater.Stand.BEREIT ? "Version " + Updater.version + " ist da." : s == Updater.Stand.LAEDT ? "Update wird geladen: " + Updater.prozent + " %"
                : s == Updater.Stand.FEHLER ? Updater.fehler : "Du hast Version " + BuildConfig.VERSION_NAME + ".";
        TextView u = text(t, 15, false, R.color.leise);
        u.setPadding(0, dp(4), 0, dp(14));
        updateFeld.addView(u);
        if (Updater.an(this) && !Updater.darf(this)) {
            TextView h = text("Damit Updates automatisch kommen, braucht die App einmal deine Erlaubnis.", 15, false, R.color.leise);
            h.setPadding(0, 0, 0, dp(12));
            updateFeld.addView(h);
            updateFeld.addView(taste("Updates erlauben", true, v -> erlauben()));
            updateFeld.addView(new View(this), new LinearLayout.LayoutParams(1, dp(10)));
        }
        if (s == Updater.Stand.BEREIT) updateFeld.addView(taste("Einspielen", true, v -> update()));
        else if (s != Updater.Stand.LAEDT && s != Updater.Stand.SUCHT) updateFeld.addView(taste("Nach Updates suchen", false, v -> Updater.suche(this, false)));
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

    /** Banner nur auf der Startseite des Shops, nie im Warenkorb, beim Bestellen, beim Tippen oder auf sehr flachen Bildschirmen. */
    private boolean werbungPasst() {
        String u = web.getUrl();
        return mehr.getVisibility() != View.VISIBLE && !kaputt && !tippt && u != null && istStart(Uri.parse(u)) && getResources().getConfiguration().screenHeightDp >= 600;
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
            banner = w.ansicht(this, () -> draussen(Uri.parse(w.url)), h -> {
                if (banner == null || banner.getLayoutParams() == null) return;
                werbungHoehe = h;
                banner.getLayoutParams().height = Math.max(1, dp(h));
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
            werbung.addView(banner, new LinearLayout.LayoutParams(-1, 1));
            zeigeWerbung();
        });
    }

    private void schliesseWerbung() {
        werbungZu = true;
        WebView b = banner;
        banner = null;
        werbung.setVisibility(View.GONE);
        if (b != null) { werbung.removeView(b); b.destroy(); }
    }

    private static boolean istStart(Uri u) { return "oneberlinmedia.de".equals(u.getHost()) && "/shop/".equals(u.getPath()) && u.getQueryParameter("s") == null; }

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
        s.setUserAgentString(s.getUserAgentString() + " HolDirShopApp/" + BuildConfig.VERSION_NAME);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true); // für die Bezahlfenster
    }

    /** Eigene Seiten und die Bezahlseiten bleiben in der App, alles andere öffnet der Browser. */
    static boolean bleibt(Uri u) {
        String h = u.getHost();
        if (h == null || !"https".equals(u.getScheme())) return false;
        for (String d : new String[]{"oneberlinmedia.de", "paypal.com", "stripe.com", "woocommerce.com"})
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
        /** Das schwebende Siegel der Webseite würde Knöpfe verdecken, und Werbenetzwerke bleiben draußen. */
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString(), h = String.valueOf(r.getUrl().getHost());
            return !r.isForMainFrame() && (u.startsWith("https://www.it-recht-kanzlei.de/trustwidget/") || h.endsWith("pubmine.com") || u.contains("/wordads"))
                    ? new WebResourceResponse("text/javascript", "utf-8", new java.io.ByteArrayInputStream(new byte[0])) : null;
        }
        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap b) { kaputt = false; markiereNach(url); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean neu) { markiereNach(url); zeigeWerbung(); }
        @Override public void onPageFinished(WebView v, String url) {
            fehlt.setVisibility(kaputt ? View.VISIBLE : View.GONE);
            zeigeWerbung();
            CookieManager.getInstance().flush();
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) { kaputt = true; fehlt.setVisibility(View.VISIBLE); }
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
        if (mehr.getVisibility() == View.VISIBLE) { zeigeMehr(false); return; }
        if (web.canGoBack()) { web.goBack(); return; }
        if (SystemClock.elapsedRealtime() - zurueckUm > 2500) {
            zurueckUm = SystemClock.elapsedRealtime();
            android.widget.Toast.makeText(this, "Noch einmal zurück beendet die App", android.widget.Toast.LENGTH_SHORT).show();
        } else super.onBackPressed();
    }
}
