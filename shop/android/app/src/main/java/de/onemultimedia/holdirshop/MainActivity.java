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
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Der Shop mit fester Leiste unten und eigenen Updates. */
public final class MainActivity extends Activity {
    static final String HAUS = "https://oneberlinmedia.de";
    private static final String SHOP = HAUS + "/shop/", KORB = HAUS + "/warenkorb/", KONTO = HAUS + "/mein-konto/", ART = HAUS + "/produktkategorie/";
    /** Dieselben Kategorien wie im Kopf der Webseite. */
    private static final String[][] ARTEN = {{"Alles", SHOP}, {"Bücher", ART + "buecher/"}, {"Reise-eSIM", ART + "reise-esim/"}, {"T-Shirts", ART + "t-shirt/"}};
    static volatile boolean sichtbar;

    private float dichte;
    private WebView web;
    private ProgressBar balken;
    private ScrollView mehr;
    private LinearLayout fehlt, band, updateFeld, kopf, suchzeile;
    private HorizontalScrollView artenzeile;
    private EditText suchfeld;
    private final LinearLayout[] arten = new LinearLayout[ARTEN.length];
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

        alles.addView(kopf = kopf());

        band = new LinearLayout(this);
        band.setGravity(Gravity.CENTER_VERTICAL);
        band.setPadding(dp(16), dp(8), dp(10), dp(8));
        band.setBackgroundColor(getColor(R.color.mint));
        band.setVisibility(View.GONE);
        alles.addView(band);

        FrameLayout mitte = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.grund));
        mitte.addView(web);
        fehlt = seiteFehlt();
        mitte.addView(fehlt);
        mehr = new ScrollView(this);
        mehr.setBackgroundColor(getColor(R.color.grund));
        mehr.setVisibility(View.GONE);
        mehr.addView(mehrInhalt());
        mitte.addView(mehr);
        balken = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        balken.setProgressTintList(ColorStateList.valueOf(getColor(R.color.orange)));
        mitte.addView(balken, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));

        View linie = new View(this);
        linie.setBackgroundColor(getColor(R.color.linie));
        alles.addView(linie, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout leiste = new LinearLayout(this);
        leiste.addView(knopf(0, R.drawable.i_shop, "Shop", v -> gehe(SHOP)));
        leiste.addView(knopf(1, R.drawable.i_suche, "Suche", v -> suche()));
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
    }

    @SuppressWarnings("deprecation")
    private void raender(View alles, View linie, View leiste) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController w = getWindow().getInsetsController();
            int unten = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; // oben weiße Zeichen auf Petrol
            if (w != null) w.setSystemBarsAppearance(unten, unten | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            alles.setOnApplyWindowInsetsListener((v, i) -> {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), t = i.getInsets(WindowInsets.Type.ime());
                boolean tippt0 = t.bottom > s.bottom; android.util.Log.i("HDSDIAG", "tastatur " + tippt0);
                boolean tippt = t.bottom > s.bottom;
                kopf.setPadding(0, s.top, 0, 0);
                v.setPadding(s.left, 0, s.right, Math.max(s.bottom, t.bottom));
                leiste.setVisibility(tippt ? View.GONE : View.VISIBLE);
                linie.setVisibility(leiste.getVisibility());
                return WindowInsets.CONSUMED;
            });
        } else {
            alles.setFitsSystemWindows(true);
            alles.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            getWindow().setStatusBarColor(getColor(R.color.petrol));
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

    private TextView taste(String s, boolean voll, View.OnClickListener l) {
        TextView t = text(s, 16, true, voll ? R.color.text : R.color.petrol);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(voll ? getColor(R.color.orange) : Color.WHITE);
        if (!voll) g.setStroke(dp(1), getColor(R.color.linie));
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
        k.setMinimumHeight(dp(64));
        k.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220F4C5C), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        ImageView i = new ImageView(this);
        i.setImageResource(bild);
        i.setPadding(dp(16), dp(3), dp(16), dp(3));
        k.addView(i, new LinearLayout.LayoutParams(dp(56), dp(30)));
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
            int f = getColor(i == nr ? R.color.petrol : R.color.leise);
            ImageView b = (ImageView) knoepfe[i].getChildAt(0);
            b.setImageTintList(ColorStateList.valueOf(f));
            b.setBackground(i == nr ? flaeche(R.color.mint, 15) : null);
            ((TextView) knoepfe[i].getChildAt(1)).setTextColor(f);
            knoepfe[i].setSelected(i == nr);
        }
    }

    private void markiereNach(String url) {
        if (url == null || mehr.getVisibility() == View.VISIBLE) return;
        boolean gesucht = url.startsWith(HAUS + "/?s="), alles = url.equals(SHOP) || url.startsWith(SHOP + "?") || url.startsWith(SHOP + "#") || url.startsWith(SHOP + "page/"),
                liste = gesucht || alles || url.startsWith(ART); // Produkte liegen auch unter /shop/ und bekommen den schmalen Kopf
        markiere(gesucht ? 1 : url.startsWith(KORB) || url.startsWith(HAUS + "/kasse") || !url.startsWith(HAUS) ? 2 : liste || url.startsWith(SHOP) ? 0 : 3);
        suchzeile.setVisibility(liste ? View.VISIBLE : View.GONE);
        artenzeile.setVisibility(suchzeile.getVisibility());
        if (!gesucht && !suchfeld.hasFocus()) suchfeld.setText("");
        for (int i = 0; i < arten.length; i++) {
            boolean an = i == 0 ? alles : url.startsWith(ARTEN[i][1]);
            arten[i].getChildAt(1).setVisibility(an ? View.VISIBLE : View.INVISIBLE);
            arten[i].setSelected(an);
        }
    }

    /** Suchfeld öffnen, von jeder Seite aus. */
    private void suche() {
        zeigeMehr(false);
        markiere(1);
        suchzeile.setVisibility(View.VISIBLE);
        suchfeld.requestFocus();
        suchfeld.selectAll();
        suchfeld.post(() -> tastatur().showSoftInput(suchfeld, 0));
    }

    private void sucheLos() {
        android.util.Log.i("HDSDIAG", "sucheLos [" + suchfeld.getText() + "]");
        String s = suchfeld.getText().toString().trim();
        if (s.isEmpty()) { suche(); return; }
        gehe(HAUS + "/?s=" + Uri.encode(s) + "&post_type=product");
    }

    private InputMethodManager tastatur() { return getSystemService(InputMethodManager.class); }

    private void gehe(String url) {
        android.util.Log.i("HDSDIAG", "gehe " + url + " fokus " + getCurrentFocus());
        zeigeMehr(false);
        tastatur().hideSoftInputFromWindow(suchfeld.getWindowToken(), 0);
        kopf.requestFocus(); // nicht die Webseite, sonst bleibt die Tastatur offen und verdeckt die Leiste
        web.loadUrl(url);
    }

    private void zeigeMehr(boolean an) {
        mehr.setVisibility(an ? View.VISIBLE : View.GONE);
        if (an) { markiere(3); suchzeile.setVisibility(View.GONE); artenzeile.setVisibility(View.GONE); zeigeUpdate(); } else markiereNach(web.getUrl());
    }

    private LinearLayout seiteFehlt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(getColor(R.color.grund));
        l.setPadding(dp(32), 0, dp(32), 0);
        l.setVisibility(View.GONE);
        TextView t = text("Keine Verbindung", 24, true, R.color.petrol), u = text("Prüf dein Internet und versuch es noch einmal.", 16, false, R.color.leise);
        t.setGravity(Gravity.CENTER);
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
        TextView m = text("Mehr", 28, true, R.color.petrol);
        m.setPadding(0, 0, 0, dp(14));
        l.addView(m);
        LinearLayout k = karte(l);
        zeile(k, "Mein Konto und Bestellungen", KONTO);
        zeile(k, "AGB und Widerruf", HAUS + "/agb-widerrufsbelehrung/");
        zeile(k, "Kontakt", HAUS + "/kontakt/");
        zeile(k, "Datenschutz", HAUS + "/datenschutzerklaerung/");
        zeile(k, "Impressum", HAUS + "/impressum/");
        TextView t = text("Updates", 20, true, R.color.petrol);
        t.setPadding(0, dp(28), 0, dp(12));
        l.addView(t);
        LinearLayout u = karte(l);
        u.setPadding(dp(18), dp(6), dp(18), dp(18));
        Switch s = new Switch(this);
        s.setText("Automatisch einspielen");
        s.setTextSize(16);
        s.setTypeface(schrift(false));
        s.setMinHeight(dp(52));
        s.setChecked(Updater.an(this));
        s.setOnCheckedChangeListener((v, an) -> { Updater.werte(this).edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); zeigeUpdate(); });
        u.addView(s, new LinearLayout.LayoutParams(-1, -2));
        updateFeld = new LinearLayout(this);
        updateFeld.setOrientation(LinearLayout.VERTICAL);
        u.addView(updateFeld);
        return l;
    }

    private GradientDrawable flaeche(int farbe, float rund) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(farbe));
        g.setCornerRadius(dp(rund));
        return g;
    }

    private LinearLayout karte(LinearLayout l) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setBackground(flaeche(R.color.mint, 14));
        k.setClipToOutline(true);
        l.addView(k, new LinearLayout.LayoutParams(-1, -2));
        return k;
    }

    private void zeile(LinearLayout l, String name, String url) {
        if (l.getChildCount() > 0) {
            View s = new View(this);
            s.setBackgroundColor(getColor(R.color.linie));
            l.addView(s, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        TextView t = text(name, 17, false, R.color.text);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(56));
        t.setPadding(dp(18), 0, dp(14), 0);
        t.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.i_pfeil, 0);
        t.setCompoundDrawableTintList(ColorStateList.valueOf(getColor(R.color.petrol)));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220F4C5C), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        t.setOnClickListener(v -> gehe(url));
        l.addView(t);
    }

    /** Kopf wie auf der Webseite: Petrol, darin Logo, Konto, Suche und Kategorien. */
    private LinearLayout kopf() {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setBackgroundColor(getColor(R.color.petrol));

        LinearLayout oben = new LinearLayout(this);
        oben.setGravity(Gravity.CENTER_VERTICAL);
        oben.setPadding(dp(16), dp(6), dp(6), dp(6));
        LinearLayout marke = new LinearLayout(this);
        marke.setGravity(Gravity.CENTER_VERTICAL);
        ImageView symbol = new ImageView(this);
        symbol.setImageResource(R.drawable.symbol);
        marke.addView(symbol, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = text("OneBerlinShop", 21, true, android.R.color.white);
        name.setLetterSpacing(-.03f);
        name.setPadding(dp(11), 0, 0, 0);
        marke.addView(name);
        marke.setOnClickListener(v -> gehe(SHOP));
        oben.addView(marke, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView konto = new ImageView(this);
        konto.setImageResource(R.drawable.i_konto);
        konto.setContentDescription("Mein Konto");
        konto.setPadding(dp(12), dp(12), dp(12), dp(12));
        konto.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, null));
        konto.setOnClickListener(v -> gehe(KONTO));
        oben.addView(konto, new LinearLayout.LayoutParams(dp(48), dp(48)));
        k.addView(oben);

        suchzeile = new LinearLayout(this);
        suchzeile.setPadding(dp(16), dp(4), dp(16), dp(10));
        suchfeld = new EditText(this);
        suchfeld.setHint("Buch oder Shirt suchen");
        suchfeld.setTextSize(16);
        suchfeld.setTypeface(schrift(false));
        suchfeld.setTextColor(getColor(R.color.text));
        suchfeld.setHintTextColor(getColor(R.color.leise));
        suchfeld.setSingleLine(true);
        suchfeld.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        suchfeld.setBackground(flaeche(android.R.color.white, 10));
        suchfeld.setPadding(dp(14), 0, dp(14), 0);
        suchfeld.setOnEditorActionListener((v, a, e) -> {
            android.util.Log.i("HDSDIAG", "aktion " + a + " " + e);
            if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) sucheLos();
            return true;
        });
        suchzeile.addView(suchfeld, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView los = taste("Suchen", true, v -> sucheLos());
        los.setMinHeight(dp(48));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(48));
        p.leftMargin = dp(8);
        suchzeile.addView(los, p);
        k.addView(suchzeile);

        LinearLayout reihe = new LinearLayout(this);
        reihe.setPadding(dp(6), 0, dp(6), 0);
        for (int i = 0; i < ARTEN.length; i++) {
            String ziel = ARTEN[i][1];
            LinearLayout a = arten[i] = new LinearLayout(this);
            a.setOrientation(LinearLayout.VERTICAL);
            a.setPadding(dp(10), 0, dp(10), 0);
            TextView t = text(ARTEN[i][0], 16, true, android.R.color.white);
            t.setGravity(Gravity.CENTER);
            a.addView(t, new LinearLayout.LayoutParams(-2, dp(44)));
            View strich = new View(this);
            strich.setBackgroundColor(getColor(R.color.orange));
            a.addView(strich, new LinearLayout.LayoutParams(-1, dp(4)));
            a.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
            a.setOnClickListener(v -> gehe(ziel));
            reihe.addView(a);
        }
        artenzeile = new HorizontalScrollView(this);
        artenzeile.setHorizontalScrollBarEnabled(false);
        artenzeile.addView(reihe);
        k.addView(artenzeile);
        k.setFocusableInTouchMode(true); // sonst springt beim Start die Tastatur auf
        return k;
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
        /** Das schwebende Siegel der Webseite würde Knöpfe verdecken, und die App ist ohne Werbung. */
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString(), h = String.valueOf(r.getUrl().getHost());
            return !r.isForMainFrame() && (u.startsWith("https://www.it-recht-kanzlei.de/trustwidget/") || h.endsWith("pubmine.com") || u.contains("/wordads"))
                    ? new WebResourceResponse("text/javascript", "utf-8", new java.io.ByteArrayInputStream(new byte[0])) : null;
        }
        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap b) { android.util.Log.i("HDSDIAG", "start " + url); kaputt = false; markiereNach(url); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean neu) { markiereNach(url); }
        @Override public void onPageFinished(WebView v, String url) {
            fehlt.setVisibility(kaputt ? View.VISIBLE : View.GONE);
            CookieManager.getInstance().flush();
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            android.util.Log.i("HDSDIAG", "fehler " + r.isForMainFrame() + " " + r.getUrl() + " " + e.getDescription());
            if (r.isForMainFrame()) { kaputt = true; fehlt.setVisibility(View.VISIBLE); }
        }
        @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
            android.util.Log.i("HDSDIAG", "http " + r.isForMainFrame() + " " + e.getStatusCode());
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
            android.util.Log.i("HDSDIAG", "fortschritt " + p + " " + v.getUrl());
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
        zeigeUpdate();
        if (wollteUpdate) { wollteUpdate = false; if (Updater.darf(this)) Updater.installiere(this); }
    }

    @Override protected void onPause() {
        sichtbar = false;
        web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    @Override protected void onDestroy() {
        if (isFinishing()) Updater.anzeige = null;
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
