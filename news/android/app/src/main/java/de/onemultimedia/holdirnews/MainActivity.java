package de.onemultimedia.holdirnews;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.webkit.ValueCallback;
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

/** Die Zeitung mit fester Leiste unten, Teilen, Meldungen über neue Artikel und eigenen Updates. */
public final class MainActivity extends Activity {
    static final String HAUS = "https://oneberlinmedia.de";
    private static final String TITEL = HAUS + "/news/", THEMA = TITEL + "?thema=", IMMO = HAUS + "/immobilien/", MARKT = HAUS + "/markt/";
    private static final int FOTOS = 2;
    static volatile boolean sichtbar;

    private float dichte;
    private WebView web;
    private ProgressBar balken;
    private ScrollView mehr;
    private LinearLayout fehlt, band, updateFeld;
    private final LinearLayout[] knoepfe = new LinearLayout[4];
    private ImageView teilen;
    private Switch meldungen;
    private Dialog voll;
    private ValueCallback<Uri[]> wartet;
    private Uri kamerabild;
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
        kopf.setPadding(dp(12), dp(6), dp(6), dp(6));
        kopf.setBackgroundColor(getColor(R.color.schwarz));
        ImageView symbol = new ImageView(this);
        symbol.setImageResource(R.drawable.symbol);
        kopf.addView(symbol, new LinearLayout.LayoutParams(dp(52), dp(52)));
        TextView name = text("OneBerlinNews", 21, true, android.R.color.white);
        name.setLetterSpacing(-.03f);
        name.setPadding(dp(10), 0, 0, 0);
        kopf.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        teilen = new ImageView(this);
        teilen.setImageResource(R.drawable.i_teilen);
        teilen.setScaleType(ImageView.ScaleType.CENTER);
        teilen.setContentDescription("Artikel teilen");
        teilen.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        teilen.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, null));
        teilen.setVisibility(View.INVISIBLE);
        teilen.setOnClickListener(v -> teile());
        kopf.addView(teilen, new LinearLayout.LayoutParams(dp(48), dp(48)));
        kopf.setOnClickListener(v -> gehe(TITEL));
        alles.addView(kopf);

        band = new LinearLayout(this);
        band.setGravity(Gravity.CENTER_VERTICAL);
        band.setPadding(dp(16), dp(8), dp(10), dp(8));
        band.setBackgroundColor(getColor(R.color.grau));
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
        balken.setProgressTintList(ColorStateList.valueOf(getColor(R.color.rot)));
        mitte.addView(balken, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));

        View linie = new View(this);
        linie.setBackgroundColor(getColor(R.color.linie));
        alles.addView(linie, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout leiste = new LinearLayout(this);
        leiste.addView(knopf(0, R.drawable.i_zeitung, "Titelseite", v -> gehe(TITEL)));
        leiste.addView(knopf(1, R.drawable.i_haus, "Immobilien", v -> gehe(IMMO)));
        leiste.addView(knopf(2, R.drawable.i_markt, "Kleinanzeigen", v -> gehe(MARKT)));
        leiste.addView(knopf(3, R.drawable.i_mehr, "Mehr", v -> zeigeMehr(true)));
        alles.addView(leiste);
        setContentView(alles);
        raender(alles, kopf, linie, leiste);

        richteWebEin(web);
        web.setWebChromeClient(new Rahmen());
        web.setWebViewClient(new Seiten());
        markiere(0);
        if (b == null || web.restoreState(b) == null) web.loadUrl(ziel(getIntent()));
        Updater.anzeige = this::zeigeUpdate;
        Updater.suche(this, true);
    }

    @SuppressWarnings("deprecation")
    private void raender(View alles, View kopf, View linie, View leiste) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController w = getWindow().getInsetsController();
            int oben = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS, unten = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (w != null) w.setSystemBarsAppearance(unten, oben | unten);  // weiße Zeichen auf dem schwarzen Kopf
            alles.setOnApplyWindowInsetsListener((v, i) -> {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), t = i.getInsets(WindowInsets.Type.ime());
                boolean tippt = t.bottom > s.bottom;
                v.setPadding(s.left, 0, s.right, Math.max(s.bottom, t.bottom));
                kopf.setPadding(dp(12), s.top + dp(6), dp(6), dp(6));
                leiste.setVisibility(tippt ? View.GONE : View.VISIBLE);
                linie.setVisibility(leiste.getVisibility());
                return WindowInsets.CONSUMED;
            });
        } else {
            getWindow().setStatusBarColor(getColor(R.color.schwarz));
            alles.setFitsSystemWindows(true);
            alles.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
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
        k.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22CC0204), null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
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
        markiere(url.startsWith(IMMO) ? 1 : url.startsWith(MARKT) ? 2 : 0);
    }

    /** Teilen geht bei Artikeln, nicht auf Übersichten. */
    private void zeigeTeilen(String url) {
        String p = url == null ? null : Uri.parse(url).getPath();
        boolean artikel = p != null && p.length() > 1 && !p.matches("/(news|kontakt|impressum|datenschutzerklaerung|app-store|mein-konto.*|immobilien(/(tarife|objekt-einstellen|meine-objekte|objekte))?|markt(/(verkaufen|anzeige-aufgeben|meine-anzeigen|regeln))?)/?");
        teilen.setVisibility(artikel && mehr.getVisibility() != View.VISIBLE ? View.VISIBLE : View.INVISIBLE);
    }

    private void teile() {
        if (web.getUrl() == null) return;
        String titel = web.getTitle() == null ? "" : web.getTitle().replaceFirst(" – OneBerlinMedia$", "") + "\n";
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, titel + Uri.parse(web.getUrl()).buildUpon().clearQuery().fragment(null).build()), "Artikel teilen"));
    }

    /** Eine Meldung öffnet ihren Artikel, sonst startet die Titelseite. */
    private static String ziel(Intent i) {
        String z = i == null ? null : i.getStringExtra("ziel");
        return z != null && z.startsWith(HAUS + "/") ? z : TITEL;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra("ziel")) gehe(ziel(i));
    }

    private void gehe(String url) {
        zeigeMehr(false);
        web.loadUrl(url);
    }

    private void zeigeMehr(boolean an) {
        mehr.setVisibility(an ? View.VISIBLE : View.GONE);
        if (an) { markiere(3); zeigeUpdate(); meldungen.setChecked(NeuDienst.an(this)); } else markiereNach(web.getUrl());
        zeigeTeilen(web.getUrl());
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
        l.addView(taste("Noch einmal versuchen", true, v -> { if (web.getUrl() == null) web.loadUrl(TITEL); else web.reload(); }), new LinearLayout.LayoutParams(-2, -2));
        return l;
    }

    private View mehrInhalt() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(20), dp(20), dp(28));
        l.addView(text("Rubriken", 28, true, R.color.text));
        String[][] rubriken = {{"Berlin", "berlin"}, {"Blaulicht Berlin", "blaulicht"}, {"News", "aktuell"}, {"Politik", "politik"}, {"Wirtschaft", "wirtschaft"}, {"Sport", "sport"},
                {"Leute", "leute"}, {"Leben", "leben"}, {"Ratgeber", "ratgeber"}, {"Horoskop", "horoskop"}, {"Leser-Ticker", "leser"}, {"In eigener Sache", "oneberlin"}};
        for (int i = 0; i < rubriken.length; i += 2) {
            LinearLayout paar = new LinearLayout(this);
            for (int j = i; j < i + 2; j++) {
                LinearLayout halb = new LinearLayout(this);
                halb.setOrientation(LinearLayout.VERTICAL);
                zeile(halb, rubriken[j][0], THEMA + rubriken[j][1]);
                LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(0, -2, 1);
                if (j > i) m.leftMargin = dp(20);
                paar.addView(halb, m);
            }
            l.addView(paar);
        }
        gruppe(l, "Immobilien und Kleinanzeigen");
        zeile(l, "Objekt anbieten", IMMO + "tarife/");
        zeile(l, "Meine Objekte", IMMO + "meine-objekte/");
        zeile(l, "Anzeige aufgeben", MARKT + "anzeige-aufgeben/");
        zeile(l, "Meine Anzeigen", MARKT + "meine-anzeigen/");
        gruppe(l, "Über uns");
        zeile(l, "Kontakt", HAUS + "/kontakt/");
        zeile(l, "Datenschutz", HAUS + "/datenschutzerklaerung/");
        zeile(l, "Impressum", HAUS + "/impressum/");
        TextView n = text("Meldungen", 20, true, R.color.text);
        n.setPadding(0, dp(28), 0, dp(6));
        l.addView(n);
        meldungen = schalter("Neue Artikel melden", NeuDienst.an(this), this::melden);
        l.addView(meldungen, new LinearLayout.LayoutParams(-1, -2));
        android.appwidget.AppWidgetManager m = getSystemService(android.appwidget.AppWidgetManager.class);
        if (m != null && m.isRequestPinAppWidgetSupported()) {
            TextView w = text("Widget", 20, true, R.color.text), x = text("Tageshoroskop und Schlagzeilen auf deinem Startbildschirm. Tippe dort auf das Zeichen, um dein Sternzeichen zu wählen.", 15, false, R.color.leise);
            w.setPadding(0, dp(28), 0, dp(6));
            x.setPadding(0, 0, 0, dp(14));
            l.addView(w);
            l.addView(x);
            l.addView(taste("Widget hinzufügen", false, v -> m.requestPinAppWidget(new android.content.ComponentName(this, Widget.class), null, null)));
        }
        TextView t = text("Updates", 20, true, R.color.text);
        t.setPadding(0, dp(28), 0, dp(6));
        l.addView(t);
        l.addView(schalter("Automatisch einspielen", Updater.an(this), an -> { Updater.werte(this).edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); zeigeUpdate(); }), new LinearLayout.LayoutParams(-1, -2));
        updateFeld = new LinearLayout(this);
        updateFeld.setOrientation(LinearLayout.VERTICAL);
        l.addView(updateFeld);
        return l;
    }

    private Switch schalter(String name, boolean an, java.util.function.Consumer<Boolean> dann) {
        Switch s = new Switch(this);
        s.setText(name);
        s.setTextSize(16);
        s.setTypeface(schrift(false));
        s.setMinHeight(dp(52));
        s.setChecked(an);
        s.setOnCheckedChangeListener((v, x) -> dann.accept(x));
        return s;
    }

    /** Ab Android 13 fragt das Gerät einmal, ob die App Meldungen zeigen darf. */
    private void melden(boolean an) {
        if (an == NeuDienst.an(this)) return;
        if (an && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        else NeuDienst.stelle(this, an);
    }

    @Override public void onRequestPermissionsResult(int nr, String[] was, int[] ja) {
        boolean darf = ja.length > 0 && ja[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        NeuDienst.stelle(this, darf);
        meldungen.setChecked(darf);
        if (!darf) android.widget.Toast.makeText(this, "Erlaube Meldungen in den Einstellungen deines Handys.", android.widget.Toast.LENGTH_LONG).show();
    }

    private void gruppe(LinearLayout l, String name) {
        TextView t = text(name, 20, true, R.color.text);
        t.setPadding(0, dp(28), 0, dp(6));
        l.addView(t);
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
        s.setUserAgentString(s.getUserAgentString() + " HolDirNewsApp/" + BuildConfig.VERSION_NAME);
    }

    /** Eigene Seiten bleiben in der App, alles andere öffnet der Browser. */
    static boolean bleibt(Uri u) {
        String h = u.getHost();
        return "https".equals(u.getScheme()) && ("oneberlinmedia.de".equals(h) || "www.oneberlinmedia.de".equals(h));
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
        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap b) { kaputt = false; markiereNach(url); zeigeTeilen(url); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean neu) { markiereNach(url); zeigeTeilen(url); }
        @Override public void onPageFinished(WebView v, String url) {
            fehlt.setVisibility(kaputt ? View.VISIBLE : View.GONE);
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

        /** Links in neuen Fenstern: eigene Seiten öffnen sich in der App, alles andere im Browser. */
        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean getippt, Message m) {
            WebView neu = new WebView(MainActivity.this);
            neu.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                    if (bleibt(r.getUrl())) web.loadUrl(r.getUrl().toString()); else draussen(r.getUrl());
                    w.post(w::destroy);
                    return true;
                }
            });
            ((WebView.WebViewTransport) m.obj).setWebView(neu);
            m.sendToTarget();
            return true;
        }

        /** Fotos für Anzeigen und Objekte: aufnehmen oder auswählen. */
        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> ziel, FileChooserParams p) {
            fertig(null);
            wartet = ziel;
            Intent wahl = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            Intent i = Intent.createChooser(wahl, "Foto aufnehmen oder auswählen");
            kamerabild = null;
            if (Build.VERSION.SDK_INT >= 29) try {
                ContentValues w = new ContentValues();
                w.put(MediaStore.Images.Media.DISPLAY_NAME, "OneBerlinNews-" + System.currentTimeMillis() + ".jpg");
                w.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                kamerabild = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, w);
                Intent k = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, kamerabild)
                        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                k.setClipData(ClipData.newRawUri("", kamerabild));
                i.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{k});
            } catch (RuntimeException e) { kamerabild = null; }
            try { startActivityForResult(i, FOTOS); } catch (ActivityNotFoundException e) { fertig(null); }
            return true;
        }

        /** Live-Sendung und Videos im Vollbild. */
        @Override public void onShowCustomView(View v, CustomViewCallback zurueck) {
            if (voll != null) { zurueck.onCustomViewHidden(); return; }
            voll = new Dialog(MainActivity.this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            voll.setContentView(v);
            voll.setOnDismissListener(d -> { voll = null; zurueck.onCustomViewHidden(); });
            voll.show();
        }
        @Override public void onHideCustomView() { if (voll != null) voll.dismiss(); }
    }

    private void fertig(Uri[] u) {
        if (wartet != null) wartet.onReceiveValue(u);
        wartet = null;
    }

    @Override protected void onActivityResult(int nr, int ergebnis, Intent i) {
        if (nr != FOTOS) return;
        Uri[] u = null;
        if (ergebnis == RESULT_OK) {
            if (i != null && i.getClipData() != null) {
                u = new Uri[i.getClipData().getItemCount()];
                for (int n = 0; n < u.length; n++) u[n] = i.getClipData().getItemAt(n).getUri();
            } else if (i != null && i.getData() != null) u = new Uri[]{i.getData()};
            else if (kamerabild != null) { u = new Uri[]{kamerabild}; kamerabild = null; }
        }
        // Nicht benutzter Platz für ein Kamerafoto
        if (kamerabild != null) try { getContentResolver().delete(kamerabild, null, null); } catch (RuntimeException e) { /* schon weg */ }
        kamerabild = null;
        fertig(u);
    }

    // ---- Ablauf ----

    @Override protected void onResume() {
        super.onResume();
        sichtbar = true;
        NeuDienst.gelesen(this);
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
        if (voll != null) voll.dismiss();
        fertig(null);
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
