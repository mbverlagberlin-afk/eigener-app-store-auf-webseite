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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity implements Laden.Horcher {
    private static MainActivity sichtbar;
    private static final int APPS = 0, MEINE = 1, UPDATES = 2, INFO = 3;
    private static final int BREIT = ViewGroup.LayoutParams.MATCH_PARENT, HOCH = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Ui ui;
    private FrameLayout inhalt;
    private LinearLayout leiste, liste, reiterzeile;
    private TextView zaehler;
    private int seite = APPS;
    /** Steht statt einer App in detail: die Seite „App bestellen“. */
    private static final String BESTELLEN = "bestellen";
    /** Ebenso die Seite „App-Test“. */
    private static final String APPTEST = "app-test";
    private String detail, kategorie, wort = "";
    private int reiter;
    private int listeBei;
    private App nachErlaubnis;
    private List<App> alleNachErlaubnis;
    private String stand = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        LinearLayout wurzel = ui.spalte();
        wurzel.setBackgroundColor(ui.farbe(R.color.schwarz));
        inhalt = new FrameLayout(this);
        inhalt.setBackgroundColor(ui.farbe(R.color.grund));
        wurzel.addView(inhalt, new LinearLayout.LayoutParams(BREIT, 0, 1));
        View strich = new View(this);
        strich.setBackgroundColor(ui.farbe(R.color.linie));
        wurzel.addView(strich, ui.lp(BREIT, 1));
        leiste = ui.zeile();
        leiste.setBackgroundColor(ui.farbe(R.color.grund));
        wurzel.addView(leiste, ui.lp(BREIT, HOCH));
        randlos(wurzel);
        setContentView(wurzel);
        if (b != null) { seite = b.getInt("seite"); detail = b.getString("detail"); kategorie = b.getString("kategorie"); reiter = b.getInt("reiter"); if (b.getStringArray("entwurf") != null && b.getStringArray("entwurf").length == entwurf.length) entwurf = b.getStringArray("entwurf"); wort = b.getString("wort", ""); }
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
        if (getResources().getBoolean(R.bool.hell)) s |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; // oben weiße Zeichen auf dem schwarzen Kopf
        wurzel.setSystemUiVisibility(s);
        wurzel.setOnApplyWindowInsetsListener((v, i) -> {
            int unten, tastatur = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                unten = x.bottom;
                tastatur = i.getInsets(WindowInsets.Type.ime()).bottom;
                v.setPadding(x.left, x.top, x.right, 0);
            } else {
                unten = i.getSystemWindowInsetBottom();
                if (unten > ui.dp(120)) { tastatur = unten; unten = 0; } // so hoch ist nur die Tastatur
                v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), 0);
            }
            boolean tippt = tastatur > unten;
            leiste.setVisibility(tippt ? View.GONE : View.VISIBLE);
            leiste.setPadding(0, 0, 0, unten);
            if (tippt) v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), tastatur);
            return i;
        });
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("seite", seite);
        b.putString("detail", detail);
        b.putString("kategorie", kategorie);
        b.putString("wort", wort);
        b.putInt("reiter", reiter);
        b.putStringArray("entwurf", entwurf);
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
        StringBuilder s = new StringBuilder().append(Laden.fassung).append(Laden.prueft).append(Laden.offline).append(Laden.alterStoreDa());
        for (App a : Laden.alle()) s.append(a.id).append(a.aktuelle()).append(a.installiert).append(a.fehler).append(a.laeuft()).append(a.zahlen());
        return s.toString();
    }

    private void aktualisiere() {
        if (detail == null && seite == APPS) { fuelleListe(); return; }
        if (BESTELLEN.equals(detail) || APPTEST.equals(detail)) return; // nicht beim Tippen neu aufbauen
        int y = rolle != null ? rolle.getScrollY() : 0;
        zeige();
        if (rolle != null) { ScrollView r = rolle; r.post(() -> r.scrollTo(0, y)); }
    }

    // ---------- Navigation ----------

    private void baueLeiste() {
        leiste.removeAllViews();
        String[] namen = {"Apps", "Meine Apps", "Updates", "Info"};
        int[] bilder = {R.drawable.i_apps, R.drawable.i_meine, R.drawable.i_updates, R.drawable.i_info};
        for (int i = 0; i < 4; i++) {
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
            if (i == seite) f.setBackground(ui.flaeche(0x22CC0204, 16));
            z.addView(f, ui.lp(ui.dp(56), ui.dp(30)));
            z.addView(ui.text(namen[i], 12, i == seite ? 700 : 500, farbe), ui.eng());
            z.setBackground(ui.tippbar(null, 16));
            z.setSelected(i == seite);
            z.setContentDescription(namen[i]);
            z.setOnClickListener(v -> { if (seite == nr && detail == null) { if (rolle != null) rolle.smoothScrollTo(0, 0); return; } seite = nr; detail = null; listeBei = 0; if (nr == APPS) { reiter = 0; kategorie = null; wort = ""; } baueLeiste(); zeige(); });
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
    private LinearLayout kopf;

    private LinearLayout neueSeite() {
        inhalt.removeAllViews();
        liste = null;
        reiterzeile = null;
        LinearLayout ganz = ui.spalte();
        kopf = ui.zeile();
        kopf.setBackgroundColor(ui.farbe(R.color.schwarz));
        kopf.setPadding(seitenrand(), ui.dp(8), seitenrand(), ui.dp(10));
        kopf.setMinimumHeight(ui.dp(66));
        ganz.addView(kopf, ui.lp(BREIT, HOCH));
        rolle = new ScrollView(this);
        rolle.setClipToPadding(false);
        LinearLayout s = ui.spalte();
        // Auf Tablets bleibt der Inhalt in einer lesbaren Breite
        int rand = seitenrand();
        s.setPadding(rand, ui.dp(16), rand, ui.dp(32));
        rolle.addView(s, new FrameLayout.LayoutParams(BREIT, HOCH));
        ganz.addView(rolle, new LinearLayout.LayoutParams(BREIT, 0, 1));
        inhalt.addView(ganz, new FrameLayout.LayoutParams(BREIT, BREIT));
        return s;
    }

    private int seitenrand() { return Math.max(ui.dp(16), (getResources().getDisplayMetrics().widthPixels - ui.dp(680)) / 2); }

    private ImageView symbol(int dp) {
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.symbol);
        return v;
    }

    /** Logo und Name im schwarzen Kopf. */
    private void markenkopf() {
        kopf.addView(symbol(44), ui.lp(ui.dp(44), ui.dp(44)));
        TextView n = ui.text("OneBerlinApps", 21, 800, R.color.grund);
        n.setTextColor(0xFFFFFFFF);
        n.setLetterSpacing(-.02f);
        LinearLayout.LayoutParams p = ui.eng();
        p.leftMargin = ui.dp(12);
        kopf.addView(n, p);
    }

    private void zeige() {
        stand = zustand();
        App a = detail != null ? Laden.finde(detail) : null;
        if (a != null) zeigeApp(a);
        else if (BESTELLEN.equals(detail)) zeigeBestellen();
        else if (APPTEST.equals(detail)) zeigeAppTest();
        else if (seite == UPDATES) zeigeUpdates();
        else if (seite == MEINE) zeigeMeine();
        else if (seite == INFO) zeigeInfo();
        else zeigeApps();
    }

    private void oeffne(App a) {
        tastaturZu();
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
        else if (!wort.isEmpty() || kategorie != null || reiter != 0) { if (wort.isEmpty() && kategorie == null) reiter = 0; wort = ""; kategorie = null; zeige(); }
        else super.onBackPressed();
    }

    // ---------- Seite Apps ----------

    private static final String[] REITER = {"Für dich", "Bestenliste", "Kategorien", "Neu"};
    /** Reihen der Startseite: Titel und die Kategorien aus dem Katalog. Neue Kategorien landen unter „Noch mehr Apps“. */
    private static final String[][] REIHEN = {{"Geld und Haushalt", "Finanzen", "Werkzeuge"}, {"Hören, lesen, schauen", "Musik & Audio", "Nachrichten", "Bücher & Medien"}, {"Einkaufen und sparen", "Einkaufen"}};
    private static final String REST = "Noch mehr Apps";

    /** kat ist eine Kategorie aus dem Katalog oder der Titel einer Reihe. */
    private static List<App> aus(String kat) {
        List<App> l = new ArrayList<>();
        for (App a : Laden.apps) {
            String reihe = REST;
            for (String[] r : REIHEN) for (int i = 1; i < r.length; i++) if (r[i].equals(a.kategorie)) reihe = r[0];
            if (kat.equals(a.kategorie) || kat.equals(reihe)) l.add(a);
        }
        return l;
    }

    private static List<App> bestenliste() {
        List<App> l = new ArrayList<>(Laden.apps);
        l.sort((a, b) -> b.downloads - a.downloads); // bei gleicher Zahl bleibt die Reihenfolge des Katalogs
        return l;
    }

    private static String klein(App a) {
        String s = a.downloads > 0 ? String.format(java.util.Locale.GERMAN, "%,d", a.downloads) + (a.downloads == 1 ? " Download" : " Downloads") : "Neu";
        if (a.bewertungen > 0) s = a.sterneText() + " ★ · " + s;
        return a.groesse.isEmpty() ? s : s + " · " + a.groesse;
    }

    private void zeigeApps() {
        LinearLayout s = neueSeite();
        kopf.addView(symbol(44), ui.lp(ui.dp(44), ui.dp(44)));
        LinearLayout feld = ui.zeile();
        feld.setBackground(ui.flaeche(0xFFFFFFFF, 24));
        feld.setPadding(ui.dp(14), 0, ui.dp(8), 0);
        ImageView lupe = ui.symbol(R.drawable.i_suche, R.color.rot);
        feld.addView(lupe, ui.lp(ui.dp(22), ui.dp(22)));
        EditText e = new EditText(this);
        e.setBackground(null);
        e.setHint("Apps suchen");
        e.setHintTextColor(0xFF5A5A5A);
        e.setTextColor(0xFF1A1A1A);
        e.setTextSize(16);
        e.setTypeface(Ui.schrift(this, 400));
        e.setSingleLine(true);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setMinHeight(ui.dp(48));
        e.setText(wort);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable t) { if (!wort.contentEquals(t)) { wort = t.toString(); fuelleListe(); rolle.scrollTo(0, 0); } }
        });
        feld.addView(e, ui.rest());
        LinearLayout.LayoutParams p = ui.rest();
        p.leftMargin = ui.dp(12);
        kopf.addView(feld, p);
        // Fokus nicht sofort ins Suchfeld, sonst springt die Tastatur auf
        kopf.setFocusableInTouchMode(true);

        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.setFillViewport(true);
        h.setBackgroundColor(ui.farbe(R.color.rot));
        reiterzeile = ui.zeile();
        h.addView(reiterzeile);
        ((LinearLayout) kopf.getParent()).addView(h, 1, ui.lp(BREIT, HOCH));

        s.setPadding(s.getPaddingLeft(), 0, s.getPaddingRight(), s.getPaddingBottom());
        s.setClipToPadding(false);
        s.setClipChildren(false);
        liste = ui.spalte();
        liste.setClipChildren(false);
        s.addView(liste, ui.voll(0));
        fuelleListe();
    }

    private void baueReiter() {
        reiterzeile.removeAllViews();
        for (int i = 0; i < REITER.length; i++) {
            int nr = i;
            boolean an = i == reiter && wort.trim().isEmpty();
            TextView t = ui.text(REITER[i], 15, 700, R.color.grund);
            t.setTextColor(an ? 0xFFCC0204 : 0xFFFFFFFF);
            t.setBackground(an ? ui.flaeche(0xFFFFFFFF, 0) : ui.tippbar(null, 0));
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(ui.dp(48));
            t.setPadding(ui.dp(15), 0, ui.dp(15), 0);
            t.setSelected(an);
            t.setOnClickListener(v -> { reiter = nr; kategorie = null; wort = ""; tastaturZu(); zeige(); });
            reiterzeile.addView(t, new LinearLayout.LayoutParams(HOCH, HOCH, 1));
        }
    }

    private void tastaturZu() { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(inhalt.getWindowToken(), 0); }

    private void fuelleListe() {
        if (liste == null) return;
        // Beim Auffrischen bleiben die seitlich gewischten Reihen, wo sie sind
        java.util.Map<Object, Integer> stellen = new java.util.HashMap<>();
        for (int i = 0; i < liste.getChildCount(); i++) { View v = liste.getChildAt(i); if (v instanceof HorizontalScrollView) stellen.put(v.getTag(), v.getScrollX()); }
        liste.removeAllViews();
        baueReiter();
        if (Laden.selbst.hatUpdate()) liste.addView(selbstUpdate(), ui.voll(16));
        if (Laden.offline) liste.addView(hinweis("Keine Verbindung. Du siehst den zuletzt geladenen Stand."), ui.voll(16));
        if (!wort.trim().isEmpty()) {
            int n = 0;
            for (App a : Laden.apps) if (a.passt(null, wort)) liste.addView(zeile(a), ui.voll(n++ == 0 ? 10 : 0));
            if (n == 0) liste.addView(ui.text("Dazu gibt es noch keine App. Versuch es mit einem anderen Wort.", 16, 400, R.color.leise), ui.voll(28));
        } else if (kategorie != null) {
            liste.addView(titelzeile(kategorie, null), ui.voll(14));
            for (App a : aus(kategorie)) liste.addView(zeile(a), ui.voll(0));
        } else if (reiter == 1) {
            int nr = 1;
            for (App a : bestenliste()) liste.addView(mitNummer(zeile(a), nr++), ui.voll(nr == 2 ? 10 : 0));
        } else if (reiter == 2) kategorien();
        else if (reiter == 3) {
            List<App> l = new ArrayList<>(Laden.apps);
            Collections.reverse(l); // neue Apps stehen im Katalog hinten
            for (App a : l) liste.addView(zeile(a), ui.voll(a == l.get(0) ? 10 : 0));
        } else fuerDich();
        liste.post(() -> {
            for (int i = 0; liste != null && i < liste.getChildCount(); i++) { View v = liste.getChildAt(i); Integer x = stellen.get(v.getTag()); if (v instanceof HorizontalScrollView && x != null) v.scrollTo(x, 0); }
        });
    }

    private void fuerDich() {
        if (Laden.alterStoreDa()) liste.addView(alterStore(), ui.voll(16));
        List<View> gross = new ArrayList<>();
        for (App a : Laden.apps) if (a.bilder.size() > 1 && gross.size() < 6) gross.add(grosseKarte(a));
        reihe("gross", gross, 16);

        List<App> neu = new ArrayList<>(), rest = new ArrayList<>();
        for (App a : Laden.apps) (a.installiert == null ? neu : rest).add(a);
        neu.addAll(rest);
        liste.addView(titelzeile("Für dich empfohlen", () -> { reiter = 3; }), ui.voll(18));
        reihe("empfohlen", spalten(neu.subList(0, Math.min(9, neu.size()))), 0);

        LinearLayout platz = ui.spalte();
        for (int i = 0; i <= REIHEN.length; i++) {
            String name = i < REIHEN.length ? REIHEN[i][0] : REST;
            List<App> l = aus(name);
            if (l.isEmpty()) continue;
            liste.addView(titelzeile(name, () -> kategorie = name), ui.voll(18));
            List<View> k = new ArrayList<>();
            for (App a : l) k.add(i == 1 ? bilderkarte(a) : karte(a));
            reihe(name, k, 0);
            if (i == 0) liste.addView(platz, ui.voll(0));
            if (i == 1) {
                List<App> b = bestenliste();
                liste.addView(titelzeile("Bestenliste", () -> reiter = 1), ui.voll(18));
                reihe("beste", spalten(b.subList(0, Math.min(9, b.size()))), 0);
                liste.addView(bestellkarte(), ui.voll(24));
                liste.addView(testkarte(), ui.voll(16));
            }
        }
        Werbung.hole(w -> {
            if (platz.getParent() == null || isDestroyed()) return;
            Werbung.fenster(this, this::netz);
            if (w != null) banner(platz, w);
        });
        if (!Laden.partner.isEmpty()) {
            liste.addView(ui.text("Anzeige", 12, 600, R.color.leise), ui.voll(28));
            liste.addView(ui.titel("Empfohlene Apps von Partnern"), ui.voll(6));
            for (Laden.Partner p : Laden.partner) {
                LinearLayout z = zeile(p.symbol, p.name, p.von, null);
                z.setOnClickListener(v -> netz(p.url));
                liste.addView(z, ui.voll(0));
            }
        }
    }

    /** Eine Reihe zum seitlichen Wischen, bis an den Bildschirmrand. */
    private void reihe(String name, List<View> karten, float oben) { reihe(liste, name, karten, oben); }

    private void reihe(LinearLayout wohin, String name, List<View> karten, float oben) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setTag(name);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout z = new LinearLayout(this);
        for (View v : karten) { ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = ui.dp(14); z.addView(v); }
        h.addView(z);
        LinearLayout.LayoutParams p = ui.voll(oben);
        int rand = seitenrand();
        p.leftMargin = p.rightMargin = -rand;
        h.setPadding(rand, 0, rand - ui.dp(14), 0);
        h.setClipToPadding(false);
        wohin.addView(h, p);
    }

    private int breite(float anteil, int hoechstens) { return Math.min(Math.round(getResources().getDisplayMetrics().widthPixels * anteil), ui.dp(hoechstens)); }

    /** Je drei Apps untereinander. */
    private List<View> spalten(List<App> l) {
        List<View> r = new ArrayList<>();
        for (int i = 0; i < l.size(); i += 3) {
            LinearLayout s = ui.spalte();
            for (App a : l.subList(i, Math.min(i + 3, l.size()))) s.addView(zeile(a), ui.voll(0));
            s.setLayoutParams(ui.lp(breite(.87f, 380), HOCH));
            r.add(s);
        }
        return r;
    }

    private View titelzeile(String s, Runnable ziel) {
        LinearLayout z = ui.zeile();
        z.setMinimumHeight(ui.dp(48));
        z.addView(ui.titel(s), ui.rest());
        if (ziel != null) {
            z.addView(ui.symbol(R.drawable.i_weiter, R.color.leise), ui.lp(ui.dp(24), ui.dp(24)));
            z.setBackground(ui.tippbar(null, 12));
            z.setOnClickListener(v -> { listeBei = 0; ziel.run(); zeige(); });
        }
        return z;
    }

    private ImageView appbild(App a, int dp, float ecke) {
        ImageView b = new ImageView(this);
        ui.runde(b, ecke);
        Bilder.zeige(b, a.symbol, ui.dp(dp));
        return b;
    }

    private View grosseKarte(App a) {
        int w = breite(.84f, 350);
        LinearLayout k = ui.spalte();
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(ui.farbe(R.color.schwarz));
        for (int i = 0; i < 2; i++) {
            int b = Math.round(w * .42f);
            ImageView v = ui.bild(a.bilder.get(i).datei, 12, b);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(b, b * 20 / 9, Gravity.TOP | Gravity.START);
            p.topMargin = ui.dp(i == 0 ? 18 : 44);
            p.leftMargin = Math.round(w * (i == 0 ? .06f : .52f));
            p.bottomMargin = -b * 2; // läuft unten aus dem Feld
            f.addView(v, p);
        }
        k.addView(f, ui.lp(w, ui.dp(196)));
        LinearLayout u = ui.zeile();
        u.setPadding(ui.dp(14), ui.dp(10), ui.dp(12), ui.dp(10));
        u.addView(appbild(a, 48, 11), ui.lp(ui.dp(48), ui.dp(48)));
        LinearLayout t = ui.spalte();
        t.addView(eine(a.name, 16, 700, R.color.text), ui.voll(0));
        t.addView(eine(a.kategorie, 13, 400, R.color.leise), ui.voll(3));
        LinearLayout.LayoutParams p = ui.rest();
        p.leftMargin = ui.dp(12);
        p.rightMargin = ui.dp(8);
        u.addView(t, p);
        u.addView(new AppKnopf(this, a, false, this::tippe), ui.eng());
        k.addView(u, ui.voll(0));
        k.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 18));
        ui.runde(k, 18);
        k.setLayoutParams(ui.lp(w, HOCH));
        k.setContentDescription(a.name + ". " + a.kurz);
        k.setOnClickListener(v -> oeffne(a));
        return k;
    }

    private TextView eine(String s, float sp, int staerke, int farbe) {
        TextView t = ui.text(s, sp, staerke, farbe);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private View karte(App a) {
        LinearLayout k = ui.spalte();
        k.addView(appbild(a, 112, 25), ui.lp(ui.dp(112), ui.dp(112)));
        k.addView(eine(a.name, 14, 600, R.color.text), ui.voll(9));
        k.addView(eine(a.downloads > 0 ? klein(a) : a.kategorie, 13, 400, R.color.leise), ui.voll(3));
        k.setLayoutParams(ui.lp(ui.dp(112), HOCH));
        k.setOnClickListener(v -> oeffne(a));
        return k;
    }

    private View bilderkarte(App a) {
        LinearLayout k = ui.spalte(), z = ui.zeile();
        int b = ui.dp(80);
        for (int i = 0; i < Math.min(3, a.bilder.size()); i++) {
            LinearLayout.LayoutParams p = ui.lp(b, ui.dp(168));
            p.rightMargin = ui.dp(6);
            z.addView(ui.bild(a.bilder.get(i).datei, 10, b), p);
        }
        k.addView(z, ui.eng());
        LinearLayout u = ui.zeile();
        u.addView(appbild(a, 46, 10), ui.lp(ui.dp(46), ui.dp(46)));
        LinearLayout t = ui.spalte();
        t.addView(eine(a.name, 15, 600, R.color.text), ui.voll(0));
        t.addView(eine(a.kategorie, 13, 400, R.color.leise), ui.voll(3));
        LinearLayout.LayoutParams p = ui.rest();
        p.leftMargin = ui.dp(10);
        u.addView(t, p);
        k.addView(u, ui.voll(10));
        k.setLayoutParams(ui.lp(ui.dp(252), HOCH));
        k.setOnClickListener(v -> oeffne(a));
        return k;
    }

    // ---------- Apps auf Bestellung ----------

    /** Bezahlter Service, deshalb sichtbar getrennt von den kostenlosen Apps. */
    private View bestellkarte() {
        LinearLayout k = ui.spalte();
        k.setBackground(ui.flaeche(ui.farbe(R.color.schwarz), 18));
        k.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20));
        ui.runde(k, 18);
        TextView t = ui.text("Deine eigene App", 24, 800, R.color.grund);
        t.setTextColor(0xFFFFFFFF);
        k.addView(t, ui.voll(0));
        t = ui.text("Du hast die Idee, wir bauen die App und stellen sie online.", 16, 400, R.color.grund);
        t.setTextColor(0xFFFFFFFF);
        k.addView(t, ui.voll(6));
        t = ui.text(Laden.bestellpreis, 14, 600, R.color.grund);
        t.setTextColor(0xFFD0D0D0);
        k.addView(t, ui.voll(8));
        t = knopf("App bestellen");
        t.setOnClickListener(v -> bestellseite());
        k.addView(t, ui.voll(16));
        k.setOnClickListener(v -> bestellseite());
        return k;
    }

    private void bestellseite() {
        if (rolle != null && detail == null) listeBei = rolle.getScrollY();
        tastaturZu();
        detail = BESTELLEN;
        zeige();
    }

    private void zeigeBestellen() {
        LinearLayout s = neueSeite();
        zurueckkopf("App bestellen");
        TextView t = ui.text("Deine eigene App", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        s.addView(ui.text("Du hast eine Idee für eine App? OneBerlinMedia baut sie für dich und stellt sie online.", 16, 400, R.color.text), ui.voll(10));
        TextView p = ui.text(Laden.bestellpreis, 16, 700, R.color.text);
        p.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 16));
        p.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        s.addView(p, ui.voll(18));

        s.addView(ui.titel("So läuft es"), ui.voll(28));
        String[][] schritte = {{"Du schickst deine Idee", "Schreib in deinen Worten, was die App können soll."}, {"Wir bauen die App", "Du zahlst einen festen Pauschalpreis für die ganze App."}, {"Die App geht online", "Wir stellen sie für dich ins Netz."}};
        for (int i = 0; i < schritte.length; i++) {
            schritt(s, i + 1, schritte[i][0], schritte[i][1]);
        }

        s.addView(ui.titel("Wartungsservice"), ui.voll(28));
        s.addView(ui.text("Auf Wunsch kümmern wir uns auch danach um deine App und halten sie aktuell.", 16, 400, R.color.text), ui.voll(8));
        s.addView(ui.text(Laden.wartungspreis, 15, 700, R.color.text), ui.voll(8));

        s.addView(ui.text("Alle Preise sind Endpreise.", 14, 400, R.color.leise), ui.voll(8));

        s.addView(ui.titel("Schick uns deine Idee"), ui.voll(28));
        EditText kunde = feld(s, "Dein Name", 100, 3, false), email = feld(s, "Deine E-Mail-Adresse", 200, 4, false);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        kunde.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (Build.VERSION.SDK_INT >= 26) { kunde.setAutofillHints(View.AUTOFILL_HINT_NAME); email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS); }
        EditText name = feld(s, "Name der App, falls du schon einen hast", 80, 0, false), idee = feld(s, "Was soll die App können?", 3000, 1, true);
        idee.setMinLines(4);
        idee.setMaxLines(12);
        idee.setGravity(Gravity.TOP);
        s.addView(ui.text("Welches Paket passt?", 16, 700, R.color.text), ui.voll(18));
        RadioGroup g = new RadioGroup(this);
        for (String x : PAKETE) {
            RadioButton k = new RadioButton(this);
            k.setId(View.generateViewId());
            k.setText(x);
            k.setTextSize(16);
            k.setTextColor(ui.farbe(R.color.text));
            k.setMinHeight(ui.dp(48));
            g.addView(k, new RadioGroup.LayoutParams(-1, -2));
            if (x.equals(entwurf[5].isEmpty() ? PAKETE[0] : entwurf[5])) g.check(k.getId());
            k.setOnCheckedChangeListener((v, an) -> { if (an) entwurf[5] = x; });
        }
        s.addView(g, ui.voll(4));
        s.addView(schalter("Wartungsservice dazu", "Ich möchte auch den Wartungsservice.", !entwurf[2].isEmpty(), an -> entwurf[2] = an ? "ja" : ""), ui.voll(8));
        s.addView(ui.text("Die Anfrage kostet nichts und ist noch keine Bestellung. Deine Angaben nutzen wir nur für deine Anfrage.", 14, 400, R.color.leise), ui.voll(8));
        s.addView(verweis("Datenschutzerklärung", Laden.SEITE + "/datenschutzerklaerung/"), ui.voll(0));
        TextView m = ui.text("", 15, 600, R.color.rot_text), b = knopf("Anfrage senden");
        m.setVisibility(View.GONE);
        m.setTextIsSelectable(true);
        m.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        s.addView(m, ui.voll(8));
        s.addView(b, ui.voll(12));
        long auf = System.currentTimeMillis();
        b.setOnClickListener(v -> {
            EditText falsch = null;
            String f = null, an = email.getText().toString().trim();
            if (kunde.getText().toString().trim().isEmpty()) { falsch = kunde; f = "Bitte trag deinen Namen ein."; }
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(an).matches()) { falsch = email; f = "Bitte prüfe deine E-Mail-Adresse."; }
            else if (idee.getText().toString().trim().isEmpty()) { falsch = idee; f = "Bitte schreib kurz, was die App können soll."; }
            // Der Hinweis steht immer dort, wo man gerade hinschaut: unter dem Feld oder über dem Knopf
            s.removeView(m);
            s.addView(m, s.indexOfChild(f == null ? b : falsch) + (f == null ? 0 : 1), ui.voll(8));
            if (f != null) { m.setText(f); m.setVisibility(View.VISIBLE); falsch.requestFocus(); return; }
            JSONObject o = new JSONObject();
            try {
                o.put("art", "app").put("kunde", entwurf[3].trim()).put("email", an).put("name", entwurf[0].trim()).put("idee", entwurf[1].trim())
                        .put("paket", entwurf[5].isEmpty() ? PAKETE[0] : entwurf[5]).put("wartung", !entwurf[2].isEmpty()).put("website", "").put("dauer", Math.max(3, (System.currentTimeMillis() - auf) / 1000));
            } catch (org.json.JSONException e) { return; }
            b.setEnabled(false);
            b.setText("Wird gesendet …");
            m.setVisibility(View.GONE);
            InputMethodManager tastatur = getSystemService(InputMethodManager.class);
            tastatur.hideSoftInputFromWindow(b.getWindowToken(), 0);
            Laden.netz.execute(() -> {
                String fehler = null;
                try { Netz.sende(Laden.ANFRAGE, o.toString()); }
                catch (java.io.IOException e) { fehler = (e.getMessage() == null || !e.getMessage().endsWith(".") ? "Das hat gerade nicht geklappt." : e.getMessage()) + " Du kannst uns auch direkt schreiben: kontakt@oneberlinmedia.de"; }
                String warum = fehler;
                Laden.haupt.post(() -> {
                    if (isDestroyed()) return;
                    b.setEnabled(true);
                    b.setText("Anfrage senden");
                    if (warum != null) { m.setText(warum); m.setVisibility(View.VISIBLE); return; }
                    // Name und E-Mail-Adresse bleiben für eine weitere Anfrage stehen
                    name.setText("");
                    idee.setText("");
                    new AlertDialog.Builder(this).setTitle("Danke, deine Anfrage ist angekommen").setMessage("Wir antworten dir per E-Mail an " + an + ".").setPositiveButton("Fertig", null).show();
                });
            });
        });
    }

    private static final String[] PAKETE = {"Weiß ich noch nicht", "Klein", "Standard", "Groß"};

    /** Eingabefeld mit Beschriftung darüber. Der Inhalt landet im Entwurf. */
    private EditText feld(LinearLayout s, String titel, int laenge, int nr, boolean mehrzeilig) {
        TextView t = ui.text(titel, 16, 700, R.color.text);
        EditText e = eingabe("", laenge, mehrzeilig);
        e.setId(View.generateViewId());
        t.setLabelFor(e.getId());
        e.setText(entwurf[nr]);
        merke(e, nr);
        s.addView(t, ui.voll(18));
        s.addView(e, ui.voll(2));
        return e;
    }

    /** Was schon getippt ist, bleibt beim Drehen und Zurückgehen stehen. */
    private String[] entwurf = {"", "", "", "", "", "", "", "", ""};

    private void merke(EditText e, int nr) {
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable t) { entwurf[nr] = t.toString(); }
        });
    }

    // ---------- App-Test ----------

    /** Öffnet die Anmeldung zum Test im Play Store. */
    private View testkarte() {
        LinearLayout k = ui.spalte();
        k.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 18));
        k.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20));
        ui.runde(k, 18);
        k.addView(ui.text("Teste unsere Apps vor allen anderen", 20, 800, R.color.text), ui.voll(0));
        k.addView(ui.text("Wir bringen unsere Apps in den Google Play Store und suchen Leute, die sie vorher ausprobieren. Das kostet nichts.", 16, 400, R.color.text), ui.voll(6));
        TextView t = ui.text("Zum App-Test", 16, 700, R.color.rot_text);
        t.setMinHeight(ui.dp(48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        k.addView(t, ui.voll(4));
        k.setOnClickListener(v -> {
            if (rolle != null && detail == null) listeBei = rolle.getScrollY();
            tastaturZu();
            detail = APPTEST;
            zeige();
        });
        return k;
    }

    private void zeigeAppTest() {
        LinearLayout s = neueSeite();
        zurueckkopf("App-Test");
        TextView t = ui.text("Teste unsere Apps vor allen anderen", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        s.addView(ui.text("Wir bringen unsere Apps nach und nach in den Google Play Store. Dafür suchen wir Leute, die sie vorher ausprobieren. Das kostet nichts, und du kannst jederzeit aufhören.", 16, 400, R.color.text), ui.voll(10));
        s.addView(ui.titel("So läuft der Test ab"), ui.voll(28));
        String[][] schritte = {{"Anmelden", "Wähle deine Apps und bestätige danach die E-Mail, die wir dir schicken."}, {"Einladung bekommen", "Sobald ein Test startet, schicken wir dir den Link zur Testseite bei Google."}, {"14 Tage dabeibleiben", "Installiere die App aus dem Play Store und benutze sie ab und zu. Google schreibt vor, dass Tester mindestens 14 Tage dabeibleiben."}};
        for (int i = 0; i < schritte.length; i++) schritt(s, i + 1, schritte[i][0], schritte[i][1]);
        s.addView(ui.text("Hast du die App schon von hier? Dann musst du sie für den Test vielleicht vorher entfernen. Sichere vorher, was du behalten willst.", 15, 400, R.color.leise), ui.voll(18));
        LinearLayout f = ui.spalte();
        s.addView(f, ui.voll(28));
        testLaden(f);
    }

    private void testLaden(LinearLayout f) {
        f.removeAllViews();
        f.addView(ui.text("Einen Moment …", 16, 400, R.color.leise), ui.voll(0));
        Laden.netz.execute(() -> {
            JSONObject o = null;
            try { o = new JSONObject(Netz.text(Laden.APPTEST + "apps")); } catch (java.io.IOException | org.json.JSONException e) { /* Hinweis unten */ }
            JSONObject d = o;
            Laden.haupt.post(() -> {
                if (isDestroyed() || !APPTEST.equals(detail)) return;
                f.removeAllViews();
                if (d != null && d.optJSONArray("apps") != null && !d.optString("einwilligung").isEmpty()) { testFormular(f, d.optJSONArray("apps"), d.optString("einwilligung")); return; }
                f.addView(ui.text("Die Anmeldung ist gerade nicht erreichbar. Bitte prüfe deine Internetverbindung.", 16, 400, R.color.text), ui.voll(0));
                TextView n = knopf("Noch einmal versuchen");
                n.setOnClickListener(v -> testLaden(f));
                f.addView(n, ui.voll(16));
            });
        });
    }

    private void testFormular(LinearLayout s, JSONArray apps, String einwilligung) {
        if (apps.length() == 0) { s.addView(ui.text("Zurzeit suchen wir keine Tester. Schau bald wieder vorbei.", 16, 400, R.color.text), ui.voll(0)); return; }
        TextView m = ui.text("", 15, 600, R.color.rot_text);
        m.setVisibility(View.GONE);
        s.addView(ui.titel("Welche Apps möchtest du testen?"), ui.voll(0));
        Set<String> wahl = new LinkedHashSet<>();
        for (String x : entwurf[8].split(",")) if (!x.isEmpty()) wahl.add(x);
        for (int i = 0; i < apps.length(); i++) {
            JSONObject a = apps.optJSONObject(i);
            if (a == null) continue;
            String id = a.optString("id");
            CheckBox k = haken(a.optString("name") + "\n" + a.optString("text"));
            k.setChecked(wahl.contains(id));
            k.setOnCheckedChangeListener((v, an) -> { m.setVisibility(View.GONE); if (an) wahl.add(id); else wahl.remove(id); entwurf[8] = android.text.TextUtils.join(",", wahl); });
            s.addView(k, ui.voll(i == 0 ? 10 : 4));
        }
        EditText email = feld(s, "E-Mail deines Google-Kontos", 190, 6, false);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS);
        TextView w = ui.text("Es muss die Adresse sein, mit der du im Play Store angemeldet bist. Nur sie wird freigeschaltet.", 14, 400, R.color.leise);
        s.addView(w, ui.voll(6));
        EditText name = feld(s, "Vorname (freiwillig)", 40, 7, false);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        CheckBox ja = haken(einwilligung);
        ja.setOnCheckedChangeListener((v, an) -> m.setVisibility(View.GONE));
        s.addView(ja, ui.voll(18));
        s.addView(verweis("Was passiert mit meinen Daten?", Laden.SEITE + "/app-store/#app-test"), ui.voll(4));
        TextView b = knopf("Als Tester anmelden");
        m.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        s.addView(m, ui.voll(8));
        s.addView(b, ui.voll(12));
        b.setOnClickListener(v -> {
            String an = email.getText().toString().trim(), f = null;
            if (wahl.isEmpty()) f = "Bitte wähle mindestens eine App aus.";
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(an).matches()) f = "Bitte prüfe deine E-Mail-Adresse.";
            else if (!ja.isChecked()) f = "Bitte bestätige noch das Kästchen zur Einwilligung.";
            if (f != null) { m.setText(f); m.setVisibility(View.VISIBLE); return; }
            JSONObject o = new JSONObject();
            try { o.put("email", an).put("name", name.getText().toString().trim()).put("apps", new JSONArray(wahl)).put("einwilligung", true).put("website", ""); }
            catch (org.json.JSONException e) { return; }
            b.setEnabled(false);
            b.setText("Wird gesendet …");
            m.setVisibility(View.GONE);
            tastaturZu();
            Laden.netz.execute(() -> {
                String antwort = "", fehler = null;
                try { antwort = new JSONObject(Netz.sende(Laden.APPTEST + "anmelden", o.toString())).optString("text"); }
                catch (org.json.JSONException e) { /* angekommen, nur ohne Text */ }
                catch (java.io.IOException e) { fehler = e.getMessage() == null || !e.getMessage().endsWith(".") ? "Das hat gerade nicht geklappt. Bitte versuche es noch einmal." : e.getMessage(); }
                String warum = fehler, gut = antwort.isEmpty() ? "Schau in dein Postfach und bestätige deine Anmeldung." : antwort;
                Laden.haupt.post(() -> {
                    if (isDestroyed()) return;
                    b.setEnabled(true);
                    b.setText("Als Tester anmelden");
                    if (warum != null) { m.setText(warum); m.setVisibility(View.VISIBLE); return; }
                    ja.setChecked(false);
                    new AlertDialog.Builder(this).setTitle("Bitte bestätige deine E-Mail").setMessage(gut).setPositiveButton("Fertig", null).show();
                });
            });
        });
    }

    private CheckBox haken(String text) {
        CheckBox k = new CheckBox(this);
        k.setText(text);
        k.setTextSize(16);
        k.setTypeface(Ui.schrift(this, 400));
        k.setTextColor(ui.farbe(R.color.text));
        k.setMinHeight(ui.dp(48));
        k.setPadding(ui.dp(8), ui.dp(4), 0, ui.dp(4));
        return k;
    }

    private void schritt(LinearLayout s, int nr, String titel, String text) {
        LinearLayout z = ui.zeile(), x = ui.spalte();
        TextView n = ui.text(String.valueOf(nr), 17, 800, R.color.grund);
        n.setTextColor(0xFFFFFFFF);
        n.setGravity(Gravity.CENTER);
        n.setBackground(ui.flaeche(ui.farbe(R.color.rot), 20));
        z.addView(n, ui.lp(ui.dp(40), ui.dp(40)));
        x.addView(ui.text(titel, 16, 700, R.color.text), ui.voll(0));
        x.addView(ui.text(text, 15, 400, R.color.leise), ui.voll(3));
        LinearLayout.LayoutParams q = ui.rest();
        q.leftMargin = ui.dp(14);
        z.addView(x, q);
        s.addView(z, ui.voll(16));
    }

    private void kategorien() {
        Set<String> kat = new LinkedHashSet<>();
        for (App a : Laden.apps) kat.add(a.kategorie);
        LinearLayout paar = null;
        int i = 0;
        for (String k : kat) {
            if (i % 2 == 0) liste.addView(paar = new LinearLayout(this), ui.voll(i == 0 ? 18 : 12));
            LinearLayout z = ui.zeile();
            z.setBackground(ui.tippbar(ui.flaeche(ui.farbe(R.color.flaeche), 16), 16));
            z.setPadding(ui.dp(12), ui.dp(12), ui.dp(10), ui.dp(12));
            z.addView(appbild(aus(k).get(0), 46, 10), ui.lp(ui.dp(46), ui.dp(46)));
            LinearLayout.LayoutParams p = ui.rest();
            p.leftMargin = ui.dp(10);
            z.addView(ui.text(k, 14, 600, R.color.text), p);
            z.setMinimumHeight(ui.dp(76));
            z.setOnClickListener(v -> { kategorie = k; zeige(); });
            p = new LinearLayout.LayoutParams(0, BREIT, 1);
            if (i++ % 2 == 1) p.leftMargin = ui.dp(12);
            paar.addView(z, p);
        }
        if (i % 2 == 1) { LinearLayout.LayoutParams p = ui.rest(); p.leftMargin = ui.dp(12); paar.addView(new View(this), p); }
    }

    private View mitNummer(View zeile, int nr) {
        LinearLayout z = ui.zeile();
        TextView t = ui.text(String.valueOf(nr), 16, 700, R.color.text);
        t.setGravity(Gravity.CENTER);
        z.addView(t, ui.lp(ui.dp(30), HOCH));
        z.addView(zeile, ui.rest());
        return z;
    }

    /** Der frühere Store HolDirApps kann weg, sobald dieser hier läuft. */
    private View alterStore() {
        LinearLayout k = ui.zeile();
        k.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 16));
        k.setPadding(ui.dp(16), ui.dp(10), ui.dp(8), ui.dp(10));
        k.addView(ui.text("Den alten App Store HolDirApps brauchst du nicht mehr. Deine Apps bleiben.", 14, 500, R.color.text), ui.rest());
        TextView t = ui.text("Entfernen", 15, 700, R.color.rot_text);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(ui.dp(48));
        t.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        t.setBackground(ui.tippbar(null, 12));
        t.setOnClickListener(v -> starte(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + Laden.ALTER_STORE))));
        k.addView(t, ui.eng());
        return k;
    }

    // ---------- Seite Meine Apps ----------

    private void zeigeMeine() {
        LinearLayout s = neueSeite();
        markenkopf();
        TextView t = ui.text("Meine Apps", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        int n = 0;
        for (App a : Laden.apps) if (a.installiert != null) { s.addView(zeile(a), ui.voll(n++ == 0 ? 12 : 0)); }
        if (n > 0) return;
        s.addView(hinweis("Du hast noch keine App von uns auf dem Handy."), ui.voll(20));
    }

    /** Auffälliger Hinweis ganz oben, wenn es eine neue Fassung des Stores gibt. */
    private View selbstUpdate() {
        App a = Laden.selbst;
        LinearLayout k = ui.spalte();
        k.setBackground(ui.flaeche(ui.farbe(R.color.flaeche), 20));
        k.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        k.addView(ui.text("Neue Version von OneBerlinApps", 18, 700, R.color.text), ui.voll(0));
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

    private LinearLayout zeile(App a) {
        LinearLayout z = zeile(a.symbol, a.name, a.kurz, klein(a));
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
        if (symbol != null) Bilder.zeige(b, symbol, ui.dp(60)); else b.setImageResource(R.drawable.symbol);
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

    /** Schwarzer Kopf mit Zurück-Pfeil. */
    private void zurueckkopf(String titel) {
        ImageView z = ui.symbol(R.drawable.i_zurueck, R.color.text);
        z.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        z.setScaleType(ImageView.ScaleType.CENTER);
        z.setBackground(ui.tippbar(null, 24));
        z.setContentDescription("Zurück");
        z.setOnClickListener(v -> onBackPressed());
        LinearLayout.LayoutParams p = ui.lp(ui.dp(48), ui.dp(48));
        p.leftMargin = -ui.dp(12);
        kopf.addView(z, p);
        TextView oben = eine(titel, 19, 700, R.color.grund);
        oben.setTextColor(0xFFFFFFFF);
        p = ui.rest();
        p.leftMargin = ui.dp(4);
        kopf.addView(oben, p);
    }

    private void zeigeApp(App a) {
        LinearLayout s = neueSeite();
        zurueckkopf(a.name);
        LinearLayout wer = ui.zeile();
        wer.addView(appbild(a, 88, 20), ui.lp(ui.dp(88), ui.dp(88)));
        LinearLayout.LayoutParams p;
        LinearLayout t = ui.spalte();
        TextView n = ui.text(a.name, 26, 800, R.color.text);
        n.setLetterSpacing(-.02f);
        t.addView(n, ui.voll(0));
        t.addView(ui.text("OneBerlinMedia", 15, 600, R.color.rot_text), ui.voll(4));
        t.addView(ui.text(a.kategorie + " · Kostenlos", 14, 400, R.color.leise), ui.voll(4));
        p = ui.rest();
        p.leftMargin = ui.dp(16);
        wer.addView(t, p);
        s.addView(wer, ui.voll(4));

        LinearLayout f = ui.zeile();
        if (a.bewertungen > 0) fakt(f, a.sterneText() + " ★", a.bewertungen == 1 ? "1 Bewertung" : a.bewertungen + " Bewertungen");
        fakt(f, a.downloads > 0 ? String.format(java.util.Locale.GERMAN, "%,d", a.downloads) : "Neu", a.downloads > 0 ? (a.downloads == 1 ? "Download" : "Downloads") : "im Store");
        if (!a.groesse.isEmpty()) fakt(f, a.groesse, "Größe");
        fakt(f, a.aktuelle(), "Version");
        s.addView(f, ui.voll(20));

        s.addView(new AppKnopf(this, a, true, this::tippe), ui.voll(18));
        if (a.fehler != null) s.addView(ui.text(a.fehler, 15, 500, R.color.rot_text), ui.voll(10));

        List<View> bilder = new ArrayList<>();
        for (App.Bild x : a.bilder) {
            ImageView v = ui.bild(x.datei, 14, ui.dp(166));
            v.setContentDescription(x.text);
            v.setLayoutParams(ui.lp(ui.dp(166), ui.dp(360)));
            bilder.add(v);
        }
        reihe(s, "bilder", bilder, 22);
        s.setClipToPadding(false);
        s.setClipChildren(false);

        for (App.Abschnitt x : a.abschnitte) {
            s.addView(ui.titel(x.titel), ui.voll(28));
            if (x.text != null && !x.text.isEmpty() && (x.link == null || x.text.length() > 60)) ausklappbar(s, x.text);
            if (x.link != null) s.addView(verweis(x.text.length() > 60 ? "Datenschutzerklärung" : x.text, x.link), ui.voll(0));
        }
        LinearLayout g = ui.zeile();
        fakt(g, "Android " + android(a.minSdk) + "+", "Erfordert");
        fakt(g, a.kategorie, "Kategorie");
        if (a.installiert != null) fakt(g, a.installiert, "Installiert");
        s.addView(g, ui.voll(20));

        bewertungsteil(s, a);

        List<View> aehnlich = new ArrayList<>();
        for (int runde = 0; runde < 2; runde++) for (App x : Laden.apps) if (x != a && aehnlich.size() < 8 && x.kategorie.equals(a.kategorie) == (runde == 0)) aehnlich.add(karte(x));
        s.addView(ui.titel("Ähnliche Apps"), ui.voll(28));
        reihe(s, "aehnlich", aehnlich, 14);

        if (a.installiert != null) {
            TextView d = ui.text("Deinstallieren", 16, 600, R.color.rot_text);
            d.setMinHeight(ui.dp(48));
            d.setGravity(Gravity.CENTER_VERTICAL);
            d.setBackground(ui.tippbar(null, 12));
            d.setOnClickListener(v -> starte(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.paket))));
            s.addView(d, ui.voll(16));
        }
    }

    /** Lange Texte zeigen erst vier Zeilen. */
    private void ausklappbar(LinearLayout s, String text) {
        TextView t = ui.text(text, 16, 400, R.color.text);
        s.addView(t, ui.voll(8));
        if (text.length() < 200) return;
        t.setMaxLines(4);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView m = ui.text("Mehr anzeigen", 16, 600, R.color.rot_text);
        m.setMinHeight(ui.dp(48));
        m.setGravity(Gravity.CENTER_VERTICAL);
        m.setBackground(ui.tippbar(null, 12));
        m.setOnClickListener(v -> { t.setMaxLines(Integer.MAX_VALUE); m.setVisibility(View.GONE); });
        s.addView(m, ui.voll(0));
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
        TextView w = eine(wert, 16, 700, R.color.text), n = eine(name, 13, 400, R.color.leise);
        w.setGravity(Gravity.CENTER);
        n.setGravity(Gravity.CENTER);
        x.addView(w, ui.voll(0));
        x.addView(n, ui.voll(3));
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
        markenkopf();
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
                        ? "OneBerlinApps und alle Apps, die du hier geholt hast. Große Downloads nur im WLAN."
                        : "Sucht von selbst nach Updates. Dein Android fragt vor jeder Installation nach.",
                Auto.an(), an -> { Laden.werte().edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); if (an) Auto.starte(false); }));
        sch.addView(schalter("Bescheid geben", "Bei neuen Apps und Updates, die du bestätigen musst.",
                Laden.werte().getBoolean("melden", true) && darfMelden(), this::melden));
        s.addView(sch, ui.voll(16));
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
        else new AlertDialog.Builder(this).setTitle("Benachrichtigungen sind aus").setMessage("Erlaube sie in den Einstellungen, dann meldet dir OneBerlinApps neue Apps und Updates.")
                .setPositiveButton("Einstellungen", (d, w) -> starte(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
                .setNegativeButton("Nicht jetzt", null).show();
        if (seite == UPDATES && detail == null) zeige();
    }

    // ---------- Seite Info ----------

    private void zeigeInfo() {
        LinearLayout s = neueSeite();
        markenkopf();
        TextView t = ui.text("Info", 28, 800, R.color.text);
        t.setLetterSpacing(-.02f);
        s.addView(t, ui.voll(4));
        s.addView(ui.titel("Über OneBerlinApps"), ui.voll(24));
        s.addView(ui.text("OneBerlinApps ist der App Store von OneBerlinMedia aus Berlin. Hier findest du unsere eigenen Android-Apps. Sie sind kostenlos. Eine eigene App auf Bestellung kostet Geld.", 16, 400, R.color.text), ui.voll(8));
        if (Laden.selbst.downloads >= 0) s.addView(zahlen(Laden.selbst), ui.voll(16));
        bewertungsteil(s, Laden.selbst);
        s.addView(ui.titel("Sicherheit"), ui.voll(28));
        s.addView(ui.text("Vor jeder Installation prüft OneBerlinApps, ob die Datei wirklich von OneBerlinMedia stammt und unverändert ist. Stimmt etwas nicht, wird sie nicht installiert.", 16, 400, R.color.text), ui.voll(8));
        s.addView(ui.titel("Datenschutz"), ui.voll(28));
        s.addView(ui.text("Es gibt kein Konto, und die App erstellt keine Statistik über dich. Welche Apps du installiert hast, bleibt auf deinem Handy. Holst du eine App, zählt oneberlinmedia.de einen Download dazu, ohne deinen Namen und ohne deine IP-Adresse zu speichern. Schreibst du eine Bewertung, sind Sterne, Name und Text für alle sichtbar.\n\nDie App-Liste, Bilder, Updates und Downloads kommen von GitHub, die Bewertungen von oneberlinmedia.de. Beide bekommen dabei technisch bedingt deine IP-Adresse. Auf der Startseite steht ein Werbebanner für unsere eigenen Angebote, für Firmen, die direkt bei uns gebucht haben, oder mit Empfehlungslinks zu anderen Anbietern. Dafür können wir eine Vergütung oder einen Vorteil erhalten. Auch das kommt von oneberlinmedia.de, ohne Werbenetzwerk. Wir zählen nur, wie oft es gezeigt und angetippt wird. Tippst du auf eine Partner-App, öffnet sich unsere Webseite im Browser. Schickst du uns eine Anfrage für eine eigene App, gehen deine Angaben an oneberlinmedia.de. Wir speichern sie und nutzen sie nur, um dir zu antworten.\n\nMeldest du dich zum App-Test an, speichert oneberlinmedia.de deine E-Mail-Adresse, deinen Vornamen (falls angegeben) und die gewählten Apps. Damit Google dich freischaltet, tragen wir deine E-Mail-Adresse in der Google Play Console ein. Du kannst dich jederzeit über den Link in unseren E-Mails abmelden.", 16, 400, R.color.text), ui.voll(8));
        s.addView(verweis("Datenschutzerklärung", Laden.SEITE + "/datenschutzerklaerung/"), ui.voll(16));
        s.addView(verweis("Impressum", Laden.SEITE + "/impressum/"), ui.voll(0));
        s.addView(verweis("Kontakt", Laden.SEITE + "/kontakt/"), ui.voll(0));
        s.addView(verweis("App Store im Web", Laden.SEITE + "/app-store/"), ui.voll(0));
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
                .setMessage("Damit OneBerlinApps Apps installieren kann, schaltest du auf der nächsten Seite den Schalter ein und gehst dann zurück. Das ist nur einmal nötig.")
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
