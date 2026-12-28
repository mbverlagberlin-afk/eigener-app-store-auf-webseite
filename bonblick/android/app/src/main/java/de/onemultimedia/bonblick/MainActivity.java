package de.onemultimedia.bonblick;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Einkaufszettel, Kassenbons und Preise. */
public final class MainActivity extends Activity {
    private static final String HAUS = "https://oneberlinmedia.de";
    private static final int KAMERA = 1, AUSWAHL = 2, SICHERN = 3, HOLEN = 4;
    private static final int ZETTEL = 0, BONS = 1, PREISE = 2;
    private static final float KLEIN = .6f;
    private static final DateTimeFormatter KURZ = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMANY), LANG = DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY), MONAT = DateTimeFormatter.ofPattern("MMMM", Locale.GERMANY);
    static volatile boolean sichtbar;
    /** Die Kamera ist offen oder ein Bon noch nicht gespeichert. Dann darf kein Update die App beenden. */
    static volatile boolean beschaeftigt;

    private final ExecutorService hinten = Executors.newSingleThreadExecutor();
    private Bau u;
    private Daten d;
    private FrameLayout buehne, mitte;
    private LinearLayout band, leiste, updateFeld, werbung;
    private WebView banner;
    private Werbung anzeige;
    private int werbungHoehe, bereich, lauf;
    private boolean werbungZu, tastatur, wollteUpdate;
    private int werbungFehler;
    /** Was über den drei Bereichen liegt, zuletzt geöffnet am Ende. */
    private final List<View> oben = new ArrayList<>();
    private final List<Runnable> obenZu = new ArrayList<>();
    private LinearLayout zettelListe, vorschlaege, preisListe, fuss;
    private TextView summe, summeKlein;
    private EditText eingabe;
    private String suchwort = "";

    // Der Bon, der gerade gelesen oder geprüft wird
    private Bon entwurf;
    private ArrayList<String> gelesen = new ArrayList<>();
    private File foto;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        u = new Bau(this);
        d = new Daten(this);
        d.lade();
        LinearLayout alles = u.senkrecht();
        alles.setBackgroundColor(Color.WHITE);

        LinearLayout kopf = u.reihe();
        kopf.setPadding(u.dp(16), u.dp(8), u.dp(8), u.dp(4));
        ImageView symbol = new ImageView(this);
        symbol.setImageResource(R.drawable.symbol);
        kopf.addView(symbol, new LinearLayout.LayoutParams(u.dp(32), u.dp(32)));
        TextView name = u.text("Bonblick", 20, true, R.color.text);
        name.setLetterSpacing(-.03f);
        name.setPadding(u.dp(10), 0, 0, 0);
        kopf.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        kopf.addView(u.bildtaste(R.drawable.i_mehr, "Einstellungen", v -> zeigeMehr()));
        alles.addView(kopf);

        band = u.reihe();
        band.setPadding(u.dp(16), u.dp(8), u.dp(10), u.dp(8));
        band.setBackgroundColor(getColor(R.color.sanft));
        alles.addView(band);
        mitte = new FrameLayout(this);
        alles.addView(mitte, new LinearLayout.LayoutParams(-1, 0, 1));
        werbung = u.senkrecht();
        werbung.setVisibility(View.GONE);
        alles.addView(werbung);
        leiste = u.senkrecht();
        alles.addView(leiste);

        buehne = new FrameLayout(this);
        buehne.setBackgroundColor(Color.WHITE);
        buehne.addView(alles);
        setContentView(buehne);
        buehne.setOnApplyWindowInsetsListener((v, x) -> {
            v.setPadding(x.getSystemWindowInsetLeft(), x.getSystemWindowInsetTop(), x.getSystemWindowInsetRight(), x.getSystemWindowInsetBottom());
            tastatur = x.getSystemWindowInsetBottom() > u.dp(150);
            leiste.setVisibility(tastatur ? View.GONE : View.VISIBLE);
            zeigeWerbung();
            return x.consumeSystemWindowInsets();
        });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        oeffne(b == null ? ZETTEL : b.getInt("bereich"));
        if (b != null) {
            if (b.containsKey("foto")) foto = new File(b.getString("foto"));
            if (b.containsKey("gelesen")) gelesen = b.getStringArrayList("gelesen");
            String e = b.getString("entwurf");
            if (e != null) try { entwurf = Bon.aus(e); pruefeBon(); } catch (JSONException x) { entwurf = null; }
        } else { raeumeFotos(); geteilt(getIntent()); }
        beschaeftigt = entwurf != null || foto != null;
        Updater.anzeige = this::zeigeUpdate;
        zeigeUpdate();
        Updater.suche(this, true);
        ladeWerbung();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("bereich", bereich);
        if (foto != null) b.putString("foto", foto.getPath());
        if (entwurf != null) { b.putString("entwurf", entwurf.json()); b.putStringArrayList("gelesen", gelesen); }
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); geteilt(i); }

    @SuppressWarnings("deprecation")
    private void geteilt(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction()) || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        Uri q = i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (q != null && "content".equals(q.getScheme())) verwirf(() -> lies(Collections.singletonList(q)));
    }

    // ---- Bereiche ----

    private void oeffne(int nr) {
        bereich = nr;
        leiste.removeAllViews();
        leiste.addView(u.linie());
        LinearLayout r = u.reihe();
        String[] namen = {"Zettel", "Bons", "Preise"};
        int[] bilder = {R.drawable.i_zettel, R.drawable.i_bon, R.drawable.i_preise};
        for (int i = 0; i < 3; i++) {
            int ziel = i;
            boolean an = i == nr;
            LinearLayout k = u.senkrecht();
            k.setGravity(Gravity.CENTER);
            k.setMinimumHeight(u.dp(60));
            k.addView(u.bild(bilder[i], an ? R.color.marke : R.color.leise), new LinearLayout.LayoutParams(u.dp(24), u.dp(24)));
            TextView t = u.text(namen[i], 13, true, an ? R.color.marke : R.color.leise);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, u.dp(2), 0, 0);
            k.addView(t);
            k.setContentDescription(namen[i]);
            k.setSelected(an);
            k.setBackground(druck());
            k.setOnClickListener(v -> { if (bereich != ziel) oeffne(ziel); });
            r.addView(k, new LinearLayout.LayoutParams(0, -2, 1));
        }
        leiste.addView(r);
        mitte.removeAllViews();
        zettelListe = vorschlaege = preisListe = null;
        eingabe = null;
        mitte.addView(nr == ZETTEL ? zettel() : nr == BONS ? bons() : preise());
    }

    /** Nach Änderungen: der sichtbare Bereich neu, ohne dass die Liste springt. */
    private void frisch() {
        if (bereich == ZETTEL && zettelListe != null) fuelleZettel();
        else if (bereich == PREISE && preisListe != null) fuellePreise();
        else oeffne(bereich);
    }

    private RippleDrawable druck() { return new RippleDrawable(ColorStateList.valueOf(0x22000000), null, new ColorDrawable(Color.WHITE)); }
    private LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(0, -2, 1); }

    private View rollbar(LinearLayout inhalt) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.setClipToPadding(false);
        inhalt.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(20));
        s.addView(inhalt);
        return s;
    }

    private EditText feld(String hinweis, String text, int art) {
        EditText e = new EditText(this);
        e.setTypeface(getResources().getFont(R.font.onest));
        e.setTextSize(17);
        e.setTextColor(getColor(R.color.text));
        e.setHintTextColor(getColor(R.color.leise));
        e.setHint(hinweis);
        e.setText(text);
        e.setSingleLine();
        e.setInputType(art);
        e.setMinHeight(u.dp(52));
        e.setPadding(u.dp(14), 0, u.dp(14), 0);
        e.setBackground(u.flaeche(Color.WHITE, 14, getColor(R.color.leise)));
        return e;
    }

    private static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, ZAHL = InputType.TYPE_CLASS_PHONE;

    private static void beiEingabe(EditText e, Consumer<String> l) {
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { l.accept(s.toString()); }
        });
    }

    private void tastaturZu() { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(buehne.getWindowToken(), 0); }
    private void sage(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    static String euro(int cent) { return String.format(Locale.GERMANY, "%s%,d,%02d €", cent < 0 ? "−" : "", Math.abs(cent) / 100, Math.abs(cent) % 100); }
    static String zahl(double m) { return m == Math.rint(m) ? String.valueOf((long) m) : String.format(Locale.GERMANY, "%.3f", m).replaceAll("0+$", ""); }
    static String einzelpreis(Daten.Preis p) { return euro(p.cent) + (p.einheit.isEmpty() ? "" : " pro " + p.einheit); }
    private static String datum(long tag, DateTimeFormatter f) { return tag == 0 ? "ohne Datum" : LocalDate.ofEpochDay(tag).format(f); }
    private static String kurzesDatum(long tag) { return datum(tag, tag != 0 && LocalDate.ofEpochDay(tag).getYear() != LocalDate.now().getYear() ? DateTimeFormatter.ofPattern("d.M.yyyy") : KURZ); }

    /** Betrag in Cent oder null. */
    private static Integer cent(String s) {
        Matcher m = Pattern.compile("^\\s*([-−]?)\\s*(\\d{1,5})(?:[.,](\\d{1,2}))?\\s*€?\\s*$").matcher(s);
        if (!m.matches()) return null;
        String n = m.group(3) == null ? "00" : m.group(3).length() == 1 ? m.group(3) + "0" : m.group(3);
        int c = Integer.parseInt(m.group(2)) * 100 + Integer.parseInt(n);
        return m.group(1).isEmpty() ? c : -c;
    }

    private static Double menge(String s) {
        try { double m = Double.parseDouble(s.trim().replace(',', '.')); return m > 0 && m < 1000 ? m : null; } catch (NumberFormatException e) { return null; }
    }

    /** Zeile mit Name, kleiner Zeile darunter und Betrag rechts. */
    private LinearLayout zeile(String oben, String unten, String rechts, View.OnClickListener l) {
        LinearLayout z = u.senkrecht(), r = u.reihe(), t = u.senkrecht();
        r.setMinimumHeight(u.dp(60));
        r.setPadding(0, u.dp(8), 0, u.dp(8));
        t.addView(u.text(oben, 17, false, R.color.text));
        if (!unten.isEmpty()) t.addView(u.text(unten, 14, false, R.color.leise));
        r.addView(t, rest());
        TextView b = u.text(rechts, 17, true, R.color.text);
        b.setPadding(u.dp(10), 0, 0, 0);
        r.addView(b);
        z.addView(r);
        z.addView(u.linie());
        z.setBackground(druck());
        if (l != null) z.setOnClickListener(l);
        return z;
    }

    private TextView ueberschrift(String s) {
        TextView t = u.text(s, 18, true, R.color.text);
        t.setPadding(0, u.dp(20), 0, u.dp(4));
        t.setAccessibilityHeading(true);
        return t;
    }

    private View leer(int bild, String titel, String text) {
        LinearLayout l = u.senkrecht();
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(u.dp(16), u.dp(36), u.dp(16), u.dp(16));
        l.addView(u.bild(bild, R.color.marke), new LinearLayout.LayoutParams(u.dp(48), u.dp(48)));
        TextView t = u.text(titel, 20, true, R.color.text);
        t.setPadding(0, u.dp(14), 0, 0);
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        TextView a = u.absatz(text, 0);
        a.setGravity(Gravity.CENTER);
        l.addView(a);
        return l;
    }

    // ---- Einkaufszettel ----

    private View zettel() {
        LinearLayout alles = u.senkrecht(), l = u.senkrecht(), e = u.reihe();
        eingabe = feld("Was brauchst du?", "", TEXT);
        eingabe.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        eingabe.setOnEditorActionListener((v, a, k) -> { if (k == null || k.getAction() == android.view.KeyEvent.ACTION_DOWN) schreibAuf(null); return true; });
        e.addView(eingabe, rest());
        ImageView plus = u.bildtaste(R.drawable.i_plus, "Auf den Zettel", v -> schreibAuf(null));
        plus.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        plus.setBackground(u.flaeche(getColor(R.color.marke), 14, 0));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(52), u.dp(52));
        p.setMarginStart(u.dp(8));
        e.addView(plus, p);
        e.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(4));
        alles.addView(e);
        vorschlaege = u.senkrecht();
        vorschlaege.setPadding(u.dp(16), 0, u.dp(16), 0);
        alles.addView(vorschlaege);
        beiEingabe(eingabe, s -> schlageVor());

        zettelListe = l;
        alles.addView(rollbar(l), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout t = u.senkrecht();
        fuss = u.reihe();
        fuss.setBackgroundColor(getColor(R.color.sanft));
        fuss.setPadding(u.dp(16), u.dp(8), u.dp(8), u.dp(8));
        fuss.setMinimumHeight(u.dp(60));
        summe = u.text("", 18, true, R.color.text);
        summeKlein = u.text("", 14, false, R.color.leise);
        t.addView(summe);
        t.addView(summeKlein);
        fuss.addView(t, rest());
        fuss.addView(u.bildtaste(R.drawable.i_teilen, "Zettel teilen", v -> teile()));
        alles.addView(fuss);
        fuelleZettel();
        return alles;
    }

    /** „3 Milch“, „3x Milch“ oder „1,5 kg Kartoffeln“ setzt gleich die Menge. */
    private static final Pattern MIT_MENGE = Pattern.compile("^(?:(\\d{1,2})\\s*[xX×]?|(\\d{1,2}(?:[.,]\\d{1,3})?)\\s*[kK][gG])\\s+(?![kK][gG]\\b)(\\p{L}.*)$");

    private void schreibAuf(Daten.Ware w) {
        String s = eingabe.getText().toString().trim();
        double menge = 1;
        String einheit = "";
        Matcher m = MIT_MENGE.matcher(s);
        if (m.matches()) {
            double x = Double.parseDouble((m.group(1) != null ? m.group(1) : m.group(2)).replace(',', '.'));
            if (x > 0) { menge = x; s = m.group(3); if (m.group(2) != null) einheit = "kg"; }
        }
        if (w == null && s.isEmpty()) return;
        d.aufZettel(w == null ? s : w.name, w, menge, einheit);
        eingabe.setText("");
        fuelleZettel();
    }

    private void schlageVor() {
        if (vorschlaege == null) return;
        vorschlaege.removeAllViews();
        String s = eingabe.getText().toString().trim();
        Matcher m = MIT_MENGE.matcher(s);
        if (m.matches()) s = m.group(3);
        if (s.length() < 2) return;
        int n = 0;
        for (Daten.Ware w : d.suche(s)) {
            if (w.preise.isEmpty()) continue;
            if (n++ == 4) break;
            Daten.Preis p = Daten.preis(w, wunschladen());
            vorschlaege.addView(zeile(w.name, p.laden.isEmpty() ? "" : "bei " + p.laden, einzelpreis(p), v -> schreibAuf(w)));
        }
    }

    private String wunschladen() { String l = Updater.werte(this).getString("laden", null); return l != null && d.laeden.contains(l) ? l : null; }

    private void fuelleZettel() {
        LinearLayout l = zettelListe;
        l.removeAllViews();
        String laden = wunschladen();
        if (!d.zettel.isEmpty() && d.laeden.size() > 1) l.addView(ladenwahl(laden));
        int cent = 0, ohne = 0, fremd = 0, offen = 0;
        boolean trenner = false;
        for (Daten.Eintrag e : d.zettel) {
            Daten.Preis p = Daten.preis(e.ware, laden);
            if (!e.erledigt) {
                offen++;
                if (e.betrag(p) < 0) ohne++; else { cent += e.betrag(p); if (laden != null && !p.laden.equals(laden)) fremd++; }
            } else if (!trenner) {
                trenner = true;
                LinearLayout r = u.reihe();
                r.addView(ueberschrift("Im Korb"), rest());
                TextView t = u.text("Aufräumen", 15, true, R.color.marke);
                t.setGravity(Gravity.CENTER);
                t.setMinHeight(u.dp(48));
                t.setPadding(u.dp(12), u.dp(12), 0, 0);
                t.setOnClickListener(v -> { d.raeumeZettel(); fuelleZettel(); });
                r.addView(t);
                l.addView(r);
            }
            l.addView(eintrag(e, p, laden));
        }
        if (d.zettel.isEmpty()) {
            l.addView(leer(R.drawable.i_zettel, "Dein Zettel ist leer", d.bons.isEmpty() ? "Schreib oben auf, was du brauchst. Fotografiere nach dem Einkauf den Kassenbon, dann kennt Bonblick beim nächsten Mal die Preise." : "Schreib oben auf, was du brauchst. Preise von deinen Bons kommen automatisch dazu."));
            if (d.bons.isEmpty()) { l.addView(u.luft(20)); l.addView(u.taste("Kassenbon fotografieren", true, v -> kamera()), new LinearLayout.LayoutParams(-1, -2)); }
        }
        fuss.setVisibility(d.zettel.isEmpty() ? View.GONE : View.VISIBLE);
        summe.setText(offen == 0 ? "Alles im Korb" : offen == ohne ? offen == 1 ? "1 Sache" : offen + " Sachen" : "Etwa " + euro(cent));
        List<String> t = new ArrayList<>();
        if (ohne > 0) t.add(ohne == 1 ? "1 Sache ohne Preis" : ohne + " Sachen ohne Preis");
        if (fremd > 0) t.add(fremd == 1 ? "1 Preis aus einem anderen Laden" : fremd + " Preise aus anderen Läden");
        summeKlein.setText(TextUtils.join(", ", t));
        summeKlein.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private View ladenwahl(String jetzt) {
        HorizontalScrollView s = new HorizontalScrollView(this);
        s.setHorizontalScrollBarEnabled(false);
        LinearLayout r = u.reihe();
        List<String> alle = new ArrayList<>();
        alle.add(null);
        alle.addAll(d.laeden);
        for (String x : alle) {
            boolean an = x == null ? jetzt == null : x.equals(jetzt);
            TextView t = u.text(x == null ? "Neueste Preise" : x, 15, true, an ? android.R.color.white : R.color.text);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(u.dp(44));
            t.setPadding(u.dp(16), 0, u.dp(16), 0);
            t.setBackground(u.flaeche(an ? getColor(R.color.marke) : Color.WHITE, 22, an ? 0 : getColor(R.color.linie)));
            t.setSelected(an);
            t.setContentDescription(x == null ? "Neueste Preise aus allen Läden" : "Preise von " + x);
            t.setOnClickListener(v -> { Updater.werte(this).edit().putString("laden", x).apply(); fuelleZettel(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(u.dp(8));
            r.addView(t, p);
        }
        s.addView(r);
        s.setPadding(0, 0, 0, u.dp(6));
        return s;
    }

    private View eintrag(Daten.Eintrag e, Daten.Preis p, String laden) {
        LinearLayout z = u.senkrecht(), r = u.reihe(), t = u.senkrecht();
        ImageView k = u.bildtaste(e.erledigt ? R.drawable.i_check_circle : R.drawable.i_radio_button_unchecked, e.name + (e.erledigt ? " zurück auf den Zettel" : " abhaken"), v -> { d.erledigt(e, !e.erledigt); fuelleZettel(); });
        k.setImageTintList(ColorStateList.valueOf(getColor(e.erledigt ? R.color.gut : R.color.leise)));
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(u.dp(48), u.dp(48));
        kp.setMarginStart(-u.dp(12));
        r.addView(k, kp);
        String einheit = e.einheit(p);
        TextView n = u.text((e.menge != 1 || !einheit.isEmpty() ? zahl(e.menge) + (einheit.isEmpty() ? " × " : " " + einheit + " ") : "") + e.name, 17, false, e.erledigt ? R.color.leise : R.color.text);
        if (e.erledigt) n.setPaintFlags(n.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        t.addView(n);
        if (!e.erledigt) {
            String klein = "";
            int farbe = R.color.leise;
            if (p != null) {
                klein = (e.menge != 1 || !einheit.isEmpty() || !p.einheit.isEmpty() ? einzelpreis(p) + ", " : "") + (p.laden.isEmpty() ? "" : p.laden + ", ") + kurzesDatum(p.tag);
                if (e.betrag(p) < 0) klein += p.einheit.isEmpty() ? "\nDer Preis gilt pro Stück" : "\nMenge in " + p.einheit + " fehlt";
                Daten.Preis g = guenstiger(e.ware, p);
                if (g != null && laden == null) { klein += "\n" + g.laden + " war günstiger: " + einzelpreis(g); }
            } else if (!d.suche(e.name).isEmpty()) { klein = "Preis zuordnen"; farbe = R.color.marke; }
            else if (!d.bons.isEmpty()) klein = "Noch kein Preis bekannt";
            if (!klein.isEmpty()) {
                TextView x = u.text(klein, 14, farbe == R.color.marke, farbe);
                t.addView(x);
                if (farbe == R.color.marke) { x.setMinHeight(u.dp(40)); x.setGravity(Gravity.CENTER_VERTICAL); x.setOnClickListener(v -> ordneZu(e)); }
            }
        }
        r.addView(t, rest());
        if (e.betrag(p) >= 0 && !e.erledigt) { TextView b = u.text(euro(e.betrag(p)), 17, true, R.color.text); b.setPadding(u.dp(10), 0, 0, 0); r.addView(b); }
        r.setMinimumHeight(u.dp(60));
        r.setPadding(0, u.dp(6), 0, u.dp(6));
        z.addView(r);
        z.addView(u.linie());
        z.setBackground(druck());
        z.setOnClickListener(v -> bearbeite(e));
        return z;
    }

    /** Ein anderer Laden, der zuletzt weniger verlangt hat, höchstens drei Monate her. */
    private static Daten.Preis guenstiger(Daten.Ware w, Daten.Preis p) {
        Daten.Preis g = null;
        for (Daten.Preis x : w.laeden().values())
            if (!x.laden.isEmpty() && !x.laden.equals(p.laden) && x.einheit.equals(p.einheit) && x.cent < p.cent && LocalDate.now().toEpochDay() - x.tag <= 92 && (g == null || x.cent < g.cent)) g = x;
        return g;
    }

    private void bearbeite(Daten.Eintrag e) {
        LinearLayout l = u.senkrecht();
        l.setPadding(u.dp(24), u.dp(12), u.dp(24), 0);
        EditText n = feld("Name", e.name, TEXT);
        n.setContentDescription("Name");
        l.addView(n);
        l.addView(u.luft(14));
        Daten.Preis p = Daten.preis(e.ware, wunschladen());
        String[] einheit = {e.einheit(p)};
        double[] m = {e.menge};
        LinearLayout r = u.reihe();
        TextView z = u.text("", 20, true, R.color.text);
        z.setGravity(Gravity.CENTER);
        Runnable zeige = () -> z.setText(zahl(m[0]) + " " + einheit[0]);
        zeige.run();
        r.addView(u.text("Menge", 16, false, R.color.leise), rest());
        r.addView(u.bildtaste(R.drawable.i_minus, "Weniger", v -> { double s = einheit[0].isEmpty() ? 1 : .25; if (m[0] > s) { m[0] -= s; zeige.run(); } }));
        r.addView(z, new LinearLayout.LayoutParams(u.dp(80), -2));
        r.addView(u.bildtaste(R.drawable.i_plus, "Mehr", v -> { if (m[0] < 99) { m[0] += einheit[0].isEmpty() ? 1 : .25; zeige.run(); } }));
        l.addView(r);
        if (p != null && !p.einheit.equals(einheit[0])) {
            TextView t = u.taste(p.einheit.isEmpty() ? "In Stück angeben" : "In " + p.einheit + " angeben", false, null);
            t.setOnClickListener(v -> { einheit[0] = p.einheit; if (p.einheit.isEmpty()) m[0] = Math.max(1, Math.rint(m[0])); zeige.run(); t.setVisibility(View.GONE); });
            l.addView(u.luft(10));
            l.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        AlertDialog[] f = {null};
        if (!Daten.liste(d.waren.values()).isEmpty()) {
            l.addView(u.luft(10));
            l.addView(u.taste(e.ware == null ? "Preis zuordnen" : "Anderen Preis zuordnen", false, v -> { f[0].dismiss(); ordneZu(e); }), new LinearLayout.LayoutParams(-1, -2));
            if (e.ware != null) l.addView(u.absatz("Preis von „" + e.ware.name + "“", 0));
        }
        f[0] = new AlertDialog.Builder(this).setView(l).setPositiveButton("Fertig", (x, w) -> {
            String s = n.getText().toString().trim();
            if (!s.isEmpty() && !s.equals(e.name)) d.benenne(e, s);
            if (m[0] != e.menge || !einheit[0].equals(e.einheit)) d.menge(e, m[0], einheit[0]);
            fuelleZettel();
        }).setNegativeButton("Löschen", (x, w) -> { d.vomZettel(e); fuelleZettel(); }).show();
    }

    /** Welche Ware vom Bon ist gemeint? Bonblick merkt sich die Antwort. */
    private void ordneZu(Daten.Eintrag e) {
        LinearLayout l = seite("Preis für „" + e.name + "“", null);
        LinearLayout treffer = u.senkrecht();
        EditText s = feld("Ware suchen", "", TEXT);
        l.addView(u.absatz("Welche Ware von deinen Bons meinst du? Bonblick merkt sich das.", 12));
        l.addView(s);
        l.addView(u.luft(8));
        l.addView(treffer);
        Consumer<String> suche = t -> {
            treffer.removeAllViews();
            List<Daten.Ware> w = Daten.liste(t.trim().isEmpty() ? d.suche(e.name) : d.suche(t));
            if (w.isEmpty() && t.trim().isEmpty()) w = Daten.liste(d.waren.values());
            for (Daten.Ware x : w.subList(0, Math.min(60, w.size())))
                treffer.addView(zeile(x.name, x.neu().laden, einzelpreis(x.neu()), v -> { d.ordne(e, x); schliesse(); frisch(); }));
            if (w.isEmpty()) treffer.addView(u.absatz("Dazu gibt es auf deinen Bons noch nichts.", 0));
        };
        beiEingabe(s, suche);
        suche.accept("");
        if (e.ware != null) { l.addView(u.luft(16)); l.addView(u.taste("Zuordnung entfernen", false, v -> { d.loese(e); schliesse(); frisch(); })); }
    }

    private void teile() {
        StringBuilder s = new StringBuilder();
        for (Daten.Eintrag e : d.zettel) if (!e.erledigt) { Daten.Preis p = Daten.preis(e.ware, wunschladen()); s.append("• ").append(e.menge == 1 && e.einheit.isEmpty() ? "" : zahl(e.menge) + (e.einheit(p).isEmpty() ? " × " : " " + e.einheit(p) + " ")).append(e.name).append('\n'); }
        if (s.length() == 0) { sage("Auf dem Zettel steht nichts."); return; }
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Einkaufszettel\n" + s.toString().trim()), "Zettel teilen"));
    }

    // ---- Bons ----

    private View bons() {
        LinearLayout l = u.senkrecht();
        l.addView(u.taste("Kassenbon fotografieren", true, v -> kamera()));
        l.addView(u.luft(10));
        l.addView(u.taste("Foto oder PDF auswählen", false, v -> waehle()));
        if (d.bons.isEmpty()) {
            l.addView(leer(R.drawable.i_bon, "Noch keine Bons", "Leg den Bon glatt hin und fotografiere ihn von oben. Bonblick liest Waren und Preise direkt auf deinem Handy. Digitale Bons kannst du aus anderen Apps mit „Teilen“ schicken."));
            return rollbar(l);
        }
        YearMonth monat = null;
        for (Bon b : d.bons) {
            YearMonth m = b.tag == 0 ? null : YearMonth.from(LocalDate.ofEpochDay(b.tag));
            if (l.getChildCount() == 3 || !java.util.Objects.equals(m, monat)) {
                monat = m;
                int s = 0;
                for (Bon x : d.bons) if (java.util.Objects.equals(m, x.tag == 0 ? null : YearMonth.from(LocalDate.ofEpochDay(x.tag)))) s += x.summe;
                LinearLayout r = u.reihe();
                r.addView(ueberschrift(m == null ? "Ohne Datum" : m.format(MONAT) + (m.getYear() == LocalDate.now().getYear() ? "" : " " + m.getYear())), rest());
                TextView t = ueberschrift(euro(s));
                r.addView(t);
                l.addView(r);
            }
            l.addView(zeile(b.laden.isEmpty() ? "Unbekannter Laden" : b.laden, datum(b.tag, LANG), euro(b.summe), v -> zeigeBon(b)));
        }
        return rollbar(l);
    }

    private void zeigeBon(Bon b) {
        LinearLayout l = seite(b.laden.isEmpty() ? "Unbekannter Laden" : b.laden, null);
        l.addView(u.text(datum(b.tag, LANG), 16, false, R.color.leise));
        List<Bon.Posten> posten = d.posten(b.nr);
        for (Bon.Posten p : posten) l.addView(zeile(p.text, mengentext(p), euro(p.betrag), null));
        LinearLayout r = u.reihe();
        r.setPadding(0, u.dp(12), 0, u.dp(20));
        r.addView(u.text("Summe", 18, true, R.color.text), rest());
        r.addView(u.text(euro(b.summe), 18, true, R.color.text));
        l.addView(r);
        l.addView(u.taste("Alles auf den Zettel", true, v -> {
            int n = 0;
            for (Bon.Posten p : posten) if (p.art == Bon.WARE) { d.aufZettel(p.text, ware(p.text), p.menge, p.einheit); n++; }
            schliesse();
            oeffne(ZETTEL);
            sage(n == 1 ? "1 Sache steht auf dem Zettel." : n + " Sachen stehen auf dem Zettel.");
        }));
        l.addView(u.luft(10));
        l.addView(u.taste("Bon löschen", false, v -> new AlertDialog.Builder(this).setTitle("Bon löschen?").setMessage("Die Preise von diesem Bon verschwinden auch.")
                .setPositiveButton("Löschen", (x, w) -> { d.loesche(b); schliesse(); frisch(); }).setNegativeButton("Abbrechen", null).show()));
    }

    private Daten.Ware ware(String name) { for (Daten.Ware w : d.waren.values()) if (w.name.equals(name)) return w; return null; }

    private static String mengentext(Bon.Posten p) {
        return p.menge == 1 && p.einheit.isEmpty() ? "" : zahl(p.menge) + (p.einheit.isEmpty() ? " × " + euro(p.einzel) : " " + p.einheit + ", " + euro(p.einzel) + " pro " + p.einheit);
    }

    // ---- Bon einlesen ----

    private File ordner() { File f = new File(getCacheDir(), "fotos"); f.mkdirs(); return f; }
    private void raeumeFotos() { File[] l = ordner().listFiles(); if (l != null) for (File f : l) f.delete(); }

    private void kamera() {
        foto = new File(ordner(), "bon" + System.currentTimeMillis() + ".jpg");
        Uri z = FileProvider.getUriForFile(this, getPackageName() + ".fotos", foto);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, z).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", z));
        beschaeftigt = true;
        try { startActivityForResult(i, KAMERA); }
        catch (ActivityNotFoundException | SecurityException e) { foto = null; beschaeftigt = entwurf != null; sage("Auf diesem Gerät ist keine Kamera-App. Wähle stattdessen ein Foto aus."); }
    }

    private void waehle() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        beschaeftigt = true;
        try { startActivityForResult(i, AUSWAHL); } catch (ActivityNotFoundException e) { beschaeftigt = entwurf != null; sage("Auf diesem Gerät ist keine Dateiauswahl."); }
    }

    @Override protected void onActivityResult(int nr, int was, Intent i) {
        super.onActivityResult(nr, was, i);
        List<Uri> l = new ArrayList<>();
        if (nr == KAMERA) {
            File f = foto;
            foto = null;
            if (was == RESULT_OK && f != null && f.length() > 0) l.add(FileProvider.getUriForFile(this, getPackageName() + ".fotos", f));
            else if (f != null) f.delete();
        } else if (was == RESULT_OK && i != null) {
            if (nr == SICHERN || nr == HOLEN) { if (i.getData() != null) sicherung(nr == SICHERN, i.getData()); return; }
            ClipData c = i.getClipData();
            if (c != null) for (int k = 0; k < Math.min(10, c.getItemCount()); k++) l.add(c.getItemAt(k).getUri());
            else if (i.getData() != null) l.add(i.getData());
        }
        beschaeftigt = entwurf != null;
        if (!l.isEmpty()) lies(l);
    }

    private void lies(List<Uri> fotos) {
        beschaeftigt = true;
        int nr = ++lauf;
        LinearLayout w = u.senkrecht();
        w.setGravity(Gravity.CENTER);
        w.setBackgroundColor(Color.WHITE);
        w.setClickable(true);
        w.addView(new ProgressBar(this));
        TextView t = u.text("Bon wird gelesen …", 18, true, R.color.text);
        t.setPadding(0, u.dp(16), 0, 0);
        w.addView(t);
        lege(w, () -> { lauf++; beschaeftigt = entwurf != null; });
        List<String> bisher = entwurf == null ? new ArrayList<>() : new ArrayList<>(gelesen);
        hinten.execute(() -> {
            List<String> z = bisher;
            boolean kaputt = false;
            for (Uri q : fotos) try {
                List<String> neu = Ocr.lies(getApplicationContext(), q);
                if (BuildConfig.TEST) android.util.Log.i("Bonblick", neu.size() + " Zeilen aus " + q);
                z = z.isEmpty() ? neu : Leser.verbinde(z, neu);
            } catch (Exception | OutOfMemoryError e) { kaputt = true; if (BuildConfig.TEST) android.util.Log.w("Bonblick", e); }
            if (BuildConfig.TEST) for (String s : z) android.util.Log.i("Bonzeile", s);
            Bon b = Leser.lies(z, LocalDate.now());
            List<String> fertig = z;
            boolean fehler = kaputt;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || nr != lauf) return;
                raeumeFotos();
                schliesse(w);
                if (b.posten.isEmpty()) { nichtsErkannt(fehler); return; }
                boolean weiter = entwurf != null;
                if (weiter && entwurf.posten.size() >= b.posten.size() && fertig.size() == gelesen.size()) sage("Auf diesem Foto stand nichts Neues.");
                gelesen = new ArrayList<>(fertig);
                if (weiter) { if (!entwurf.laden.isEmpty()) b.laden = entwurf.laden; if (entwurf.tag != 0) b.tag = entwurf.tag; }
                entwurf = b;
                if (fehler) sage("Eine Datei ließ sich nicht öffnen.");
                pruefeBon();
            });
        });
    }

    private void nichtsErkannt(boolean kaputt) {
        beschaeftigt = entwurf != null;
        new AlertDialog.Builder(this).setTitle(kaputt ? "Datei lässt sich nicht öffnen" : "Kein Bon erkannt")
                .setMessage(kaputt ? "Wähle ein Foto oder eine PDF-Datei." : "Streiche den Bon glatt, sorge für gutes Licht und geh nah heran. Der Bon sollte das Foto ausfüllen.")
                .setPositiveButton("Neues Foto", (x, w) -> kamera()).setNegativeButton("Abbrechen", null).show();
    }

    private View pruefseite;

    /** Zeigt, was gelesen wurde. Jede Zeile lässt sich ändern, gespeichert wird erst auf Knopfdruck. */
    private void pruefeBon() {
        beschaeftigt = true;
        int y = 0;
        if (pruefseite != null) { y = ((ScrollView) ((LinearLayout) pruefseite).getChildAt(1)).getScrollY(); View alt = pruefseite; pruefseite = null; nimm(alt); }
        Bon b = entwurf;
        LinearLayout l = seite("Bon prüfen", () -> { pruefseite = null; entwurf = null; gelesen.clear(); beschaeftigt = false; });
        pruefseite = oben.get(oben.size() - 1);

        int rechnung = b.gerechnet();
        boolean passt = b.summe == rechnung;
        TextView h = u.text(passt ? "Alles gelesen. Die Summe passt." : b.summe < 0 ? "Die Summe war nicht zu finden. Vergleiche die Zeilen bitte kurz mit dem Bon."
                : "Auf dem Bon stehen " + euro(b.summe) + ", gelesen wurden " + euro(rechnung) + ". Vergleiche die Zeilen bitte kurz mit dem Bon.", 15, true, passt ? R.color.gut : R.color.achtung);
        h.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        h.setBackground(u.flaeche(getColor(passt ? R.color.gutsanft : R.color.achtungsanft), 14, 0));
        l.addView(h);
        l.addView(u.luft(12));

        LinearLayout r = u.reihe();
        EditText laden = feld("Laden", b.laden, TEXT);
        laden.setContentDescription("Laden");
        beiEingabe(laden, s -> b.laden = s.trim());
        r.addView(laden, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tag = u.taste(b.tag == 0 ? "Datum wählen" : LocalDate.ofEpochDay(b.tag).format(DateTimeFormatter.ofPattern("d.M.yyyy")), false, v -> {
            LocalDate x = b.tag == 0 ? LocalDate.now() : LocalDate.ofEpochDay(b.tag);
            DatePickerDialog w = new DatePickerDialog(this, (q, j, m, t) -> { b.tag = LocalDate.of(j, m + 1, t).toEpochDay(); pruefeBon(); }, x.getYear(), x.getMonthValue() - 1, x.getDayOfMonth());
            w.getDatePicker().setMaxDate(System.currentTimeMillis());
            w.show();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(u.dp(8));
        r.addView(tag, p);
        l.addView(r);
        l.addView(u.luft(8));

        for (Bon.Posten x : b.posten) l.addView(zeile(x.text, mengentext(x), euro(x.betrag), v -> aendere(x)));
        LinearLayout s = u.reihe();
        s.setPadding(0, u.dp(12), 0, u.dp(12));
        s.addView(u.text("Zusammen", 18, true, R.color.text), rest());
        s.addView(u.text(euro(rechnung), 18, true, R.color.text));
        l.addView(s);
        l.addView(u.taste("Zeile hinzufügen", false, v -> aendere(null)));
        l.addView(u.luft(10));
        l.addView(u.taste("Langer Bon: nächstes Foto", false, v -> { tastaturZu(); kamera(); }));
        l.addView(u.absatz("Lass beim nächsten Foto die letzten Zeilen noch einmal mit aufs Bild.", 0));

        LinearLayout fuss = u.senkrecht();
        fuss.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(10));
        fuss.addView(u.taste("Bon speichern", true, v -> speichere()), new LinearLayout.LayoutParams(-1, -2));
        ((LinearLayout) pruefseite).addView(fuss);
        int ziel = y;
        View rolle = ((LinearLayout) pruefseite).getChildAt(1);
        rolle.post(() -> rolle.scrollTo(0, ziel));
    }

    private void aendere(Bon.Posten x) {
        LinearLayout l = u.senkrecht(), r = u.reihe();
        l.setPadding(u.dp(24), u.dp(16), u.dp(24), 0);
        EditText n = feld("Name", x == null ? "" : x.text, TEXT), m = feld("Menge", x == null ? "1" : zahl(x.menge), ZAHL), b = feld("Betrag in €", x == null ? "" : euro(x.betrag).replace(" €", ""), ZAHL);
        l.addView(u.text("Name", 14, true, R.color.leise));
        l.addView(n);
        l.addView(u.luft(12));
        LinearLayout ml = u.senkrecht(), bl = u.senkrecht();
        ml.addView(u.text(x == null || x.einheit.isEmpty() ? "Menge" : "Menge in " + x.einheit, 14, true, R.color.leise));
        ml.addView(m);
        bl.addView(u.text("Betrag in €", 14, true, R.color.leise));
        bl.addView(b);
        r.addView(ml, rest());
        LinearLayout.LayoutParams p = rest();
        p.setMarginStart(u.dp(10));
        r.addView(bl, p);
        l.addView(r);
        AlertDialog.Builder f = new AlertDialog.Builder(this).setView(l).setPositiveButton("Fertig", null).setNeutralButton("Abbrechen", null);
        if (x != null) f.setNegativeButton("Zeile löschen", (q, w) -> { entwurf.posten.remove(x); pruefeBon(); });
        AlertDialog a = f.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = n.getText().toString().trim();
            Double menge = menge(m.getText().toString());
            Integer betrag = cent(b.getText().toString());
            if (name.isEmpty()) { n.setError("Bitte einen Namen eintragen"); return; }
            if (menge == null) { m.setError("Zum Beispiel 2 oder 0,5"); return; }
            if (betrag == null) { b.setError("Zum Beispiel 1,29"); return; }
            Bon.Posten z = x == null ? new Bon.Posten(name, betrag, betrag < 0 ? Bon.RABATT : Bon.WARE) : x;
            boolean neu = x == null || z.betrag != betrag || z.menge != menge;
            if (z.art == Bon.WARE && betrag < 0) z.art = Bon.RABATT; else if (z.art == Bon.RABATT && betrag >= 0) z.art = Bon.WARE;
            z.text = name;
            z.menge = menge;
            z.betrag = betrag;
            if (neu) z.einzel = (int) Math.round(betrag / menge);
            if (x == null) entwurf.posten.add(z);
            a.dismiss();
            pruefeBon();
        });
    }

    private void speichere() {
        Bon b = entwurf;
        if (b.posten.isEmpty()) { sage("Auf dem Bon steht noch nichts."); return; }
        if (b.summe < 0 || b.summe != b.gerechnet()) {
            // Nach dem Prüfen zählt, was in den Zeilen steht
            b.summe = b.gerechnet();
        }
        if (b.tag == 0) { b.tag = LocalDate.now().toEpochDay(); }
        if (d.gibtEs(b)) new AlertDialog.Builder(this).setTitle("Bon schon gespeichert").setMessage("Einen Bon mit gleichem Laden, Tag und Betrag gibt es schon.")
                .setPositiveButton("Trotzdem speichern", (x, w) -> sichereBon(b)).setNegativeButton("Nicht speichern", (x, w) -> { schliesseAlle(); oeffne(BONS); }).show();
        else sichereBon(b);
    }

    private void sichereBon(Bon b) {
        tastaturZu();
        int haken = d.speichere(b);
        schliesseAlle();
        oeffne(BONS);
        sage(haken == 0 ? "Bon gespeichert. Die Preise sind jetzt auf dem neuesten Stand." : "Bon gespeichert. " + (haken == 1 ? "1 Sache" : haken + " Sachen") + " auf dem Zettel abgehakt.");
    }

    // ---- Preise ----

    private View preise() {
        LinearLayout alles = u.senkrecht();
        if (Daten.liste(d.waren.values()).isEmpty()) { alles.addView(leer(R.drawable.i_preise, "Noch keine Preise", "Sobald du einen Kassenbon einliest, stehen hier alle Waren mit ihrem letzten Preis."), new LinearLayout.LayoutParams(-1, -2)); return rollbar(alles); }
        LinearLayout k = u.senkrecht();
        k.setPadding(u.dp(16), u.dp(8), u.dp(16), 0);
        EditText s = feld("Ware suchen", suchwort, TEXT);
        s.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        beiEingabe(s, t -> { suchwort = t; fuellePreise(); });
        k.addView(s);
        alles.addView(k);
        preisListe = u.senkrecht();
        alles.addView(rollbar(preisListe), new LinearLayout.LayoutParams(-1, 0, 1));
        fuellePreise();
        return alles;
    }

    private void fuellePreise() {
        preisListe.removeAllViews();
        List<Daten.Ware> l = Daten.liste(suchwort.trim().isEmpty() ? d.waren.values() : d.suche(suchwort));
        for (Daten.Ware w : l.subList(0, Math.min(200, l.size()))) {
            Daten.Preis p = w.neu();
            preisListe.addView(zeile(w.name, (p.laden.isEmpty() ? "" : p.laden + ", ") + kurzesDatum(p.tag) + aenderung(w), einzelpreis(p), v -> zeigeWare(w.nr)));
        }
        if (l.isEmpty()) preisListe.addView(u.absatz("Nichts gefunden.", 0));
        if (l.size() > 200) preisListe.addView(u.absatz("Es gibt noch mehr. Such oben nach dem Namen.", 0));
    }

    /** Wie sich der Preis im selben Laden verändert hat. */
    private static String aenderung(Daten.Ware w) {
        Daten.Preis p = w.neu();
        for (Daten.Preis x : w.preise) if (x != p && x.laden.equals(p.laden) && x.einheit.equals(p.einheit) && x.cent != p.cent) return x.cent < p.cent ? ", " + euro(p.cent - x.cent) + " teurer" : ", " + euro(x.cent - p.cent) + " günstiger";
        return "";
    }

    private void zeigeWare(long nr) {
        Daten.Ware w = d.waren.get(nr);
        if (w == null) return;
        LinearLayout l = seite(w.name, null);
        l.addView(u.taste("Auf den Zettel", true, v -> { d.aufZettel(w.name, w, 1, ""); schliesse(); frisch(); sage(w.name + " steht auf dem Zettel."); }));
        l.addView(u.luft(10));
        l.addView(u.taste("Umbenennen", false, v -> {
            EditText e = feld("Name", w.name, TEXT);
            LinearLayout f = u.senkrecht();
            f.setPadding(u.dp(24), u.dp(8), u.dp(24), 0);
            f.addView(u.absatz("Zum Beispiel „Milch“ statt „" + w.name + "“. Gibst du zwei Waren denselben Namen, werden ihre Preise zusammengelegt.", 12));
            f.addView(e);
            new AlertDialog.Builder(this).setTitle("Umbenennen").setView(f).setPositiveButton("Fertig", (x, q) -> {
                String s = e.getText().toString().trim();
                if (s.isEmpty() || s.equals(w.name)) return;
                long neu = d.benenne(w, s);
                schliesse();
                frisch();
                zeigeWare(neu);
            }).setNegativeButton("Abbrechen", null).show();
        }));
        Map<String, Daten.Preis> m = w.laeden();
        if (m.size() > 1) {
            l.addView(ueberschrift("In deinen Läden"));
            List<Daten.Preis> s = new ArrayList<>(m.values());
            s.sort((a, b) -> a.cent - b.cent);
            for (Daten.Preis p : s) l.addView(zeile(p.laden.isEmpty() ? "Unbekannter Laden" : p.laden, "zuletzt " + kurzesDatum(p.tag), einzelpreis(p), null));
        }
        l.addView(ueberschrift("Alle Einkäufe"));
        for (Daten.Preis p : w.preise.subList(0, Math.min(50, w.preise.size()))) l.addView(zeile(datum(p.tag, LANG), p.laden, einzelpreis(p), null));
    }

    // ---- Seiten über den Bereichen ----

    private void lege(View v, Runnable zu) {
        tastaturZu();
        v.setClickable(true);
        oben.add(v);
        obenZu.add(zu);
        buehne.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        for (int i = 0; i < oben.size() - 1; i++) oben.get(i).setVisibility(View.INVISIBLE);
        buehne.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    private void schliesse() { if (!oben.isEmpty()) schliesse(oben.get(oben.size() - 1)); }
    private void schliesseAlle() { while (!oben.isEmpty()) schliesse(); }

    private void schliesse(View v) {
        int i = oben.indexOf(v);
        if (i < 0) return;
        Runnable zu = obenZu.get(i);
        nimm(v);
        if (zu != null) zu.run();
    }

    private void nimm(View v) {
        int i = oben.indexOf(v);
        if (i < 0) return;
        tastaturZu();
        oben.remove(i);
        obenZu.remove(i);
        buehne.removeView(v);
        if (oben.isEmpty()) buehne.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        else oben.get(oben.size() - 1).setVisibility(View.VISIBLE);
    }

    private LinearLayout seite(String titel, Runnable zu) {
        LinearLayout l = u.senkrecht(), k = u.reihe(), i = u.senkrecht();
        l.setBackgroundColor(Color.WHITE);
        k.setPadding(u.dp(6), u.dp(6), u.dp(16), u.dp(6));
        k.addView(u.bildtaste(R.drawable.i_zurueck, "Zurück", v -> onBackPressed()));
        TextView t = u.text(titel, 20, true, R.color.text);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setAccessibilityHeading(true);
        t.setPadding(u.dp(6), 0, 0, 0);
        k.addView(t, rest());
        l.addView(k);
        ScrollView s = new ScrollView(this);
        i.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(28));
        s.addView(i);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        lege(l, zu);
        return i;
    }

    /** Liegt noch ein ungespeicherter Bon offen, wird erst gefragt. */
    private void verwirf(Runnable dann) {
        if (entwurf == null) { schliesseAlle(); dann.run(); return; }
        new AlertDialog.Builder(this).setTitle("Bon nicht speichern?").setMessage("Was gelesen wurde, geht dann verloren.")
                .setPositiveButton("Nicht speichern", (x, w) -> { schliesseAlle(); dann.run(); }).setNegativeButton("Weiter prüfen", null).show();
    }

    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!oben.isEmpty()) { if (oben.get(oben.size() - 1) == pruefseite) verwirf(() -> {}); else schliesse(); }
        else if (bereich != ZETTEL) oeffne(ZETTEL);
        else super.onBackPressed();
    }

    // ---- Werbebanner ----

    private boolean werbungPasst() { return oben.isEmpty() && !tastatur; }

    private void zeigeWerbung() {
        werbung.setVisibility(banner != null && werbungHoehe > 0 && !tastatur && getResources().getConfiguration().screenHeightDp > 480 ? View.VISIBLE : View.GONE);
        if (werbung.getVisibility() == View.VISIBLE && anzeige != null) anzeige.gesehen();
    }

    private void ladeWerbung() {
        if (BuildConfig.TEST && Settings.Global.getInt(getContentResolver(), "ohne_werbung", 0) == 1) return;
        Werbung.hole(w -> {
            if (isFinishing() || isDestroyed()) return;
            Werbung.fenster(this, this::werbungPasst, this::web);
            if (w == null || werbungZu || banner != null) return;
            FrameLayout rahmen = new FrameLayout(this);
            banner = w.ansicht(this, () -> web(w.url), h -> {
                if (banner == null || banner.getLayoutParams() == null) return;
                if (h == 0) { werbung.post(this::werbungKaputt); return; }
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
            LinearLayout z = u.reihe();
            z.setPadding(u.dp(16), 0, u.dp(4), 0);
            z.addView(u.text(w.marke, 12, false, R.color.leise), rest());
            TextView zu = u.text("Schließen", 14, true, R.color.text);
            zu.setGravity(Gravity.CENTER);
            zu.setMinHeight(u.dp(44));
            zu.setPadding(u.dp(12), 0, u.dp(12), 0);
            zu.setOnClickListener(v -> schliesseWerbung());
            z.addView(zu);
            werbung.addView(z);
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
            WebView dieses = banner;
            werbung.postDelayed(() -> { if (banner == dieses && werbungHoehe == 0) werbungKaputt(); }, 25_000);
        });
    }

    /** Netz weg oder Webansicht abgestürzt: zweimal neu versuchen, dann ist bis zum nächsten Start Ruhe. */
    private void werbungKaputt() {
        if (banner == null) return;
        schliesseWerbung();
        if (++werbungFehler > 2) return;
        werbungZu = false;
        werbung.postDelayed(() -> { if (!isFinishing() && !isDestroyed()) ladeWerbung(); }, 8000);
    }

    private void schliesseWerbung() {
        werbungZu = true;
        werbungHoehe = 0;
        WebView b = banner;
        banner = null;
        werbung.setVisibility(View.GONE);
        if (b != null) { werbung.removeAllViews(); b.destroy(); }
    }

    // ---- Einstellungen und Updates ----

    private void web(String url) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException e) { sage(url); } }

    private void zeigeMehr() {
        LinearLayout l = seite("Einstellungen", () -> updateFeld = null);
        TextView t = u.text("Updates", 20, true, R.color.text);
        l.addView(t);
        Switch s = new Switch(this);
        s.setText("Automatisch einspielen");
        s.setTextSize(16);
        s.setTypeface(getResources().getFont(R.font.onest));
        s.setTextColor(getColor(R.color.text));
        s.setMinHeight(u.dp(52));
        s.setChecked(Updater.an(this));
        s.setOnCheckedChangeListener((v, an) -> { Updater.werte(this).edit().putBoolean("auto", an).apply(); PruefDienst.plane(this); zeigeUpdate(); });
        l.addView(s, new LinearLayout.LayoutParams(-1, -2));
        updateFeld = u.senkrecht();
        l.addView(updateFeld);
        l.addView(u.luft(24));
        l.addView(u.text("Neues Handy?", 20, true, R.color.text));
        l.addView(u.absatz("Zettel, Bons und Preise liegen nur auf diesem Handy. Speichere sie als Datei, um sie mitzunehmen.", 10));
        l.addView(u.taste("Daten sichern", false, v -> datei(new Intent(Intent.ACTION_CREATE_DOCUMENT).putExtra(Intent.EXTRA_TITLE, "Bonblick " + LocalDate.now() + ".bonblick"), SICHERN)));
        l.addView(u.luft(10));
        l.addView(u.taste("Sicherung zurückholen", false, v -> datei(new Intent(Intent.ACTION_OPEN_DOCUMENT), HOLEN)));
        l.addView(u.luft(20));
        l.addView(u.zeile("Datenschutz", v -> web(HAUS + "/app-store/bonblick-datenschutz/")));
        l.addView(u.zeile("Impressum", v -> web(HAUS + "/impressum/")));
        zeigeUpdate();
    }

    private void datei(Intent i, int nr) {
        try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE).setType(nr == SICHERN ? "application/octet-stream" : "*/*"), nr); }
        catch (ActivityNotFoundException e) { sage("Auf diesem Gerät ist keine Dateiauswahl."); }
    }

    private void sicherung(boolean raus, Uri z) {
        if (raus) {
            try { d.sichere(z); sage("Deine Daten sind gesichert."); } catch (IOException | RuntimeException e) { sage("Die Datei ließ sich nicht speichern."); }
            return;
        }
        Runnable hole = () -> {
            try { d.hole(z); schliesseAlle(); oeffne(ZETTEL); sage("Deine Daten sind wieder da."); }
            catch (IOException | RuntimeException e) { sage("Das ist keine Sicherung von Bonblick. Es wurde nichts geändert."); }
        };
        if (d.bons.isEmpty() && d.zettel.isEmpty()) hole.run();
        else new AlertDialog.Builder(this).setTitle("Daten ersetzen?").setMessage("Was jetzt in Bonblick steht, wird durch die Sicherung ersetzt.").setPositiveButton("Ersetzen", (x, w) -> hole.run()).setNegativeButton("Abbrechen", null).show();
    }

    private void zeigeUpdate() {
        Updater.Stand s = Updater.stand;
        band.removeAllViews();
        boolean zeigen = s == Updater.Stand.BEREIT || s == Updater.Stand.LAEDT;
        band.setVisibility(zeigen ? View.VISIBLE : View.GONE);
        if (zeigen) {
            band.addView(u.text(s == Updater.Stand.BEREIT ? "Version " + Updater.version + " ist da" : "Update wird geladen: " + Updater.prozent + " %", 15, true, R.color.text), rest());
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

    private void update() { if (Updater.darf(this)) Updater.installiere(this); else { wollteUpdate = true; erlauben(); } }

    private void erlauben() {
        try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    // ---- Ablauf ----

    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); zeigeWerbung(); }

    @Override protected void onResume() {
        super.onResume();
        sichtbar = true;
        zeigeUpdate();
        if (wollteUpdate) { wollteUpdate = false; if (Updater.darf(this)) Updater.installiere(this); }
    }

    @Override protected void onPause() { sichtbar = false; super.onPause(); }

    @Override protected void onDestroy() {
        schliesseWerbung();
        if (isFinishing()) { Updater.anzeige = null; beschaeftigt = false; }
        hinten.shutdown();
        d.close();
        super.onDestroy();
    }
}
