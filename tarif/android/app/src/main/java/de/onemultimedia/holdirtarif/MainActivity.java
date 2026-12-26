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

/** Tarife und Beratung: eigener Startbildschirm, der Telekom-Shop des Beraters und eigene Updates. */
public final class MainActivity extends Activity {
    static final String HAUS = "https://oneberlinmedia.de";
    private static final String SHOP = "https://0100292764.telekom-profis.de/";
    private static final String HINWEIS = "HolDirTarif ist die App von OneBerlinMedia, keine App der Deutschen Telekom. Deinen Vertrag schließt du direkt mit dem Anbieter.";
    static volatile boolean sichtbar;

    private float dichte;
    private WebView web;
    private ProgressBar balken;
    private final ScrollView[] seiten = new ScrollView[4]; // 1 ist die Webansicht
    private LinearLayout fehlt, band, updateFeld;
    private final LinearLayout[] knoepfe = new LinearLayout[4];
    private boolean kaputt, wollteUpdate;
    private int offen;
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
        TextView name = text("HolDirTarif", 20, true, R.color.text);
        name.setLetterSpacing(-.03f);
        name.setPadding(dp(10), 0, 0, 0);
        kopf.addView(name);
        kopf.setOnClickListener(v -> zeige(0));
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
        seite(mitte, 0, startInhalt());
        seite(mitte, 2, beratungInhalt());
        seite(mitte, 3, mehrInhalt());
        balken = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        balken.setProgressTintList(ColorStateList.valueOf(getColor(R.color.gelb)));
        mitte.addView(balken, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));

        View linie = new View(this);
        linie.setBackgroundColor(getColor(R.color.linie));
        alles.addView(linie, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout leiste = new LinearLayout(this);
        leiste.addView(knopf(0, R.drawable.i_start, "Start", v -> zeige(0)));
        leiste.addView(knopf(1, R.drawable.i_tarif, "Tarife", v -> shop()));
        leiste.addView(knopf(2, R.drawable.i_beratung, "Beratung", v -> zeige(2)));
        leiste.addView(knopf(3, R.drawable.i_mehr, "Mehr", v -> zeige(3)));
        alles.addView(leiste);
        setContentView(alles);
        raender(alles, linie, leiste);

        richteWebEin(web);
        web.setWebChromeClient(new Rahmen());
        web.setWebViewClient(new Seiten());
        balken.setVisibility(View.GONE);
        if (b != null) web.restoreState(b);
        zeige(b == null ? 0 : b.getInt("offen"));
        Updater.anzeige = this::zeigeUpdate;
        Updater.suche(this, true);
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
                boolean tippt = t.bottom > s.bottom;
                v.setPadding(s.left, s.top, s.right, Math.max(s.bottom, t.bottom));
                leiste.setVisibility(tippt ? View.GONE : View.VISIBLE);
                linie.setVisibility(leiste.getVisibility());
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

    private void seite(FrameLayout mitte, int nr, View inhalt) {
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Color.WHITE);
        s.addView(inhalt);
        mitte.addView(s);
        seiten[nr] = s;
    }

    /** Zeigt Start, Webansicht, Beratung oder Mehr. */
    private void zeige(int nr) {
        offen = nr;
        for (int i = 0; i < seiten.length; i++) if (seiten[i] != null) seiten[i].setVisibility(i == nr ? View.VISIBLE : View.GONE);
        web.setVisibility(nr == 1 ? View.VISIBLE : View.INVISIBLE);
        if (nr != 1) { balken.setVisibility(View.GONE); fehlt.setVisibility(View.GONE); } else if (kaputt) fehlt.setVisibility(View.VISIBLE);
        markiere(nr);
        if (nr == 3) zeigeUpdate();
    }

    /** Öffnet den Shop. Ein begonnener Vertrag bleibt offen, ein zweiter Tipp führt zur ersten Seite. */
    private void shop() {
        String u = web.getUrl();
        if (offen == 1 || u == null || kaputt || Uri.parse(u).getHost() == null || !Uri.parse(u).getHost().endsWith("telekom-profis.de")) web.loadUrl(SHOP);
        zeige(1);
    }

    private void gehe(String url) {
        web.loadUrl(url);
        zeige(1);
    }

    private TextView absatz(String s, float sp, int farbe, int oben) {
        TextView t = text(s, sp, false, farbe);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(0, dp(oben), 0, 0);
        return t;
    }

    private LinearLayout.LayoutParams breit(int oben) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(oben);
        return p;
    }

    private void punkt(LinearLayout l, String name, String mehr) {
        TextView t = text(name, 18, true, R.color.text);
        t.setPadding(0, dp(18), 0, 0);
        l.addView(t);
        TextView u = absatz(mehr, 16, R.color.leise, 2);
        u.setPadding(0, dp(2), 0, dp(18));
        l.addView(u);
        View s = new View(this);
        s.setBackgroundColor(getColor(R.color.linie));
        l.addView(s, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private View startInhalt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL);
        rot.setBackgroundColor(getColor(R.color.rot));
        rot.setPadding(dp(20), dp(32), dp(20), dp(32));
        TextView t = text("Mobilfunk, Internet und TV", 34, true, android.R.color.white);
        t.setLetterSpacing(-.03f);
        rot.addView(t);
        rot.addView(absatz("Telekom-Tarife mit persönlicher Beratung aus Berlin.", 18, android.R.color.white, 12));
        TextView k = taste("Tarife ansehen", false, v -> shop());
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(getColor(R.color.gelb));
        k.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), g, null));
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-2, -2);
        kp.topMargin = dp(24);
        rot.addView(k, kp);
        l.addView(rot);
        LinearLayout u = new LinearLayout(this);
        u.setOrientation(LinearLayout.VERTICAL);
        u.setPadding(dp(20), dp(12), dp(20), dp(28));
        punkt(u, "Mobilfunk", "Tarife für dein Handy");
        punkt(u, "Festnetz und Internet", "Der Anschluss für dein Zuhause");
        punkt(u, "TV", "Fernsehen über deinen Internetanschluss");
        TextView f = text("Welcher Tarif passt zu dir?", 22, true, R.color.text);
        f.setPadding(0, dp(28), 0, 0);
        u.addView(f);
        u.addView(absatz("Ruf an oder schreib eine E-Mail. Wir finden es zusammen heraus.", 16, R.color.leise, 6));
        u.addView(taste("Beratung holen", true, v -> zeige(2)), breit(18));
        u.addView(absatz(HINWEIS, 13, R.color.leise, 24));
        l.addView(u);
        return l;
    }

    private View beratungInhalt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(20), dp(20), dp(28));
        l.addView(text("Persönliche Beratung", 28, true, R.color.text));
        l.addView(absatz("Michel Nörenberg von OneBerlinMedia berät dich zu Mobilfunk, Festnetz, Internet und TV.", 17, R.color.text, 10));
        l.addView(taste("030 43970651 anrufen", true, v -> draussen(Uri.parse("tel:+493043970651"))), breit(24));
        l.addView(taste("E-Mail schreiben", false, v -> draussen(Uri.parse("mailto:kontakt@oneberlinmedia.de?subject=Tarifberatung"))), breit(10));
        TextView t = text("Gut zu wissen für das Gespräch", 20, true, R.color.text);
        t.setPadding(0, dp(32), 0, 0);
        l.addView(t);
        punkt(l, "Dein jetziger Vertrag", "Anbieter, Preis und Ende der Laufzeit");
        punkt(l, "Deine Adresse", "Davon hängt ab, welches Internet bei dir möglich ist");
        punkt(l, "Dein Verbrauch", "Wie viel Datenvolumen du im Monat brauchst");
        l.addView(absatz("Schick keine Passwörter und keine Bankdaten per E-Mail.", 14, R.color.leise, 18));
        return l;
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

    private View mehrInhalt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(20), dp(20), dp(28));
        l.addView(text("Mehr", 28, true, R.color.text));
        zeile(l, "Kontakt", HAUS + "/kontakt/");
        zeile(l, "Datenschutz", HAUS + "/datenschutzerklaerung/");
        zeile(l, "Impressum", HAUS + "/impressum/");
        l.addView(absatz(HINWEIS, 14, R.color.leise, 16));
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
        s.setUserAgentString(s.getUserAgentString() + " HolDirTarifApp/" + BuildConfig.VERSION_NAME);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true); // für Anmeldung und Bestellung im Shop
    }

    /** Eigene Seiten und der Shop bleiben in der App, alles andere öffnet der Browser. */
    static boolean bleibt(Uri u) {
        String h = u.getHost();
        if (h == null || !"https".equals(u.getScheme())) return false;
        for (String d : new String[]{"oneberlinmedia.de", "telekom-profis.de", "telekom.de"})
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
        /** Das schwebende Siegel der Webseite würde Knöpfe verdecken, und die App ist ohne Werbung. */
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString(), h = String.valueOf(r.getUrl().getHost());
            return !r.isForMainFrame() && (u.startsWith("https://www.it-recht-kanzlei.de/trustwidget/") || h.endsWith("pubmine.com") || u.contains("/wordads"))
                    ? new WebResourceResponse("text/javascript", "utf-8", new java.io.ByteArrayInputStream(new byte[0])) : null;
        }
        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap b) { kaputt = false; }
        @Override public void onPageFinished(WebView v, String url) {
            fehlt.setVisibility(kaputt && offen == 1 ? View.VISIBLE : View.GONE);
            CookieManager.getInstance().flush();
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) { kaputt = true; if (offen == 1) fehlt.setVisibility(View.VISIBLE); }
        }
        @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
            if (r.isForMainFrame() && e.getStatusCode() >= 500) { kaputt = true; if (offen == 1) fehlt.setVisibility(View.VISIBLE); }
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
            balken.setVisibility(p < 100 && offen == 1 ? View.VISIBLE : View.GONE);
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
        zeigeUpdate();
        if (wollteUpdate) { wollteUpdate = false; if (Updater.darf(this)) Updater.installiere(this); }
    }

    @Override protected void onPause() {
        sichtbar = false;
        web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); b.putInt("offen", offen); }

    @Override protected void onDestroy() {
        if (isFinishing()) Updater.anzeige = null;
        super.onDestroy();
    }

    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (offen == 1 && web.canGoBack()) { web.goBack(); return; }
        if (offen != 0) { zeige(0); return; }
        if (SystemClock.elapsedRealtime() - zurueckUm > 2500) {
            zurueckUm = SystemClock.elapsedRealtime();
            android.widget.Toast.makeText(this, "Noch einmal zurück beendet die App", android.widget.Toast.LENGTH_SHORT).show();
        } else super.onBackPressed();
    }
}
