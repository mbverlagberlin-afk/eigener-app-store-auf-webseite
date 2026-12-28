package de.onemultimedia.holdirapps;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity implements Laden.Horcher {
    private static MainActivity sichtbar;
    private static final int APPS = 0, UPDATES = 1, INFO = 2;
    private static final int BREIT = ViewGroup.LayoutParams.MATCH_PARENT, HOCH = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Ui ui;
    private FrameLayout inhalt;
    private LinearLayout leiste, liste;
    private TextView zaehler;
    private int seite = APPS;
    private String detail, kategorie, wort = "";
    private int listeBei;
    private App nachErlaubnis;
    private List<App> alleNachErlaubnis;
    private String stand = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        LinearLayout wurzel = ui.spalte();
        inhalt = new FrameLayout(this);
        wurzel.addView(inhalt, new LinearLayout.LayoutParams(BREIT, 0, 1));
        View strich = new View(this);
        strich.setBackgroundColor(ui.farbe(R.color.linie));
        wurzel.addView(strich, ui.lp(BREIT, 1));
        leiste = ui.zeile();
        wurzel.addView(leiste, ui.lp(BREIT, HOCH));
        randlos(wurzel);
        setContentView(wurzel);
        if (b != null) { seite = b.getInt("seite"); detail = b.getString("detail"); kategorie = b.getString("kategorie"); wort = b.getString("wort", ""); }
        else ziel(getIntent());
        baueLeiste();
        zeige();
        Laden.neueApps();
        Laden.pruefen(() -> Auto.starte(false));
        if (b == null && !darfMelden() && !Laden.werte().getBoolean("gefragt", false)) {
            Laden.werte().edit().putBoolean("gefragt", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
    }

    @SuppressWarnings("deprecation")
    private void randlos(View wurzel) {
        int s = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (getResources().getBoolean(R.bool.hell)) s |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        wurzel.setSystemUiVisibility(s);
        wurzel.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(x.left, x.top, x.right, x.bottom);
            } else v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("seite", seite);
        b.putString("detail", detail);
        b.putString("kategorie", kategorie);
        b.putString("wort", wort);
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (ziel(i)) { baueLeiste(); zeige(); } }

    private boolean ziel(Intent i) {
        String z = i.getStringExtra("ziel");
        if (z == null || z.isEmpty()) return false;
        if (z.equals("updates")) { seite = UPDATES; detail = null; }
        else if (Laden.finde(z) != null) { seite = APPS; detail = z; }
        return true;
    }

    @Override protected void onResume() {
        super.onResume();
        sichtbar = this;
        Laden.dazu(this);
        Laden.abgleichen();
        frageJetzt();
        // Android lässt Apps oft tagelang im Hintergrund offen, deshalb auch beim Zurückkehren nachsehen
        if (!Laden.prueft && System.currentTimeMillis() - Laden.werte().getLong("geprueft", 0) > 30 * 60_000L) Laden.pruefen(() -> Auto.starte(false));
        if (nachErlaubnis != null || alleNachErlaubnis != null) {
            App a = nachErlaubnis;
            List<App> l = alleNachErlaubnis;
            nachErlaubnis = null;
            alleNachErlaubnis = null;
            if (getPackageManager().canRequestPackageInstalls()) Installierer.hole(a != null ? Collections.singletonList(a) : l);
        }
    }

    @Override protected void onPause() { if (sichtbar == this) sichtbar = null; Laden.weg(this); super.onPause(); }

    /** Beim Verlassen spielt der Store sein eigenes Update ein. Vorher würde es ihn vor den Augen des Nutzers schließen. */
    @Override protected void onStop() {
        super.onStop();
        if (isChangingConfigurations() || nachErlaubnis != null || alleNachErlaubnis != null) return;
        Laden.haupt.postDelayed(() -> { if (!offen() && Installierer.offen.get() == 0 && Laden.selbst.hatUpdate() && Auto.an() && Auto.still(Laden.selbst)) Installierer.hole(Laden.selbst); }, 1500);
    }

    static boolean offen() { return sichtbar != null; }

    /** Zeigt die Installationsfrage von Android, falls eine wartet und der Store sichtbar ist. */
    static boolean frageJetzt() {
        Intent i = Installierer.rueckfrage;
        MainActivity m = sichtbar;
        if (i == null) return true;
        if (m == null) return false;
        Installierer.rueckfrage = null;
        try { m.startActivity(i); } catch (ActivityNotFoundException | SecurityException e) { return false; }
        return true;
    }

    @Override public void geaendert(boolean nurFortschritt) {
        zaehle();
        String s = zustand();
        if (!s.equals(stand)) { stand = s; aktualisiere(); }
    }

    /** Alles, wovon das Aussehen der Seite abhängt, außer dem Fortschritt in den Knöpfen. */
    private String zustand() {
        StringBuilder s = new StringBuilder().append(Laden.fassung).append(Laden.prueft).append(Laden.offline);
        for (App a : Laden.alle()) s.append(a.id).append(a.aktuelle()).append(a.installiert).append(a.fehler).append(a.laeuft()).append(a.zahlen());
        return s.toString();
    }

    private void aktualisiere() {
        if (detail == null && seite == APPS) { fuelleListe(); return; }
        int y = rolle != null ? rolle.getScrollY() : 0;
        zeige();
        if (rolle != null) { ScrollView r = rolle; r.post(() -> r.scrollTo(0, y)); }
    }

    // ---------- Navigation ----------

    private void baueLeiste() {
        leiste.removeAllViews();
        String[] namen = {"Apps", "Updates", "Info"};
        int[] bilder = {R.drawable.i_apps, R.drawable.i_updates, R.drawable.i_info};
        for (int i = 0; i < 3; i++) {
            int nr = i, farbe = i == seite ? R.color.rot_text : R.color.leise;
            LinearLayout z = ui.spalte();
            z.setGravity(Gravity.CENTER);
            z.setMinimumHeight(ui.dp(64));
            FrameLayout f = new FrameLayout(this);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER);
            f.addView(ui.symbol(bilder[i], farbe), p);
            if (i == UPDATES) {
                zaehler = ui.text("", 11, 700, R.color.grund);
                zaehler.setTextColor(0xFFFFFFFF);
                zaehler.setGravity(Gravity.CENTER);
                zaehler.setBackground(ui.flaeche(ui.farbe(R.color.rot), 9));
                f.addView(zaehler, new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.END | Gravity.TOP));
            }
            z.addView(f, ui.lp(ui.dp(52), ui.dp(30)));
            z.addView(ui.text(namen[i], 12, i == seite ? 700 : 500, farbe), ui.eng());
            z.setBackground(ui.tippbar(null, 16));
            z.setSelected(i == seite);
            z.setContentDescription(namen[i]);
            z.setOnClickListener(v -> { if (seite == nr && detail == null) { if (rolle != null) rolle.smoothScrollTo(0, 0); return; } seite = nr; detail = null; listeBei = 0; baueLeiste(); zeige(); });
            leiste.addView(z, new LinearLayout.LayoutParams(0, HOCH, 1));
        }
        zaehle();
    }

    private void zaehle() {
        int n = Laden.updates().size();
        zaehler.setText(String.valueOf(n));
        zaehler.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
        ((View) zaehler.getParent().getParent()).setContentDescription(n > 0 ? "Updates, " + n + " verfügbar" : "Updates");
    }

    private ScrollView rolle;

    private LinearLayout neueSeite() {
        inhalt.removeAllViews();
        liste = null;
        rolle = new ScrollView(this);
        rolle.setClipToPadding(false);
        LinearLayout s = ui.spalte();
        // Auf Tablets bleibt der Inhalt in einer lesbaren Breite
        int rand = Math.max(ui.dp(20), (getResources().getDisplayMetrics().widthPixels - ui.dp(680)) / 2);
        s.setPadding(rand, ui.dp(16), rand, ui.dp(32));
        rolle.addView(s, new FrameLayout.LayoutParams(BREIT, HOCH));
        inhalt.addView(rolle, new FrameLayout.LayoutParams(BREIT, BREIT));
        return s;
    }

    private void zeige() {
        stand = zustand();
        App a = detail != null ? Laden.finde(detail) : null;
        if (a != null) zeigeApp(a);
        else if (seite == UPDATES) zeigeUpdates();
        else if (seite == INFO) zeigeInfo();
        else zeigeApps();
    }

    private void oeffne(App a) {
        InputMethodManager t = getSystemService(InputMethodManager.class);
        t.hideSoftInputFromWindow(inhalt.getWindowToken(), 0);
        if (detail == null && rolle != null) listeBei = rolle.getScrollY();
        detail = a.id;
        zeige();
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (detail != null) {
            detail = null;
            zeige();
            ScrollView r = rolle;
            int y = listeBei;
            r.post(() -> r.scrollTo(0, y));
        } else if (seite != APPS) { seite = APPS; baueLeiste(); zeige(); }
        else if (!wort.isEmpty() || kategorie != null) { wort = ""; kategorie = null; zeige(); }
        else super.onBackPressed();
    }

    // ---------- Seite Apps ----------

    private void zeigeApps() {
        LinearLayout s = neueSeite();
        LinearLayout kopf = ui.zeile();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.symbol);
        kopf.addView(logo, ui.lp(ui.dp(36), ui.dp(36)));
        TextView n = ui.text("HolDirApps", 24, 800, R.color.text);
        n.setLetterSpacing(-.03f);
        LinearLayout.LayoutParams p = ui.eng();
        p.leftMargin = ui.dp(10);
        kopf.addView(n, p);
        s.addView(kopf, ui.voll(0));

        LinearLayout feld = ui.zeile();
        feld.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 26));
        feld.setPadding(ui.dp(16), 0, ui.dp(8), 0);
        feld.addView(ui.symbol(R.drawable.i_suche, R.color.leise), ui.lp(ui.dp(22), ui.dp(22)));
        EditText e = new EditText(this);
        e.setBackground(null);
        e.setHint("App suchen, z. B. Radio");
        e.setHintTextColor(ui.farbe(R.color.leise));
        e.setTextColor(ui.farbe(R.color.text));
        e.setTextSize(16);
        e.setTypeface(Ui.schrift(this, 400));
        e.setSingleLine(true);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setMinHeight(ui.dp(52));
        e.setText(wort);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable t) { if (!wort.contentEquals(t)) { wort = t.toString(); fuelleListe(); } }
        });
        feld.addView(e, ui.rest());
        s.addView(feld, ui.voll(16));
        // Fokus nicht sofort ins Suchfeld, sonst springt die Tastatur auf
        s.setFocusableInTouchMode(true);

        liste = ui.spalte();
        s.addView(liste, ui.voll(0));
        fuelleListe();
    }

    private void fuelleListe() {
        if (liste == null) return;
        liste.removeAllViews();
        boolean sucht = !wort.trim().isEmpty();
        List<App> apps = Laden.apps;
        if (Laden.selbst.hatUpdate()) liste.addView(selbstUpdate(), ui.voll(16));
        if (!sucht && kategorie == null) {
            liste.addView(buehne(apps.get(apps.size() - 1)), ui.voll(16));
            LinearLayout platz = ui.spalte();
            liste.addView(platz, ui.voll(0));
            Werbung.hole(w -> {
                if (platz.getParent() == null || isDestroyed()) return;
                Werbung.fenster(this, this::netz);
                if (w != null) banner(platz, w);
            });
        }
        if (Laden.offline) liste.addView(hinweis("Keine Verbindung. Du siehst den zuletzt geladenen Stand."), ui.voll(16));

        if (!sucht) {
            Set<String> kat = new LinkedHashSet<>();
            for (App a : apps) kat.add(a.kategorie);
            HorizontalScrollView h = new HorizontalScrollView(this);
            h.setHorizontalScrollBarEnabled(false);
            LinearLayout z = ui.zeile();
            z.addView(marke("Alle", null));
            for (String k : kat) z.addView(marke(k, k));
            h.addView(z);
            LinearLayout.LayoutParams p = ui.voll(20);
            int rand = ((View) liste.getParent()).getPaddingLeft();
            p.leftMargin = p.rightMargin = -rand;
            h.setPadding(rand, 0, rand - ui.dp(8), 0);
            h.setClipToPadding(false);
            ((LinearLayout) liste.getParent()).setClipToPadding(false);
            ((LinearLayout) liste.getParent()).setClipChildren(false);
            liste.setClipChildren(false);
            liste.addView(h, p);
        }

        int n = 0;
        for (App a : apps) if (a.passt(kategorie, wort)) { liste.addView(zeile(a), ui.voll(n++ == 0 ? 12 : 0)); }
        if (n == 0) liste.addView(ui.text("Dazu gibt es noch keine App. Versuch es mit einem anderen Wort.", 16, 400, R.color.leise), ui.voll(28));

        if (!sucht && kategorie == null && !Laden.partner.isEmpty()) {
            TextView t = ui.text("Anzeige", 12, 600, R.color.leise);
            liste.addView(t, ui.voll(32));
            liste.addView(ui.titel("Empfohlene Apps von Partnern"), ui.voll(6));
            for (Laden.Partner p : Laden.partner) {
                LinearLayout z = zeile(p.symbol, p.name, p.von, null);
                z.setOnClickListener(v -> netz(p.url));
                liste.addView(z, ui.voll(0));
            }
        }
    }

    /** Auffälliger Hinweis ganz oben, wenn es eine neue Fassung des Stores gibt. */
    private View selbstUpdate() {
        App a = Laden.selbst;
        LinearLayout k = ui.spalte();
        k.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 20));
        k.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        k.addView(ui.text("Neue Version von HolDirApps", 18, 700, R.color.text), ui.voll(0));
        k.addView(ui.text("Du hast " + a.installiert + ", neu ist " + a.aktuelle() + ".", 14, 400, R.color.leise), ui.voll(4));
        if (a.fehler != null) k.addView(ui.text(a.fehler, 14, 500, R.color.rot_text), ui.voll(6));
        k.addView(new AppKnopf(this, a, true, this::tippe), ui.voll(14));
        return k;
    }

    /** Beschriftung und Platz erscheinen erst, wenn das Banner geladen ist. */
    private void banner(LinearLayout platz, Werbung w) {
        TextView marke = ui.text(w.marke, 12, 600, R.color.leise);
        marke.setVisibility(View.GONE);
        FrameLayout f = new FrameLayout(this);
        f.setContentDescription(w.titel);
        View b = w.ansicht(this, () -> netz(w.url), h -> {
            if (f.getChildCount() == 0) return;
            View v = f.getChildAt(0);
            v.getLayoutParams().height = Math.max(1, ui.dp(h));
            v.requestLayout();
            marke.setVisibility(h > 0 ? View.VISIBLE : View.GONE);
            if (h > 0) w.gesehen();
        }, () -> {});
        if (b == null) return;
        f.addView(b, new FrameLayout.LayoutParams(-1, 1));
        platz.addView(marke, ui.voll(16));
        platz.addView(f, ui.voll(6));
    }

    /** Großes Feld für die neueste App. */
    private View buehne(App a) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(ui.flaeche(ui.farbe(R.color.rot), 28));
        ui.runde(f, 28);
        if (!a.bilder.isEmpty()) {
            ImageView b = ui.bild(a.bilder.get(0).datei, 18);
            b.setScaleType(ImageView.ScaleType.FIT_XY);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ui.dp(124), ui.dp(268), Gravity.END | Gravity.TOP);
            p.topMargin = ui.dp(22);
            p.bottomMargin = -ui.dp(76); // das Bild läuft unten aus dem Feld
            p.rightMargin = ui.dp(18);
            f.addView(b, p);
        }
        LinearLayout t = ui.spalte();
        t.setPadding(ui.dp(22), ui.dp(24), ui.dp(156), ui.dp(22));
        TextView neu = ui.text("Neu im Store", 14, 600, R.color.gelb);
        t.addView(neu, ui.voll(0));
        TextView n = ui.text(a.name, 26, 800, R.color.grund);
        n.setTextColor(0xFFFFFFFF);
        n.setLetterSpacing(-.02f);
        n.setMaxLines(1);
        n.setAutoSizeTextTypeUniformWithConfiguration(16, 26, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        t.addView(n, ui.lp(BREIT, ui.dp(40)));
        TextView k = ui.text(a.kurz, 16, 400, R.color.grund);
        k.setTextColor(0xFFFFFFFF);
        t.addView(k, ui.voll(4));
        TextView w = ui.text("Ansehen", 15, 700, R.color.text);
        w.setTextColor(0xFF1C1413);
        w.setGravity(Gravity.CENTER);
        w.setBackground(ui.flaeche(0xFFFFFFFF, 22));
        w.setPadding(ui.dp(20), 0, ui.dp(20), 0);
        LinearLayout.LayoutParams p = ui.lp(HOCH, ui.dp(44));
        p.topMargin = ui.dp(20);
        t.addView(w, p);
        f.addView(t, new FrameLayout.LayoutParams(BREIT, HOCH));
        f.setMinimumHeight(ui.dp(212));
        f.setContentDescription("Neu im Store: " + a.name + ". " + a.kurz);
        f.setOnClickListener(v -> oeffne(a));
        return f;
    }

    private View marke(String name, String kat) {
        boolean an = kat == null ? kategorie == null : kat.equals(kategorie);
        TextView t = ui.text(name, 14, 600, an ? R.color.grund : R.color.text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(16), 0, ui.dp(16), 0);
        t.setBackground(ui.tippbar(ui.flaeche(ui.farbe(an ? R.color.text : R.color.flaeche), 22), 22));
        t.setSelected(an);
        t.setOnClickListener(v -> { kategorie = kat; fuelleListe(); });
        LinearLayout.LayoutParams p = ui.lp(HOCH, ui.dp(44));
        p.rightMargin = ui.dp(8);
        t.setLayoutParams(p);
        return t;
    }

    private LinearLayout zeile(App a) {
        LinearLayout z = zeile(a.symbol, a.name, a.kurz, a.zahlen() == null ? a.kategorie : a.kategorie + "\n" + a.zahlen());
        z.setOnClickListener(v -> oeffne(a));
        LinearLayout.LayoutParams p = ui.eng();
        p.leftMargin = ui.dp(12);
        z.addView(new AppKnopf(this, a, false, this::tippe), p);
        if (a.fehler != null) return mitFehler(z, a);
        return z;
    }

    private LinearLayout mitFehler(LinearLayout z, App a) {
        LinearLayout s = ui.spalte();
        s.addView(z, ui.voll(0));
        s.addView(ui.text(a.fehler, 14, 500, R.color.rot_text), ui.voll(0));
        s.setPadding(0, 0, 0, ui.dp(12));
        return s;
    }

    private LinearLayout zeile(String symbol, String name, String kurz, String drunter) {
        LinearLayout z = ui.zeile();
        z.setPadding(0, ui.dp(12), 0, ui.dp(12));
        z.setBackground(ui.tippbar(null, 16));
        ImageView b = new ImageView(this);
        ui.runde(b, 14);
        if (symbol != null) Bilder.zeige(b, symbol); else b.setImageResource(R.drawable.symbol);
        z.addView(b, ui.lp(ui.dp(60), ui.dp(60)));
        LinearLayout t = ui.spalte();
        t.addView(ui.text(name, 17, 700, R.color.text), ui.voll(0));
        t.addView(ui.text(kurz, 14, 400, R.color.leise), ui.voll(3));
        if (drunter != null) t.addView(ui.text(drunter, 13, 500, R.color.leise), ui.voll(3));
        LinearLayout.LayoutParams p = ui.rest();
        p.leftMargin = ui.dp(14);
        z.addView(t, p);
        return z;
    }

    private View hinweis(String s) {
        TextView t = ui.text(s, 14, 500, R.color.text);
        t.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 16));
        t.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        return t;
    }

    // ---------- Seite einer App ----------

    private void zeigeApp(App a) {
        LinearLayout s = neueSeite();
        s.setPadding(s.getPaddingLeft(), ui.dp(4), s.getPaddingRight(), s.getPaddingBottom());
        ImageView z = ui.symbol(R.drawable.i_zurueck, R.color.text);
        z.setScaleType(ImageView.ScaleType.CENTER);
        z.setBackground(ui.tippbar(null, 24));
        z.setContentDescription("Zurück");
        z.setOnClickListener(v -> onBackPressed());
        LinearLayout.LayoutParams p = ui.lp(ui.dp(48), ui.dp(48));
        p.leftMargin = -ui.dp(12);
        s.addView(z, p);

        LinearLayout kopf = ui.zeile();
        ImageView b = new ImageView(this);
        ui.runde(b, 20);
        Bilder.zeige(b, a.symbol);
        kopf.addView(b, ui.lp(ui.dp(88), ui.dp(88)));
        LinearLayout t = ui.spalte();
        TextView n = ui.text(a.name, 26, 800, R.color.text);
        n.setLetterSpacing(-.02f);
        t.addView(n, ui.voll(0));
        t.addView(ui.text("OneBerlinMedia", 15, 600, R.color.rot_text), ui.voll(4));
        t.addView(ui.text(a.kategorie + " · Kostenlos", 14, 400, R.color.leise), ui.voll(4));
        p = ui.rest();
        p.leftMargin = ui.dp(16);
        kopf.addView(t, p);
        s.addView(kopf, ui.voll(4));

        s.addView(new AppKnopf(this, a, true, this::tippe), ui.voll(20));
        if (a.fehler != null) s.addView(ui.text(a.fehler, 15, 500, R.color.rot_text), ui.voll(10));

        LinearLayout f = ui.zeile();
        fakt(f, a.aktuelle(), "Version");
        if (!a.groesse.isEmpty()) fakt(f, a.groesse, "Größe");
        fakt(f, "Android " + android(a.minSdk) + "+", "Erfordert");
        if (a.installiert != null) fakt(f, a.installiert, "Installiert");
        s.addView(f, ui.voll(20));
        if (a.downloads >= 0) s.addView(zahlen(a), ui.voll(14));

        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout r = ui.zeile();
        for (App.Bild x : a.bilder) {
            ImageView v = ui.bild(x.datei, 16);
            v.setContentDescription(x.text);
            p = ui.lp(ui.dp(166), ui.dp(360));
            p.rightMargin = ui.dp(12);
            r.addView(v, p);
        }
        h.addView(r);
        int rand = s.getPaddingLeft();
        p = ui.voll(24);
        p.leftMargin = p.rightMargin = -rand;
        h.setPadding(rand, 0, rand - ui.dp(12), 0);
        h.setClipToPadding(false);
        s.setClipToPadding(false);
        s.addView(h, p);

        for (App.Abschnitt x : a.abschnitte) {
            s.addView(ui.titel(x.titel), ui.voll(28));
            if (x.link == null) s.addView(ui.text(x.text, 16, 400, R.color.text), ui.voll(8));
            else s.addView(verweis(x.text, x.link), ui.voll(0));
        }

        bewertungsteil(s, a);

        if (a.installiert != null) {
            TextView d = ui.text("Deinstallieren", 16, 600, R.color.rot_text);
            d.setMinHeight(ui.dp(48));
            d.setGravity(Gravity.CENTER_VERTICAL);
            d.setBackground(ui.tippbar(null, 12));
            d.setOnClickListener(v -> starte(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.paket))));
            s.addView(d, ui.voll(16));
        }
    }

    private View zahlen(App a) {
        LinearLayout f = ui.zeile();
        fakt(f, a.bewertungen == 0 ? "Neu" : a.sterneText() + " ★", a.bewertungen == 0 ? "Noch keine Bewertung" : a.bewertungen == 1 ? "1 Bewertung" : a.bewertungen + " Bewertungen");
        fakt(f, String.format(java.util.Locale.GERMAN, "%,d", a.downloads), a.downloads == 1 ? "Download" : "Downloads");
        return f;
    }

    /** Sterne antippen, wenn man mag etwas dazu schreiben, absenden. */
    private void bewerte(App a, LinearLayout w) {
        LinearLayout k = ui.spalte();
        k.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        int[] wahl = {0};
        TextView[] st = new TextView[5];
        LinearLayout z = ui.zeile();
        for (int i = 0; i < 5; i++) {
            int nr = i + 1;
            st[i] = ui.text("★", 34, 400, R.color.linie);
            st[i].setTypeface(null);
            st[i].setGravity(Gravity.CENTER);
            st[i].setContentDescription(nr + (nr == 1 ? " Stern" : " Sterne"));
            st[i].setOnClickListener(v -> { wahl[0] = nr; for (int j = 0; j < 5; j++) { st[j].setTextColor(ui.farbe(j < nr ? R.color.gelb : R.color.linie)); st[j].setSelected(j == nr - 1); } });
            z.addView(st[i], new LinearLayout.LayoutParams(0, ui.dp(52), 1));
        }
        k.addView(z, ui.voll(0));
        EditText name = eingabe("Dein Name (optional)", 40, false), text = eingabe("Deine Bewertung (optional, keine Links)", 1200, true);
        k.addView(name, ui.voll(8));
        k.addView(text, ui.voll(4));
        TextView m = ui.text("Name und Text sind für alle sichtbar.", 14, 400, R.color.leise);
        k.addView(m, ui.voll(8));
        ScrollView r = new ScrollView(this);
        r.addView(k);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(a.name + " bewerten").setView(r).setPositiveButton("Absenden", null).setNegativeButton("Abbrechen", null).create();
        d.show();
        View ab = d.getButton(AlertDialog.BUTTON_POSITIVE);
        ab.setOnClickListener(v -> {
            if (wahl[0] == 0) { m.setText("Bitte zuerst Sterne antippen."); m.setTextColor(ui.farbe(R.color.rot_text)); return; }
            ab.setEnabled(false);
            JSONObject o = new JSONObject();
            try { o.put("app", a.bewertung).put("stars", wahl[0]).put("name", name.getText().toString().trim()).put("body", text.getText().toString().trim()).put("website", ""); }
            catch (org.json.JSONException e) { return; }
            Laden.netz.execute(() -> {
                String fehler = null;
                try { Netz.sende(Laden.BEWERTUNG + "review", o.toString()); }
                catch (java.io.IOException e) { fehler = e.getMessage() == null || !e.getMessage().endsWith(".") ? "Das hat nicht geklappt. Versuch es später noch einmal." : e.getMessage(); }
                String f = fehler;
                Laden.haupt.post(() -> {
                    if (isDestroyed()) return;
                    if (f != null) { m.setText(f); m.setTextColor(ui.farbe(R.color.rot_text)); ab.setEnabled(true); return; }
                    d.dismiss();
                    android.widget.Toast.makeText(this, "Danke für deine Bewertung!", android.widget.Toast.LENGTH_LONG).show();
                    bewertungen(a, w);
                });
            });
        });
    }

    private EditText eingabe(String hinweis, int laenge, boolean mehrzeilig) {
        EditText e = new EditText(this);
        e.setHint(hinweis);
        e.setTextSize(16);
        e.setTextColor(ui.farbe(R.color.text));
        e.setHintTextColor(ui.farbe(R.color.leise));
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(laenge)});
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (mehrzeilig ? android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (mehrzeilig) e.setMaxLines(5);
        return e;
    }

    private void fakt(LinearLayout f, String wert, String name) {
        LinearLayout x = ui.spalte();
        x.addView(ui.text(wert, 16, 700, R.color.text), ui.voll(0));
        x.addView(ui.text(name, 13, 400, R.color.leise), ui.voll(3));
        f.addView(x, ui.rest());
    }

    private static String android(int sdk) { return sdk <= 25 ? "7" : sdk <= 27 ? "8" : sdk == 28 ? "9" : sdk <= 30 ? String.valueOf(sdk - 19) : sdk <= 32 ? "12" : String.valueOf(sdk - 20); }

    private TextView verweis(String s, String url) {
        TextView t = ui.text(s, 16, 600, R.color.rot_text);
        t.setMinHeight(ui.dp(48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackground(ui.tippbar(null, 12));
        t.setOnClickListener(v -> netz(url));
        return t;
    }

    private void bewertungsteil(LinearLayout s, App a) {
        s.addView(ui.titel("Bewertungen"), ui.voll(28));
        LinearLayout w = ui.spalte();
        w.addView(ui.text("Werden geladen …", 16, 400, R.color.leise), ui.voll(8));
        s.addView(w, ui.voll(0));
        bewertungen(a, w);
        TextView b = ui.text(a.name + " bewerten", 16, 600, R.color.rot_text);
        b.setMinHeight(ui.dp(48));
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(ui.tippbar(null, 12));
        b.setOnClickListener(v -> bewerte(a, w));
        s.addView(b, ui.voll(0));
    }

    private void bewertungen(App a, LinearLayout w) {
        Laden.netz.execute(() -> {
            JSONObject o = null;
            try { o = new JSONObject(Netz.text(Laden.BEWERTUNG + "reviews?app=" + Uri.encode(a.bewertung))); }
            catch (java.io.IOException | org.json.JSONException e) { /* Hinweis unten */ }
            JSONObject d = o;
            Laden.haupt.post(() -> {
                w.removeAllViews();
                if (d == null) { w.addView(ui.text("Bewertungen sind gerade nicht verfügbar.", 16, 400, R.color.leise), ui.voll(8)); return; }
                int n = d.optInt("count");
                if (n == 0) { w.addView(ui.text("Noch keine Bewertungen. Schreib die erste.", 16, 400, R.color.leise), ui.voll(8)); return; }
                w.addView(sterne(d.optDouble("avg"), 22), ui.voll(8));
                w.addView(ui.text(String.valueOf(d.optDouble("avg")).replace('.', ',') + " von 5 · " + n + (n == 1 ? " Bewertung" : " Bewertungen"), 15, 500, R.color.leise), ui.voll(4));
                JSONArray l = d.optJSONArray("reviews");
                for (int i = 0; l != null && i < Math.min(l.length(), 10); i++) {
                    JSONObject x = l.optJSONObject(i);
                    w.addView(ui.text(x.optString("name") + " · " + x.optString("date"), 15, 600, R.color.text), ui.voll(18));
                    w.addView(sterne(x.optInt("stars"), 15), ui.voll(4));
                    if (!x.optString("body").isEmpty()) w.addView(ui.text(x.optString("body"), 15, 400, R.color.text), ui.voll(4));
                }
            });
        });
    }

    private TextView sterne(double wert, float sp) {
        int voll = (int) Math.round(wert);
        android.text.SpannableString s = new android.text.SpannableString("★★★★★");
        s.setSpan(new android.text.style.ForegroundColorSpan(ui.farbe(R.color.gelb)), 0, voll, 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(ui.farbe(R.color.linie)), voll, 5, 0);
        TextView t = ui.text(s, sp, 400, R.color.text);
        t.setTypeface(null);
        t.setContentDescription(voll + " von 5 Sternen");
        return t;
    }

    // ---------- Seite Updates ----------

    private void zeigeUpdates() {
        LinearLayout s = neueSeite();
        TextView t = ui.text("Updates", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        long g = Laden.werte().getLong("geprueft", 0);
        String wann = Laden.prueft ? "Suche nach Updates …" : Laden.offline ? "Keine Verbindung" : g == 0 ? "Noch nicht geprüft"
                : "Zuletzt geprüft: " + new java.text.SimpleDateFormat("d. MMMM, HH:mm 'Uhr'", java.util.Locale.GERMAN).format(new java.util.Date(g));
        s.addView(ui.text(wann, 14, 400, R.color.leise), ui.voll(6));

        List<App> u = Laden.updates();
        if (u.isEmpty()) {
            s.addView(hinweis("Alle deine Apps sind aktuell."), ui.voll(20));
        } else {
            if (u.size() > 1) {
                TextView alle = knopf("Alle aktualisieren");
                alle.setOnClickListener(v -> erlaubt(null, u));
                s.addView(alle, ui.voll(20));
            }
            for (App a : u) {
                LinearLayout z = zeile(a.symbol, a.name, a.installiert + " → " + a.aktuelle(), null);
                if (a != Laden.selbst) z.setOnClickListener(v -> oeffne(a));
                LinearLayout.LayoutParams p = ui.eng();
                p.leftMargin = ui.dp(12);
                z.addView(new AppKnopf(this, a, false, this::tippe), p);
                s.addView(a.fehler != null ? mitFehler(z, a) : z, ui.voll(8));
            }
        }
        if (!Laden.selbst.hatUpdate()) s.addView(zeile(null, Laden.selbst.name, "Version " + Laden.selbst.installiert + (Laden.offline ? "" : " · Aktuell"), null), ui.voll(8));
        TextView neu = ui.text("Nach Updates suchen", 16, 600, R.color.rot_text);
        neu.setMinHeight(ui.dp(48));
        neu.setGravity(Gravity.CENTER_VERTICAL);
        neu.setBackground(ui.tippbar(null, 12));
        neu.setEnabled(!Laden.prueft);
        neu.setAlpha(Laden.prueft ? .5f : 1);
        neu.setOnClickListener(v -> Laden.pruefen(null));
        s.addView(neu, ui.voll(8));

        LinearLayout sch = ui.spalte();
        sch.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 20));
        sch.setPadding(ui.dp(16), ui.dp(6), ui.dp(12), ui.dp(6));
        sch.addView(schalter("Automatisch aktualisieren", Build.VERSION.SDK_INT >= 31
                        ? "HolDirApps und alle Apps, die du hier geholt hast. Große Downloads nur im WLAN."
                        : "Sucht von selbst nach Updates. Dein Android fragt vor jeder Installation nach.",
                Auto.an(), an -> { Laden.werte().edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); if (an) Auto.starte(false); }));
        sch.addView(schalter("Bescheid geben", "Bei neuen Apps und Updates, die du bestätigen musst.",
                Laden.werte().getBoolean("melden", true) && darfMelden(), this::melden));
        s.addView(sch, ui.voll(16));

        boolean kopf = false;
        for (App a : Laden.apps) if (a.installiert != null && !a.hatUpdate()) {
            if (!kopf) { s.addView(ui.titel("Installiert"), ui.voll(32)); kopf = true; }
            LinearLayout z = zeile(a.symbol, a.name, "Version " + a.installiert, null);
            z.setOnClickListener(v -> oeffne(a));
            LinearLayout.LayoutParams p = ui.eng();
            p.leftMargin = ui.dp(12);
            z.addView(new AppKnopf(this, a, false, this::tippe), p);
            s.addView(z, ui.voll(4));
        }
    }

    private View schalter(String titel, String text, boolean an, java.util.function.Consumer<Boolean> tun) {
        LinearLayout z = ui.zeile();
        z.setPadding(0, ui.dp(10), 0, ui.dp(10));
        LinearLayout x = ui.spalte();
        x.addView(ui.text(titel, 16, 700, R.color.text), ui.voll(0));
        x.addView(ui.text(text, 14, 400, R.color.leise), ui.voll(3));
        z.addView(x, ui.rest());
        Switch w = new Switch(this);
        w.setChecked(an);
        w.setContentDescription(titel);
        w.setMinHeight(ui.dp(48));
        w.setMinWidth(ui.dp(56));
        w.setOnCheckedChangeListener((v, neu) -> tun.accept(neu));
        z.addView(w, ui.eng());
        return z;
    }

    private TextView knopf(String s) {
        TextView t = ui.text(s, 17, 700, R.color.grund);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(ui.dp(52));
        t.setBackground(ui.tippbar(ui.flaeche(ui.farbe(R.color.rot), 26), 26));
        return t;
    }

    private boolean darfMelden() { return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED; }

    private void melden(boolean an) {
        if (an && !darfMelden()) { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1); return; }
        Laden.werte().edit().putBoolean("melden", an).apply();
        PruefDienst.plane(this);
    }

    @Override public void onRequestPermissionsResult(int nr, String[] p, int[] r) {
        if (nr == 2) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) melden(true);
        else new AlertDialog.Builder(this).setTitle("Benachrichtigungen sind aus").setMessage("Erlaube sie in den Einstellungen, dann meldet dir HolDirApps neue Apps und Updates.")
                .setPositiveButton("Einstellungen", (d, w) -> starte(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
                .setNegativeButton("Nicht jetzt", null).show();
        if (seite == UPDATES && detail == null) zeige();
    }

    // ---------- Seite Info ----------

    private void zeigeInfo() {
        LinearLayout s = neueSeite();
        TextView t = ui.text("Info", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        s.addView(ui.titel("Über HolDirApps"), ui.voll(24));
        s.addView(ui.text("HolDirApps ist der App Store von OneBerlinMedia aus Berlin. Hier findest du unsere eigenen Android-Apps. Sie sind kostenlos.", 16, 400, R.color.text), ui.voll(8));
        if (Laden.selbst.downloads >= 0) s.addView(zahlen(Laden.selbst), ui.voll(16));
        bewertungsteil(s, Laden.selbst);
        s.addView(ui.titel("Sicherheit"), ui.voll(28));
        s.addView(ui.text("Vor jeder Installation prüft HolDirApps, ob die Datei wirklich von OneBerlinMedia stammt und unverändert ist. Stimmt etwas nicht, wird sie nicht installiert.", 16, 400, R.color.text), ui.voll(8));
        s.addView(ui.titel("Datenschutz"), ui.voll(28));
        s.addView(ui.text("Es gibt kein Konto, und die App erstellt keine Statistik über dich. Welche Apps du installiert hast, bleibt auf deinem Handy. Holst du eine App, zählt oneberlinmedia.de einen Download dazu, ohne deinen Namen und ohne deine IP-Adresse zu speichern. Schreibst du eine Bewertung, sind Sterne, Name und Text für alle sichtbar.\n\nDie App-Liste, Bilder, Updates und Downloads kommen von GitHub, die Bewertungen von oneberlinmedia.de. Beide bekommen dabei technisch bedingt deine IP-Adresse. Auf der Startseite steht ein Werbebanner für unsere eigenen Angebote, für Firmen, die direkt bei uns gebucht haben, oder mit Empfehlungslinks zu anderen Anbietern. Dafür können wir eine Vergütung oder einen Vorteil erhalten. Auch das kommt von oneberlinmedia.de, ohne Werbenetzwerk. Wir zählen nur, wie oft es gezeigt und angetippt wird. Tippst du auf eine Partner-App, öffnet sich unsere Webseite im Browser.", 16, 400, R.color.text), ui.voll(8));
        s.addView(verweis("Datenschutzerklärung", Laden.SEITE + "/datenschutzerklaerung/"), ui.voll(16));
        s.addView(verweis("Impressum", Laden.SEITE + "/impressum/"), ui.voll(0));
        s.addView(verweis("Kontakt", Laden.SEITE + "/kontakt/"), ui.voll(0));
        s.addView(verweis("HolDirApps im Web", Laden.SEITE + "/app-store/"), ui.voll(0));
        s.addView(ui.text("Version " + BuildConfig.VERSION_NAME + "\nSchrift: Onest, SIL Open Font License 1.1", 14, 400, R.color.leise), ui.voll(20));
    }

    // ---------- Aktionen ----------

    private void tippe(App a) {
        if (a.laeuft() || Build.VERSION.SDK_INT < a.minSdk) return;
        if (a.installiert != null && !a.hatUpdate()) {
            Intent i = getPackageManager().getLaunchIntentForPackage(a.paket);
            if (i != null) starte(i);
            return;
        }
        erlaubt(a, null);
    }

    /** Beim ersten Mal muss der Nutzer dem Store das Installieren erlauben. */
    private void erlaubt(App a, List<App> l) {
        if (getPackageManager().canRequestPackageInstalls()) { Installierer.hole(a != null ? Collections.singletonList(a) : l); return; }
        new AlertDialog.Builder(this).setTitle("Einmal erlauben")
                .setMessage("Damit HolDirApps Apps installieren kann, schaltest du auf der nächsten Seite den Schalter ein und gehst dann zurück. Das ist nur einmal nötig.")
                .setPositiveButton("Weiter", (d, w) -> {
                    nachErlaubnis = a;
                    alleNachErlaubnis = l;
                    starte(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                })
                .setNegativeButton("Abbrechen", null).show();
    }

    private void netz(String url) { starte(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }

    private void starte(Intent i) {
        try { startActivity(i); }
        catch (ActivityNotFoundException | SecurityException e) { android.widget.Toast.makeText(this, "Das lässt sich hier nicht öffnen.", android.widget.Toast.LENGTH_LONG).show(); }
    }
}
