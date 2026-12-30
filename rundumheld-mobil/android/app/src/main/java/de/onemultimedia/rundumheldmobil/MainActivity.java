package de.onemultimedia.rundumheldmobil;

import de.onemultimedia.rundumheldmobil.putz.PutzActivity;
import de.onemultimedia.rundumheldmobil.putz.SmsCleaner;
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.webkit.WebView;
import android.widget.VideoView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Dateien ansehen, antippen, übertragen. */
public final class MainActivity extends Activity {
    private static final String HAUS = "https://oneberlinmedia.de";
    private static final String[] NAMEN = {"Fotos", "Videos", "Musik", "Dokumente", "WhatsApp"};
    private static final int[] BILDER = {R.drawable.i_foto, R.drawable.i_video, R.drawable.i_musik, R.drawable.i_dokument, R.drawable.i_whatsapp};
    private static final int ERLAUBNIS = 1, MELDUNG = 2, ORDNER = 3, LOESCHEN = 4;
    private static final float KLEIN = .6f;
    static volatile boolean sichtbar;

    private final ExecutorService hinten = Executors.newSingleThreadExecutor(), netz = Executors.newCachedThreadPool();
    private final Set<Datei> wahl = new LinkedHashSet<>();
    private final LinearLayout[] reiter = new LinearLayout[5];
    private Bau u;
    private FrameLayout buehne;
    private LinearLayout band, unten, updateFeld, werbung, raeumen;
    private WebView banner;
    private View leiste;
    private Werbung anzeige;
    private int werbungHoehe;
    private boolean werbungZu;
    private TextView zahl, alleTaste, unterzeile, raeumText;
    private GridView gitter;
    private Kacheln kacheln;
    private FrameLayout leer;
    /** Was gerade über der Übersicht liegt: große Ansicht, Verbinden, Übertragung oder Einstellungen. */
    private View oben;
    private Runnable obenZu;
    /** Alles Gesicherte, das noch auf dem Handy liegt, aus allen Bereichen. Und was davon in der Übersicht ausgewählt ist. */
    private List<Datei> gesichert = new ArrayList<>();
    private final Set<Datei> gesichertWahl = new LinkedHashSet<>();
    private Runnable gesichertStand;
    private boolean gesichertFertig;
    private int gesichertLadung, gesichertOben, ohneOrt;
    private int gruppe, ladung;
    private boolean wollteUpdate, gefragt;
    private SendeDienst.Auftrag gezeigt;
    private List<Datei> zuLoeschen = new ArrayList<>(), imDialog = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        u = new Bau(this);
        LinearLayout alles = u.senkrecht();
        alles.setBackgroundColor(Color.WHITE);

        LinearLayout kopf = u.reihe();
        kopf.setPadding(u.dp(16), u.dp(8), u.dp(8), u.dp(4));
        ImageView symbol = new ImageView(this);
        symbol.setImageResource(R.drawable.symbol);
        kopf.addView(symbol, new LinearLayout.LayoutParams(u.dp(32), u.dp(32)));
        TextView name = u.text("Rundumheld Mobil", 20, true, R.color.text);
        name.setLetterSpacing(-.03f);
        name.setPadding(u.dp(10), 0, 0, 0);
        kopf.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        kopf.addView(u.bildtaste(R.drawable.i_mehr, "Einstellungen", v -> zeigeMehr()));
        alles.addView(kopf);

        band = u.reihe();
        band.setPadding(u.dp(16), u.dp(8), u.dp(10), u.dp(8));
        band.setBackgroundColor(getColor(R.color.sanft));
        alles.addView(band);

        LinearLayout r = u.reihe();
        r.setPadding(u.dp(8), u.dp(4), u.dp(8), u.dp(4));
        for (int i = 0; i < 5; i++) {
            int nr = i;
            LinearLayout k = reiter[i] = u.senkrecht();
            k.setGravity(Gravity.CENTER);
            k.setMinimumHeight(u.dp(60));
            k.addView(u.bild(BILDER[i], R.color.text), new LinearLayout.LayoutParams(u.dp(24), u.dp(24)));
            TextView t = u.text(NAMEN[i], 12, true, R.color.text);
            t.setMaxLines(1);
            t.setLetterSpacing(-.03f);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, u.dp(3), 0, 0);
            k.addView(t);
            k.setContentDescription(NAMEN[i]);
            k.setOnClickListener(v -> oeffne(nr));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(u.dp(2), 0, u.dp(2), 0);
            r.addView(k, p);
        }
        alles.addView(r);

        LinearLayout z = u.reihe();
        z.setPadding(u.dp(16), 0, u.dp(8), 0);
        unterzeile = u.text("", 14, false, R.color.leise);
        z.addView(unterzeile, new LinearLayout.LayoutParams(0, -2, 1));
        alleTaste = u.text("", 15, true, R.color.marke);
        alleTaste.setGravity(Gravity.CENTER);
        alleTaste.setMinHeight(u.dp(48));
        alleTaste.setPadding(u.dp(10), 0, u.dp(10), 0);
        alleTaste.setOnClickListener(v -> alle());
        z.addView(alleTaste);
        alles.addView(z);

        raeumen = u.reihe();
        raeumen.setPadding(u.dp(16), u.dp(4), u.dp(12), u.dp(8));
        raeumText = u.text("Gesicherte Dateien", 15, true, R.color.gut);
        raeumen.addView(raeumText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView raeumTaste = u.taste("Ansehen und löschen", true, v -> oeffneGesicherte());
        raeumTaste.setMinHeight(u.dp(48));
        raeumen.addView(raeumTaste);
        raeumen.setVisibility(View.GONE);
        alles.addView(raeumen);

        FrameLayout mitte = new FrameLayout(this);
        gitter = new GridView(this);
        gitter.setSelector(android.R.color.transparent);
        gitter.setVerticalSpacing(u.dp(8));
        gitter.setHorizontalSpacing(u.dp(8));
        gitter.setPadding(u.dp(12), 0, u.dp(12), u.dp(12));
        gitter.setClipToPadding(false);
        gitter.setFastScrollEnabled(true);
        kacheln = new Kacheln(this, u, wahl, this::tippe, nr -> zeigeGross(kacheln.liste, nr, wahl, this::tippe, null));
        gitter.setAdapter(kacheln);
        mitte.addView(gitter);
        leer = new FrameLayout(this);
        leer.setBackgroundColor(Color.WHITE);
        mitte.addView(leer);
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));

        // Unten, damit die Bilder nicht springen, wenn das Banner beim Auswählen verschwindet
        werbung = u.senkrecht();
        werbung.setBackgroundColor(getColor(R.color.hell));
        werbung.setVisibility(View.GONE);
        alles.addView(werbung);

        unten = u.senkrecht();
        unten.addView(u.linie());
        LinearLayout i = u.senkrecht();
        i.setPadding(u.dp(16), u.dp(10), u.dp(16), u.dp(12));
        LinearLayout o = u.reihe();
        zahl = u.text("", 16, true, R.color.text);
        o.addView(zahl, new LinearLayout.LayoutParams(0, -2, 1));
        TextView weg = u.text("Aufheben", 15, true, R.color.leise);
        weg.setGravity(Gravity.CENTER);
        weg.setMinHeight(u.dp(40));
        weg.setPadding(u.dp(10), 0, 0, 0);
        weg.setOnClickListener(v -> { wahl.clear(); auffrischen(); });
        o.addView(weg);
        i.addView(o);
        LinearLayout t = u.reihe();
        t.addView(u.taste("An PC senden", true, v -> anPc()), new LinearLayout.LayoutParams(0, -2, 1.1f));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMarginStart(u.dp(10));
        t.addView(u.taste("Auf USB-Stick", false, v -> aufStick()), p);
        i.addView(t);
        unten.addView(i);
        alles.addView(unten);
        leiste = Bau.leiste(this, false);
        alles.addView(leiste);

        buehne = new FrameLayout(this);
        buehne.setBackgroundColor(Color.WHITE);
        buehne.addView(alles);
        setContentView(buehne);
        getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController w = getWindow().getInsetsController();
        int hell = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (w != null) w.setSystemBarsAppearance(hell, hell);
        buehne.setOnApplyWindowInsetsListener((v, x) -> {
            Insets s = x.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), k = x.getInsets(WindowInsets.Type.ime());
            v.setPadding(s.left, s.top, s.right, Math.max(s.bottom, k.bottom));
            return WindowInsets.CONSUMED;
        });
        spalten();
        oeffne(0);
        zeigeUpdate();
        Updater.anzeige = this::zeigeUpdate;
        SendeDienst.anzeige = this::zeigeStand;
        Updater.suche(this, true);
        ladeWerbung();
        // Noch als SMS-App eingestellt: gleich dorthin, wo sich das zurückstellen lässt
        if (b == null && SmsCleaner.INSTANCE.isDefault(this)) startActivity(new Intent(this, PutzActivity.class));
    }

    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); spalten(); zeigeWerbung(); }

    private void spalten() {
        int breit = getResources().getConfiguration().screenWidthDp;
        gitter.setNumColumns(kacheln.zeilen ? Math.max(1, breit / 420) : Math.max(3, breit / 130));
    }

    // ---- Übersicht ----

    private boolean hat(String e) { return checkSelfPermission(e) == PackageManager.PERMISSION_GRANTED; }

    /** Nur einzelne Bilder freigegeben (ab Android 14 möglich). */
    private boolean nurTeil() {
        return Build.VERSION.SDK_INT >= 34 && gruppe <= Datei.VIDEO && !hat(gruppe == Datei.FOTO ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_MEDIA_VIDEO) && hat(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    }

    private boolean darf() {
        if (gruppe >= Datei.DOKUMENT) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT < 33) return hat(Manifest.permission.READ_EXTERNAL_STORAGE);
        return nurTeil() || hat(gruppe == Datei.FOTO ? Manifest.permission.READ_MEDIA_IMAGES : gruppe == Datei.VIDEO ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_AUDIO);
    }

    private void frageOrdner() {
        try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
    }

    private void frage() {
        if (gruppe >= Datei.DOKUMENT) {
            frageOrdner();
            return;
        }
        List<String> l = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 33) l.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        else if (gruppe == Datei.MUSIK) l.add(Manifest.permission.READ_MEDIA_AUDIO);
        else { l.add(Manifest.permission.READ_MEDIA_IMAGES); l.add(Manifest.permission.READ_MEDIA_VIDEO); if (Build.VERSION.SDK_INT >= 34) l.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); }
        if (gruppe != Datei.MUSIK) l.add(Manifest.permission.ACCESS_MEDIA_LOCATION);
        gefragt = true;
        requestPermissions(l.toArray(new String[0]), ERLAUBNIS);
    }

    @Override public void onRequestPermissionsResult(int nr, String[] p, int[] e) {
        super.onRequestPermissionsResult(nr, p, e);
        if (nr != ERLAUBNIS) return;
        // Nach zweimal Nein fragt Android nicht mehr, dann hilft nur die Einstellung.
        boolean nurOrt = p.length == 1 && p[0].equals(Manifest.permission.ACCESS_MEDIA_LOCATION) && !hat(p[0]);
        if (nurOrt) gefragt = true;
        if ((nurOrt || !darf()) && p.length > 0 && !shouldShowRequestPermissionRationale(p[0]) && gefragt)
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        lade();
    }

    private void oeffne(int nr) {
        gruppe = nr;
        for (int i = 0; i < 5; i++) {
            boolean an = i == nr;
            int f = getColor(an ? android.R.color.white : R.color.text);
            reiter[i].setBackground(u.flaeche(getColor(an ? R.color.marke : R.color.hell), 14, 0));
            ((ImageView) reiter[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(f));
            ((TextView) reiter[i].getChildAt(1)).setTextColor(f);
            reiter[i].setSelected(an);
        }
        kacheln.liste = new ArrayList<>();
        kacheln.zeilen = nr == Datei.MUSIK || nr == Datei.DOKUMENT;
        gitter.setAdapter(kacheln); // räumt die Kacheln der anderen Ansicht weg
        spalten();
        lade();
    }

    private void lade() {
        int nr = ++ladung, g = gruppe;
        auffrischen();
        sammleGesicherte();
        // Immer da, sobald Dateien zu sehen sind, auch wenn noch nichts gesichert ist
        raeumen.setVisibility(darf() ? View.VISIBLE : View.GONE);
        if (!darf()) {
            String[] warum = {"Damit du deine Fotos hier siehst und auswählen kannst, braucht die App deine Erlaubnis.", "Damit du deine Videos hier siehst und auswählen kannst, braucht die App deine Erlaubnis.",
                    "Damit du deine Musik hier siehst und auswählen kannst, braucht die App deine Erlaubnis.",
                    "Für Dokumente verlangt Android eine eigene Freigabe. Schalte auf der nächsten Seite „Zugriff auf alle Dateien“ ein und geh zurück.",
                    "Für Bilder und Dateien aus WhatsApp verlangt Android eine eigene Freigabe. Schalte auf der nächsten Seite „Zugriff auf alle Dateien“ ein und geh zurück."};
            hinweis(BILDER[g], NAMEN[g] + " anzeigen", warum[g] + " Es wird nichts übertragen, was du nicht auswählst.", "Erlauben", v -> frage());
            return;
        }
        if (kacheln.liste.isEmpty()) {
            leer.removeAllViews();
            leer.addView(new ProgressBar(this), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            leer.setVisibility(View.VISIBLE);
        }
        hinten.execute(() -> {
            List<Datei> l = Sammlung.lade(this, g);
            runOnUiThread(() -> {
                if (nr != ladung || isDestroyed()) return;
                kacheln.liste = l;
                if (l.isEmpty()) hinweis(BILDER[g], "Nichts gefunden", g == Sammlung.WHATSAPP ? "Auf diesem Handy liegen keine Dateien aus WhatsApp." : "Auf diesem Handy gibt es hier noch nichts.", nurTeil() ? "Mehr freigeben" : null, v -> frage());
                else leer.setVisibility(View.GONE);
                auffrischen();
            });
        });
    }

    private void hinweis(int bild, String titel, String text, String taste, View.OnClickListener l) {
        LinearLayout h = u.senkrecht();
        h.setGravity(Gravity.CENTER);
        h.setPadding(u.dp(28), u.dp(16), u.dp(28), u.dp(16));
        h.addView(u.bild(bild, R.color.marke), new LinearLayout.LayoutParams(u.dp(56), u.dp(56)));
        TextView t = u.text(titel, 24, true, R.color.text), x = u.absatz(text, 20);
        t.setPadding(0, u.dp(12), 0, 0);
        t.setGravity(Gravity.CENTER);
        x.setGravity(Gravity.CENTER);
        h.addView(t);
        h.addView(x);
        if (taste != null) h.addView(u.taste(taste, true, l), new LinearLayout.LayoutParams(-2, -2));
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(h);
        leer.removeAllViews();
        leer.addView(s);
        leer.setVisibility(View.VISIBLE);
    }

    private void tippe(Datei d) {
        if (!wahl.remove(d)) wahl.add(d);
        auffrischen();
    }

    private void alle() {
        if (nurTeil() && kacheln.liste.isEmpty()) return;
        if (wahl.containsAll(kacheln.liste)) wahl.removeAll(new LinkedHashSet<>(kacheln.liste)); else wahl.addAll(kacheln.liste);
        auffrischen();
    }

    // ---- Gesicherte Dateien ----

    /** Sucht in allen Bereichen, was schon übertragen ist und noch auf dem Handy liegt. */
    private void sammleGesicherte() {
        int nr = ++gesichertLadung;
        netz.execute(() -> {
            Set<Datei> m = new LinkedHashSet<>(), o = new LinkedHashSet<>(); // WhatsApp-Bilder stehen auch unter Fotos
            if (!Gesichert.leer(this)) for (int g = 0; g < 5; g++) for (Datei d : Sammlung.lade(this, g)) if (Gesichert.ist(this, d)) (Gesichert.darfWeg(this, d) ? m : o).add(d);
            o.removeAll(m);
            List<Datei> l = new ArrayList<>(m);
            l.sort((a, b) -> Long.compare(b.datum, a.datum));
            runOnUiThread(() -> {
                if (nr != gesichertLadung || isDestroyed()) return;
                gesichert = l;
                gesichertFertig = true;
                ohneOrt = o.size();
                gesichertWahl.retainAll(m);
                raeumText.setText(l.isEmpty() ? "Gesicherte Dateien" : gesicherte(l.size()) + ", " + Kacheln.groesse(summe(l)));
                if (gesichertStand != null) gesichertStand.run();
            });
        });
    }

    private static String gesicherte(int n) { return n == 1 ? "1 gesicherte Datei" : n + " gesicherte Dateien"; }

    private static long summe(Iterable<Datei> l) { long g = 0; for (Datei d : l) g += d.groesse; return g; }

    private void oeffneGesicherte() { gesichertWahl.clear(); gesichertOben = 0; zeigeGesicherte(); sammleGesicherte(); }

    /** Übersicht über alles Gesicherte: ansehen, auswählen, vom Handy löschen. */
    private void zeigeGesicherte() {
        LinearLayout s = u.senkrecht();
        s.setBackgroundColor(Color.WHITE);
        LinearLayout k = u.reihe();
        k.setPadding(u.dp(6), u.dp(6), u.dp(16), u.dp(6));
        k.addView(u.bildtaste(R.drawable.i_zurueck, "Zurück", v -> onBackPressed()));
        TextView t = u.text("Gesicherte Dateien", 20, true, R.color.text);
        t.setPadding(u.dp(6), 0, 0, 0);
        k.addView(t);
        s.addView(k);

        LinearLayout z = u.reihe();
        z.setPadding(u.dp(16), 0, u.dp(8), 0);
        TextView menge = u.text("", 14, false, R.color.leise), alle = u.text("", 15, true, R.color.marke);
        z.addView(menge, new LinearLayout.LayoutParams(0, -2, 1));
        alle.setGravity(Gravity.CENTER);
        alle.setMinHeight(u.dp(48));
        alle.setPadding(u.dp(10), 0, u.dp(10), 0);
        z.addView(alle);
        s.addView(z);

        // Sagt, was hier fehlt und warum, statt es still wegzulassen
        TextView fehlt = u.absatz("", 6), freigeben = u.taste("", false, null);
        fehlt.setPadding(u.dp(16), 0, u.dp(16), 0);
        s.addView(fehlt);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(u.dp(16), u.dp(4), u.dp(16), u.dp(10));
        s.addView(freigeben, fp);

        GridView g = new GridView(this);
        g.setSelector(android.R.color.transparent);
        g.setVerticalSpacing(u.dp(8));
        g.setHorizontalSpacing(u.dp(8));
        g.setPadding(u.dp(12), 0, u.dp(12), u.dp(12));
        g.setClipToPadding(false);
        g.setFastScrollEnabled(true);
        g.setNumColumns(Math.max(3, getResources().getConfiguration().screenWidthDp / 130));
        java.util.function.Consumer<Datei> tippen = d -> { if (!gesichertWahl.remove(d)) gesichertWahl.add(d); if (gesichertStand != null) gesichertStand.run(); };
        Kacheln[] a = new Kacheln[1];
        a[0] = new Kacheln(this, u, gesichertWahl, tippen, nr -> { gesichertOben = g.getFirstVisiblePosition(); zeigeGross(a[0].liste, nr, gesichertWahl, tippen, this::gesicherteWieder); });
        g.setAdapter(a[0]);
        s.addView(g, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView nichts = u.absatz("", 20);
        nichts.setPadding(u.dp(20), u.dp(8), u.dp(20), 0);
        s.addView(nichts, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout f = u.senkrecht();
        f.setPadding(u.dp(16), u.dp(10), u.dp(16), u.dp(12));
        TextView zahl = u.text("", 16, true, R.color.text), weg = u.taste("Vom Handy löschen", true, v -> { zuLoeschen = new ArrayList<>(gesichertWahl); loesche(); });
        zahl.setPadding(0, 0, 0, u.dp(8));
        f.addView(zahl);
        f.addView(weg);
        s.addView(f);

        alle.setOnClickListener(v -> { if (gesichertWahl.size() == gesichert.size()) gesichertWahl.clear(); else gesichertWahl.addAll(gesichert); gesichertStand.run(); });
        Runnable stand = () -> {
            a[0].liste = gesichert;
            a[0].notifyDataSetChanged();
            boolean leer = gesichert.isEmpty(), wahlLeer = gesichertWahl.isEmpty();
            menge.setText(leer ? "" : gesicherte(gesichert.size()) + ", " + Kacheln.groesse(summe(gesichert)));
            alle.setText(!leer && gesichertWahl.size() == gesichert.size() ? "Nichts auswählen" : "Alles auswählen");
            alle.setVisibility(leer ? View.INVISIBLE : View.VISIBLE);
            g.setVisibility(leer ? View.GONE : View.VISIBLE);
            nichts.setVisibility(leer ? View.VISIBLE : View.GONE);
            zahl.setText(wahlLeer ? "Nichts ausgewählt" : dateien(gesichertWahl.size()) + ", " + Kacheln.groesse(summe(gesichertWahl)));
            weg.setEnabled(!wahlLeer);
            weg.setAlpha(wahlLeer ? .4f : 1);
            f.setVisibility(leer ? View.GONE : View.VISIBLE);
            boolean ortFehlt = ohneOrt > 0 && !hat(Manifest.permission.ACCESS_MEDIA_LOCATION), ordnerFehlt = !Environment.isExternalStorageManager();
            String x = ohneOrt == 0 ? "" : (ohneOrt == 1 ? "1 gesichertes Foto fehlt hier" : ohneOrt + " gesicherte Fotos und Videos fehlen hier") + (ortFehlt ? ", weil die App den Aufnahmeort nicht lesen darf." : ", weil der Aufnahmeort nicht mitgesichert wurde. Sende sie noch einmal, dann stehen sie auch hier.");
            if (!ortFehlt && ordnerFehlt) x += (x.isEmpty() ? "" : "\n") + "Dokumente und WhatsApp fehlen hier, bis du den Zugriff auf alle Dateien erlaubst.";
            nichts.setText(gesichertFertig ? "Hier siehst du nur, was du mit dieser App gesichert hast und was noch auf dem Handy liegt. Im Moment ist nichts da. Was du mit einer anderen App oder per Kabel kopiert hast, erkennt sie nicht." : "Gesicherte Dateien werden gesucht …");
            fehlt.setText(x);
            fehlt.setVisibility(x.isEmpty() ? View.GONE : View.VISIBLE);
            freigeben.setText(ortFehlt ? "Aufnahmeort erlauben" : "Zugriff erlauben");
            freigeben.setVisibility(ortFehlt || ordnerFehlt ? View.VISIBLE : View.GONE);
            freigeben.setOnClickListener(v -> { if (ortFehlt) requestPermissions(new String[]{Manifest.permission.ACCESS_MEDIA_LOCATION}, ERLAUBNIS); else frageOrdner(); });
        };
        lege(s, () -> gesichertStand = null);
        gesichertStand = stand;
        stand.run();
        g.setSelection(gesichertOben);
    }

    private void gesicherteWieder() { buehne.post(() -> { if (oben == null && !isDestroyed()) zeigeGesicherte(); }); }

    private static String dateien(int n) { return n == 1 ? "1 Datei" : n + " Dateien"; }

    private void auffrischen() {
        kacheln.notifyDataSetChanged();
        int n = kacheln.liste.size();
        unterzeile.setText(n == 0 ? "" : dateien(n) + (nurTeil() ? " freigegeben" : " zum Antippen"));
        alleTaste.setText(n > 0 && wahl.containsAll(kacheln.liste) ? "Keine auswählen" : "Alle auswählen");
        alleTaste.setVisibility(n == 0 ? View.INVISIBLE : View.VISIBLE);
        long g = 0;
        for (Datei d : wahl) g += d.groesse;
        zahl.setText(dateien(wahl.size()) + ", " + Kacheln.groesse(g));
        unten.setVisibility(wahl.isEmpty() ? View.GONE : View.VISIBLE);
        leiste.setVisibility(wahl.isEmpty() ? View.VISIBLE : View.GONE);
        zeigeWerbung();
    }

    // ---- Ebenen über der Übersicht ----

    private void lege(View v, Runnable zu) {
        schliesse();
        v.setClickable(true);
        oben = v;
        obenZu = zu;
        buehne.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    private void schliesse() {
        if (oben == null) return;
        Runnable r = obenZu;
        buehne.removeView(oben);
        oben = null;
        obenZu = null;
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(buehne.getWindowToken(), 0);
        if (r != null) r.run();
    }

    /** Eine Seite mit Zurück-Pfeil und Titel. Liefert den Bereich für den Inhalt. */
    private LinearLayout seite(String titel, Runnable zu) {
        LinearLayout l = u.senkrecht();
        l.setBackgroundColor(Color.WHITE);
        LinearLayout k = u.reihe();
        k.setPadding(u.dp(6), u.dp(6), u.dp(16), u.dp(6));
        k.addView(u.bildtaste(R.drawable.i_zurueck, "Zurück", v -> onBackPressed()));
        TextView t = u.text(titel, 20, true, R.color.text);
        t.setPadding(u.dp(6), 0, 0, 0);
        k.addView(t);
        l.addView(k);
        ScrollView s = new ScrollView(this);
        LinearLayout i = u.senkrecht();
        i.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(28));
        s.addView(i);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        lege(l, zu);
        return i;
    }

    // ---- Große Ansicht ----

    private void zeigeGross(List<Datei> l, int nr, Set<Datei> wahl, java.util.function.Consumer<Datei> tippen, Runnable danach) {
        if (nr < 0 || nr >= l.size()) return;
        Datei d = l.get(nr);
        LinearLayout s = u.senkrecht();
        s.setBackgroundColor(Color.WHITE);
        LinearLayout k = u.reihe();
        k.setPadding(u.dp(6), u.dp(6), u.dp(12), u.dp(6));
        k.addView(u.bildtaste(R.drawable.i_zurueck, "Zurück", v -> onBackPressed()));
        LinearLayout n = u.senkrecht();
        n.setPadding(u.dp(6), 0, 0, 0);
        TextView t = u.text(d.name, 16, true, R.color.text);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        n.addView(t);
        n.addView(u.text(Kacheln.groesse(d.groesse) + ", " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, java.util.Locale.GERMANY).format(new java.util.Date(d.datum)) + ", " + d.ordner, 14, false, R.color.leise));
        k.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        s.addView(k);

        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(getColor(R.color.hell));
        VideoView film = null;
        if (d.art == Datei.VIDEO || d.art == Datei.MUSIK) {
            if (d.art == Datei.MUSIK) f.addView(u.bild(R.drawable.i_musik, R.color.leise), new FrameLayout.LayoutParams(u.dp(96), u.dp(96), Gravity.CENTER));
            film = new VideoView(this);
            MediaController c = new MediaController(this);
            c.setAnchorView(film);
            film.setMediaController(c);
            if (d.uri != null) film.setVideoURI(d.uri); else film.setVideoPath(d.pfad.getPath());
            film.setOnErrorListener((m, a, b) -> { hinweisIn(f, "Lässt sich hier nicht abspielen, aber trotzdem übertragen."); return true; });
            VideoView v = film;
            film.setOnPreparedListener(m -> { if (d.art == Datei.VIDEO) v.start(); if (sichtbar) c.show(3000); });
            if (d.art == Datei.MUSIK) film.setBackgroundColor(Color.TRANSPARENT);
            f.addView(film, new FrameLayout.LayoutParams(-1, d.art == Datei.MUSIK ? u.dp(1) : -2, d.art == Datei.MUSIK ? Gravity.BOTTOM : Gravity.CENTER));
            if (d.art == Datei.MUSIK) {
                TextView p = u.taste("Anhören", true, null);
                p.setOnClickListener(x -> { if (v.isPlaying()) { v.pause(); p.setText("Anhören"); } else { v.start(); p.setText("Anhalten"); } });
                FrameLayout.LayoutParams g = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
                g.topMargin = u.dp(100);
                f.addView(p, g);
            }
        } else {
            ImageView b = new ImageView(this);
            b.setContentDescription(d.name);
            f.addView(b, new FrameLayout.LayoutParams(-1, -1));
            ProgressBar w = new ProgressBar(this);
            f.addView(w, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            Vorschau.gross(this, d, x -> { f.removeView(w); if (x != null) b.setImageBitmap(x); else hinweisIn(f, "Für diese Datei gibt es keine Vorschau. Übertragen kannst du sie trotzdem."); });
        }
        s.addView(f, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout r = u.reihe();
        r.setPadding(u.dp(10), u.dp(10), u.dp(10), u.dp(12));
        ImageView vor = u.bildtaste(R.drawable.i_zurueck, "Vorherige Datei", v -> zeigeGross(l, nr - 1, wahl, tippen, danach)), nach = u.bildtaste(R.drawable.i_weiter, "Nächste Datei", v -> zeigeGross(l, nr + 1, wahl, tippen, danach));
        vor.setVisibility(nr > 0 ? View.VISIBLE : View.INVISIBLE);
        nach.setVisibility(nr < l.size() - 1 ? View.VISIBLE : View.INVISIBLE);
        TextView w = u.taste("", true, null);
        Runnable stand = () -> { boolean an = wahl.contains(d); w.setText(an ? "Ausgewählt, wieder aufheben" : "Auswählen"); w.setTextColor(an ? getColor(R.color.marke) : Color.WHITE); w.setBackground(u.flaeche(an ? Color.WHITE : getColor(R.color.marke), 16, getColor(R.color.marke))); };
        stand.run();
        w.setOnClickListener(v -> { tippen.accept(d); stand.run(); });
        r.addView(vor);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(u.dp(8), 0, u.dp(8), 0);
        r.addView(w, p);
        r.addView(nach);
        s.addView(r);
        VideoView v = film;
        lege(s, () -> { if (v != null) v.stopPlayback(); if (danach != null) danach.run(); });
    }

    private void hinweisIn(FrameLayout f, String s) {
        TextView t = u.absatz(s, 6);
        t.setGravity(Gravity.CENTER);
        t.setPadding(u.dp(32), 0, u.dp(32), 0);
        f.removeAllViews();
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    }

    // ---- An den PC ----

    private void anPc() {
        if (SendeDienst.laeuft()) { zeigeStand(true); return; }
        Pc p = Pc.gespeichert(this);
        if (p == null) verbinden(); else sende(null, p.name);
    }

    private void verbinden() {
        LinearLayout l = seite("Mit PC verbinden", null);
        l.addView(u.absatz("Öffne auf dem PC das Programm Rundumheld, klick auf „Daten vom Handy“ und dann auf „Empfang einschalten“. Handy und PC müssen im selben WLAN sein.", 14));
        LinearLayout funde = u.senkrecht();
        l.addView(funde);
        suche(funde);
        l.addView(u.luft(22));
        l.addView(u.zeile("Rundumheld für den PC holen", v -> web(HAUS + "/software/#rundumheld")));
    }

    private void suche(LinearLayout l) {
        l.removeAllViews();
        LinearLayout r = u.reihe();
        r.addView(new ProgressBar(this), new LinearLayout.LayoutParams(u.dp(28), u.dp(28)));
        TextView t = u.text("Suche nach deinem PC …", 16, true, R.color.text);
        t.setPadding(u.dp(12), u.dp(12), 0, u.dp(12));
        r.addView(t);
        l.addView(r);
        netz.execute(() -> {
            List<Pc.Fund> f = Pc.suche(this);
            runOnUiThread(() -> {
                if (!l.isAttachedToWindow()) return;
                l.removeAllViews();
                l.addView(u.text(f.isEmpty() ? "Kein PC gefunden" : f.size() == 1 ? "Gefunden" : "Welcher PC ist es?", 18, true, R.color.text));
                if (f.isEmpty()) l.addView(u.absatz("Ist der Empfang auf dem PC eingeschaltet und das WLAN dasselbe?", 6));
                for (Pc.Fund x : f) {
                    l.addView(u.luft(10));
                    TextView k = u.taste(x.name, f.size() == 1, v -> code(x.name, x.adresse, x.port));
                    l.addView(k);
                }
                l.addView(u.luft(10));
                l.addView(u.taste("Noch einmal suchen", f.isEmpty(), v -> suche(l)));
                l.addView(u.luft(10));
                l.addView(u.taste("Adresse selbst eingeben", false, v -> code(null, null, Pc.PORT)));
            });
        });
    }

    private EditText feld(String was, String muster, int art) {
        EditText e = new EditText(this);
        e.setHint(muster);
        e.setContentDescription(was);
        e.setInputType(art);
        e.setTextSize(20);
        e.setSingleLine();
        e.setTextColor(getColor(R.color.text));
        e.setHintTextColor(0xFF8A7B78);
        e.setMinHeight(u.dp(56));
        e.setPadding(u.dp(16), 0, u.dp(16), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(u.dp(14));
        g.setColor(Color.WHITE);
        g.setStroke(u.dp(2), getColor(R.color.leise));
        e.setBackground(g);
        return e;
    }

    private void code(String name, String adresse, int port) {
        LinearLayout l = seite(name == null ? "Adresse und Code" : name, this::verbindenWieder);
        EditText a = feld("Adresse des PCs", "z. B. 192.168.178.24", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (name == null) {
            l.addView(u.absatz("Adresse und Code stehen in Rundumheld unter „Daten vom Handy“.", 10));
            l.addView(a);
            l.addView(u.luft(12));
        } else l.addView(u.absatz("Gib den Code ein, den Rundumheld auf dem PC anzeigt. Das ist nur beim ersten Mal nötig.", 10));
        EditText c = feld("Code vom PC", "XXXXX-XXXXX", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        c.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(14)});
        c.setLetterSpacing(.12f);
        l.addView(c);
        TextView f = u.text("", 15, true, R.color.fehler);
        f.setPadding(0, u.dp(10), 0, u.dp(10));
        l.addView(f);
        TextView t = u.taste("Verbinden", true, null);
        t.setOnClickListener(v -> {
            String ziel = adresse != null ? adresse : a.getText().toString().trim(), code = c.getText().toString();
            if (!ziel.matches("[0-9A-Za-z.-]+")) { f.setText("Bitte die Adresse vom PC eingeben."); return; }
            if (code.replaceAll("[^A-Za-z0-9]", "").length() != 10) { f.setText("Der Code hat zehn Zeichen."); return; }
            t.setEnabled(false);
            t.setText("Verbinde …");
            f.setText("");
            netz.execute(() -> {
                try {
                    Pc p = Pc.verbinde(getApplicationContext(), ziel, port, code);
                    runOnUiThread(() -> { if (!c.isAttachedToWindow()) return; obenZu = null; if (wahl.isEmpty()) { schliesse(); hinweisKurz("Verbunden mit " + p.name); } else sende(null, p.name); });
                } catch (IOException e) {
                    String s = e instanceof Pc.Fehler ? e.getMessage() : "Der PC ist nicht erreichbar. Ist der Empfang eingeschaltet?";
                    runOnUiThread(() -> { f.setText(s); t.setEnabled(true); t.setText("Verbinden"); });
                }
            });
        });
        l.addView(t);
        View erst = name == null ? a : c;
        erst.requestFocus();
        erst.post(() -> getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(erst, 0));
    }

    private void verbindenWieder() { buehne.post(() -> { if (oben == null && !isDestroyed()) verbinden(); }); }

    private void hinweisKurz(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); }

    // ---- Auf USB-Stick oder SD-Karte ----

    private void aufStick() {
        if (SendeDienst.laeuft()) { zeigeStand(true); return; }
        LinearLayout l = seite("USB-Stick oder SD-Karte", null);
        List<StorageVolume> da = new ArrayList<>();
        for (StorageVolume v : getSystemService(StorageManager.class).getStorageVolumes()) if (v.isRemovable() && Environment.MEDIA_MOUNTED.equals(v.getState())) da.add(v);
        if (da.isEmpty()) {
            l.addView(u.absatz("Steck den USB-Stick oder die SD-Karte ein. Für einen großen USB-Stecker brauchst du einen Adapter.", 14));
            l.addView(u.taste("Noch einmal nachsehen", true, v -> aufStick()));
            l.addView(u.luft(10));
            l.addView(u.taste("Anderen Ort wählen", false, v -> waehleOrdner(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))));
            return;
        }
        l.addView(u.absatz("Auf der nächsten Seite wählst du den Ordner aus:", 4));
        String[] s = {"1.  Tippe auf „Neuer Ordner“ und nenn ihn zum Beispiel „Handy“.", "2.  Tippe unten auf „Diesen Ordner verwenden“.", "3.  Bestätige mit „Zulassen“."};
        for (String x : s) { TextView t = u.text(x, 16, true, R.color.text); t.setPadding(0, u.dp(5), 0, u.dp(5)); l.addView(t); }
        l.addView(u.luft(16));
        for (StorageVolume v : da) { l.addView(u.taste(v.getDescription(this) + " öffnen", true, x -> waehleOrdner(v.createOpenDocumentTreeIntent()))); l.addView(u.luft(10)); }
    }

    private void waehleOrdner(Intent i) {
        try { startActivityForResult(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION), ORDNER); }
        catch (ActivityNotFoundException e) { hinweisKurz("Dieses Handy kann keinen Ordner auswählen."); }
    }

    @Override protected void onActivityResult(int nr, int e, Intent i) {
        super.onActivityResult(nr, e, i);
        if (nr == ORDNER && e == RESULT_OK && i != null && i.getData() != null) {
            Uri z = i.getData();
            String ort = DocumentsContract.getTreeDocumentId(z);
            if (ort.startsWith("primary:")) {
                new AlertDialog.Builder(this).setTitle("Das ist der Speicher vom Handy").setMessage("Dort wären die Dateien nur doppelt auf demselben Gerät. Wähle den USB-Stick oder die SD-Karte aus.")
                        .setPositiveButton("Neu wählen", (d, w) -> aufStick()).setNegativeButton("Trotzdem kopieren", (d, w) -> sende(z, "diesen Ordner")).show();
            } else sende(z, "den Speicher");
        } else if (nr == LOESCHEN) {
            if (e == RESULT_OK) { zuLoeschen.removeAll(new LinkedHashSet<>(imDialog)); imDialog.forEach(wahl::remove); entfernt(imDialog.size());
                // Android fragt höchstens für 1000 Dateien auf einmal.
                List<Datei> rest = new ArrayList<>();
                for (Datei d : zuLoeschen) if (d.uri != null) rest.add(d);
                if (!rest.isEmpty()) loescheMedien(rest);
            } else hinweisKurz("Es wurde nichts gelöscht.");
        }
    }

    // ---- Übertragung ----

    private void sende(Uri baum, String ziel) {
        if (wahl.isEmpty() || SendeDienst.laeuft()) return;
        if (Build.VERSION.SDK_INT >= 33 && !hat(Manifest.permission.POST_NOTIFICATIONS) && !Updater.werte(this).getBoolean("gemeldet", false)) {
            Updater.werte(this).edit().putBoolean("gemeldet", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, MELDUNG);
        }
        SendeDienst.starte(this, new SendeDienst.Auftrag(new ArrayList<>(wahl), baum, ziel));
        zeigeStand(true);
    }

    private void zeigeStand() { zeigeStand(false); }

    private void zeigeStand(boolean oeffnen) {
        SendeDienst.Auftrag a = SendeDienst.jetzt;
        if (a == null || isDestroyed()) return;
        boolean offen = gezeigt == a && oben != null && "stand".equals(oben.getTag());
        if (!offen && !oeffnen) return;
        if (!a.ende) {
            LinearLayout l;
            if (offen) l = (LinearLayout) ((ScrollView) ((LinearLayout) oben).getChildAt(1)).getChildAt(0);
            else {
                l = seite("Übertragung", null);
                oben.setTag("stand");
                gezeigt = a;
                l.addView(u.text("", 26, true, R.color.text));
                ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                p.setProgressTintList(ColorStateList.valueOf(getColor(R.color.marke)));
                l.addView(p, new LinearLayout.LayoutParams(-1, u.dp(28)));
                l.addView(u.absatz("", 6));
                l.addView(u.absatz("Du kannst das Handy weglegen, es geht im Hintergrund weiter. Lass " + (a.baum == null ? "den PC eingeschaltet." : "den Speicher eingesteckt."), 18));
                l.addView(u.taste("Abbrechen", false, v -> a.stopp = true));
            }
            ((TextView) l.getChildAt(0)).setText(a.prozent() + " %");
            ((ProgressBar) l.getChildAt(1)).setProgress(a.prozent());
            ((TextView) l.getChildAt(2)).setText("Datei " + Math.min(a.nr + 1, a.dateien.size()) + " von " + a.dateien.size() + " auf " + (a.ziel.startsWith("d") && a.baum != null ? a.ziel : "„" + a.ziel + "“"));
            return;
        }
        List<Datei> gut;
        List<String> fehler;
        synchronized (a) { gut = new ArrayList<>(a.gut); fehler = new ArrayList<>(a.fehler); }
        int da = a.nr - fehler.size();
        // Übertragenes nicht noch einmal schicken, der Rest bleibt ausgewählt.
        for (Datei d : a.dateien) if (Gesichert.ist(this, d)) wahl.remove(d);
        auffrischen();
        sammleGesicherte();
        LinearLayout l = seite("Übertragung", () -> { if (SendeDienst.jetzt == a) SendeDienst.jetzt = null; });
        oben.setTag("fertig");
        zuLoeschen = gut;
        boolean alles = a.abbruch == null && fehler.isEmpty();
        LinearLayout r = u.reihe();
        ImageView h = u.bild(alles ? R.drawable.i_haken : R.drawable.i_pc, R.color.gut);
        if (alles) r.addView(h, new LinearLayout.LayoutParams(u.dp(36), u.dp(36)));
        TextView t = u.text(alles ? "Alles gesichert" : da == 0 ? "Nichts übertragen" : "Nicht alles übertragen", 26, true, R.color.text);
        t.setPadding(alles ? u.dp(8) : 0, 0, 0, 0);
        r.addView(t);
        l.addView(r);
        if (da > 0) l.addView(u.absatz(dateien(da) + (da == 1 ? " ist" : " sind") + " angekommen und geprüft. " + (a.baum == null ? "Auf dem PC findest du sie in Rundumheld unter „Daten vom Handy“." : "Du kannst den Speicher jetzt sicher entfernen."), 8));
        if (a.abbruch != null) l.addView(u.absatz(a.abbruch, 8));
        if (!fehler.isEmpty()) l.addView(u.absatz(String.join("\n", fehler.subList(0, Math.min(8, fehler.size()))) + (fehler.size() > 8 ? "\nund " + (fehler.size() - 8) + " weitere" : ""), 8));
        l.addView(u.luft(10));
        if (!alles && !wahl.isEmpty()) {
            l.addView(u.taste("Rest noch einmal senden", true, v -> { schliesse(); if (a.baum == null) anPc(); else aufStick(); }));
            l.addView(u.luft(10));
        }
        l.addView(u.taste("Fertig", alles, v -> schliesse()));
        if (!gut.isEmpty()) {
            l.addView(u.luft(28));
            l.addView(u.text("Platz auf dem Handy schaffen", 20, true, R.color.text));
            long g = 0;
            for (Datei d : gut) g += d.groesse;
            l.addView(u.absatz("Du kannst die gesicherten Dateien jetzt vom Handy löschen (" + Kacheln.groesse(g) + "). Schau vorher am Ziel nach, ob alles da ist." + (gut.size() < da ? " Fotos ohne Freigabe für den Aufnahmeort bleiben hier, damit keine Angaben verloren gehen." : ""), 12));
            l.addView(u.taste(gut.size() == 1 ? "1 Datei vom Handy löschen" : dateien(gut.size()) + " vom Handy löschen", false, v -> loesche()));
        }
    }

    // ---- Vom Handy löschen ----

    private void loesche() {
        if (zuLoeschen.size() > 100) hinweisKurz("Einen Moment, " + dateien(zuLoeschen.size()) + " werden geprüft.");
        List<Datei> alle = new ArrayList<>(zuLoeschen);
        netz.execute(() -> {
            List<Datei> medien = new ArrayList<>(), ordner = new ArrayList<>();
            // Seit der Übertragung geänderte Dateien bleiben da.
            for (Datei d : alle) if (d.unveraendert(this)) (d.uri != null ? medien : ordner).add(d);
            runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) frageLoeschen(medien, ordner); });
        });
    }

    private void frageLoeschen(List<Datei> medien, List<Datei> ordner) {
        zuLoeschen = new ArrayList<>(medien);
        zuLoeschen.addAll(ordner);
        if (medien.isEmpty() && ordner.isEmpty()) { hinweisKurz("Hier gibt es nichts mehr zu löschen."); return; }
        if (!ordner.isEmpty()) {
            new AlertDialog.Builder(this).setTitle(dateien(ordner.size()) + " löschen?").setMessage("Die Dateien sind danach vom Handy weg und nur noch dort, wohin du sie übertragen hast.")
                    .setNegativeButton("Behalten", null).setPositiveButton("Löschen", (x, w) -> {
                        // Tausende Dateien brauchen Zeit, darum nicht im Vordergrund
                        netz.execute(() -> {
                            Set<Datei> weg = new LinkedHashSet<>();
                            List<String> pfade = new ArrayList<>();
                            for (Datei d : ordner) if (d.unveraendert(this) && d.pfad.delete()) { weg.add(d); pfade.add(d.pfad.getPath()); }
                            for (int i = 0; i < pfade.size(); i += 500) android.media.MediaScannerConnection.scanFile(getApplicationContext(), pfade.subList(i, Math.min(i + 500, pfade.size())).toArray(new String[0]), null, null);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                zuLoeschen.removeAll(weg);
                                wahl.removeAll(weg);
                                entfernt(weg.size());
                                if (!medien.isEmpty()) loescheMedien(medien);
                            });
                        });
                    }).show();
        } else loescheMedien(medien);
    }

    /** Hier fragt Android selbst noch einmal nach. */
    private void loescheMedien(List<Datei> medien) {
        imDialog = new ArrayList<>(medien.subList(0, Math.min(1000, medien.size())));
        List<Uri> l = new ArrayList<>();
        for (Datei d : imDialog) l.add(d.uri);
        try { startIntentSenderForResult(MediaStore.createDeleteRequest(getContentResolver(), l).getIntentSender(), LOESCHEN, null, 0, 0, 0); }
        catch (IntentSender.SendIntentException | RuntimeException e) { hinweisKurz("Löschen ging nicht."); }
    }

    private void entfernt(int n) {
        hinweisKurz(n == 1 ? "1 Datei vom Handy gelöscht" : dateien(n) + " vom Handy gelöscht");
        if (zuLoeschen.isEmpty() && gesichertStand == null) schliesse();
        lade();
    }

    // ---- Werbung ----

    /** Nur in der Übersicht und nie, während etwas ausgewählt oder übertragen wird. */
    // Vor der Erlaubnis nicht: Das Banner würde den Knopf „Erlauben“ beim Antippen verschieben
    private boolean werbungPasst() { return oben == null && darf() && wahl.isEmpty() && !SendeDienst.laeuft() && getResources().getConfiguration().screenHeightDp >= 600; }

    /** Solange die Höhe fehlt, liegt das Banner einen Punkt hoch in der Seite, damit es sich ausmessen kann. */
    private void zeigeWerbung() {
        if (werbung == null) return;
        if (banner == null) { werbung.setVisibility(View.GONE); return; }
        boolean fertig = werbungHoehe > 0, da = !fertig || werbungPasst();
        werbung.getChildAt(0).setVisibility(fertig ? View.VISIBLE : View.GONE);
        werbung.setVisibility(da ? View.VISIBLE : View.GONE);
        if (fertig && da && !BuildConfig.TEST) anzeige.gesehen();
    }

    private void ladeWerbung() {
        if (BuildConfig.TEST && android.provider.Settings.Global.getInt(getContentResolver(), "ohne_werbung", 0) == 1) return;
        Werbung.hole(w -> {
            if (isFinishing() || isDestroyed()) return;
            Werbung.fenster(this, this::werbungPasst, this::web);
            if (w == null || werbungZu || banner != null) return;
            FrameLayout rahmen = new FrameLayout(this);
            banner = w.ansicht(this, () -> web(w.url), h -> {
                if (banner == null || banner.getLayoutParams() == null) return;
                if (h == 0) { werbung.post(this::schliesseWerbung); return; }
                werbungHoehe = h;
                banner.getLayoutParams().height = Math.max(1, u.dp(h));
                rahmen.getLayoutParams().height = Math.max(1, Math.round(u.dp(h) * KLEIN));
                rahmen.requestLayout();
                banner.requestLayout();
                zeigeWerbung();
            }, this::schliesseWerbung);
            if (banner == null) return;
            anzeige = w;
            banner.setContentDescription(w.titel);
            LinearLayout zeile = u.reihe();
            zeile.setPadding(u.dp(16), 0, u.dp(4), 0);
            zeile.addView(u.text(w.marke, 12, false, R.color.leise), new LinearLayout.LayoutParams(0, -2, 1));
            TextView zu = u.text("Schließen", 14, true, R.color.text);
            zu.setGravity(Gravity.CENTER);
            zu.setMinHeight(u.dp(44));
            zu.setPadding(u.dp(12), 0, u.dp(12), 0);
            zu.setOnClickListener(v -> schliesseWerbung());
            zeile.addView(zu);
            werbung.addView(zeile);
            // Verkleinert, damit von den eigenen Dateien genug zu sehen bleibt.
            int breit = Math.min(getResources().getDisplayMetrics().widthPixels, u.dp(420));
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

    // ---- Einstellungen und Updates ----

    private void web(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException e) { hinweisKurz(url); }
    }

    private void zeigeMehr() {
        LinearLayout l = seite("Einstellungen", () -> updateFeld = null);
        Pc p = Pc.gespeichert(this);
        l.addView(u.text("Dein PC", 20, true, R.color.text));
        l.addView(u.absatz(p == null ? "Noch kein PC verbunden." : "Verbunden mit „" + p.name + "“.", 10));
        l.addView(u.taste(p == null ? "PC verbinden" : "Verbindung trennen", p == null, v -> { if (p == null) verbinden(); else { Pc.vergiss(this); zeigeMehr(); } }));
        l.addView(u.luft(14));
        l.addView(u.zeile("Gesicherte Dateien", v -> oeffneGesicherte()));
        TextView t = u.text("Updates", 20, true, R.color.text);
        t.setPadding(0, u.dp(28), 0, u.dp(6));
        l.addView(t);
        Switch s = new Switch(this);
        s.setText("Automatisch einspielen");
        s.setTextSize(16);
        s.setTypeface(t.getTypeface());
        s.setMinHeight(u.dp(52));
        s.setChecked(Updater.an(this));
        s.setOnCheckedChangeListener((v, an) -> { Updater.werte(this).edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); zeigeUpdate(); });
        l.addView(s, new LinearLayout.LayoutParams(-1, -2));
        updateFeld = u.senkrecht();
        l.addView(updateFeld);
        l.addView(u.luft(20));
        l.addView(u.zeile("Rundumheld für den PC", v -> web(HAUS + "/software/#rundumheld")));
        l.addView(u.zeile("Datenschutz", v -> web(HAUS + "/app-store/rundumheld-mobil-datenschutz/")));
        l.addView(u.zeile("Impressum", v -> web(HAUS + "/impressum/")));
        zeigeUpdate();
    }

    private void zeigeUpdate() {
        Updater.Stand s = Updater.stand;
        band.removeAllViews();
        boolean zeigen = s == Updater.Stand.BEREIT || s == Updater.Stand.LAEDT;
        band.setVisibility(zeigen ? View.VISIBLE : View.GONE);
        if (zeigen) {
            band.addView(u.text(s == Updater.Stand.BEREIT ? "Version " + Updater.version + " ist da" : "Update wird geladen: " + Updater.prozent + " %", 15, true, R.color.text), new LinearLayout.LayoutParams(0, -2, 1));
            if (s == Updater.Stand.BEREIT) { TextView t = u.taste("Einspielen", true, v -> update()); t.setMinHeight(u.dp(44)); band.addView(t); }
        }
        if (updateFeld == null) return;
        updateFeld.removeAllViews();
        updateFeld.addView(u.absatz(s == Updater.Stand.SUCHT ? "Suche nach Updates …" : s == Updater.Stand.AKTUELL ? "Du hast die neueste Version " + BuildConfig.VERSION_NAME + "."
                : s == Updater.Stand.BEREIT ? "Version " + Updater.version + " ist da." : s == Updater.Stand.LAEDT ? "Update wird geladen: " + Updater.prozent + " %"
                : s == Updater.Stand.FEHLER ? Updater.fehler : "Du hast Version " + BuildConfig.VERSION_NAME + ".", 12));
        if (Updater.an(this) && !Updater.darf(this)) {
            updateFeld.addView(u.absatz("Damit Updates automatisch kommen, braucht die App einmal deine Erlaubnis.", 10));
            updateFeld.addView(u.taste("Updates erlauben", true, v -> erlauben()));
            updateFeld.addView(u.luft(10));
        }
        if (s == Updater.Stand.BEREIT) updateFeld.addView(u.taste("Einspielen", true, v -> update()));
        else if (s != Updater.Stand.LAEDT && s != Updater.Stand.SUCHT) updateFeld.addView(u.taste("Nach Updates suchen", false, v -> Updater.suche(this, false)));
    }

    private void update() {
        if (SendeDienst.laeuft()) { hinweisKurz("Erst die Übertragung zu Ende bringen."); return; }
        if (Updater.darf(this)) Updater.installiere(this);
        else { wollteUpdate = true; erlauben(); }
    }

    private void erlauben() {
        try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    // ---- Ablauf ----

    @Override protected void onResume() {
        super.onResume();
        sichtbar = true;
        zeigeUpdate();
        lade();
        if (SendeDienst.jetzt != null && !(oben != null && "fertig".equals(oben.getTag()))) zeigeStand(true);
        if (wollteUpdate) { wollteUpdate = false; if (Updater.darf(this)) Updater.installiere(this); }
    }

    @Override protected void onPause() { sichtbar = false; super.onPause(); }

    @Override protected void onDestroy() {
        schliesseWerbung();
        if (isFinishing()) { Updater.anzeige = null; SendeDienst.anzeige = null; }
        hinten.shutdown();
        netz.shutdown();
        super.onDestroy();
    }

    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (oben != null) schliesse();
        else if (!wahl.isEmpty()) { wahl.clear(); auffrischen(); }
        else super.onBackPressed();
    }
}
