package de.onemultimedia.rundumheldmobil;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Die Dateien als Kacheln mit Bild oder als Zeilen. Antippen wählt aus, die Lupe öffnet groß. */
final class Kacheln extends BaseAdapter {
    private static final int[] SYMBOL = {R.drawable.i_foto, R.drawable.i_video, R.drawable.i_musik, R.drawable.i_dokument};
    private final Activity a;
    private final Bau u;
    private final Set<Datei> wahl;
    private final Consumer<Datei> tippen;
    private final Consumer<Integer> gross;
    List<Datei> liste = new ArrayList<>();
    boolean zeilen;

    Kacheln(Activity a, Bau u, Set<Datei> wahl, Consumer<Datei> tippen, Consumer<Integer> gross) { this.a = a; this.u = u; this.wahl = wahl; this.tippen = tippen; this.gross = gross; }

    @Override public int getCount() { return liste.size(); }
    @Override public Object getItem(int i) { return liste.get(i); }
    @Override public long getItemId(int i) { return i; }
    @Override public int getViewTypeCount() { return 2; }
    @Override public int getItemViewType(int i) { return zeilen ? 1 : 0; }

    private static final class Teile { ImageView symbol, bild, haken, lupe; TextView name, info; View rand; }

    @Override public View getView(int i, View v, ViewGroup eltern) {
        if (v == null) v = zeilen ? zeile() : kachel();
        Teile t = (Teile) v.getTag();
        Datei d = liste.get(i);
        boolean an = wahl.contains(d), fertig = Gesichert.ist(a, d);
        t.symbol.setImageResource(SYMBOL[d.art]);
        t.symbol.setVisibility(View.VISIBLE);
        t.bild.setImageDrawable(null);
        ImageView s = t.symbol;
        Vorschau.zeige(t.bild, d, () -> s.setVisibility(View.GONE));
        t.haken.setBackground(u.flaeche(an ? a.getColor(R.color.marke) : zeilen ? Color.WHITE : 0x55000000, 14, an ? Color.WHITE : zeilen ? a.getColor(R.color.leise) : Color.WHITE));
        t.haken.setImageResource(an ? R.drawable.i_haken : 0);
        String info = groesse(d.groesse) + (fertig ? ", schon gesichert" : zeilen ? ", " + DateFormat.getDateInstance(DateFormat.MEDIUM, java.util.Locale.GERMANY).format(new Date(d.datum)) : "");
        t.name.setText(d.name);
        // Fotos brauchen keinen Namen, alles andere schon.
        t.name.setVisibility(zeilen || d.art != Datei.FOTO ? View.VISIBLE : View.GONE);
        t.info.setText(zeilen ? info : fertig ? "Gesichert" : d.art == Datei.VIDEO ? "Video" : "");
        t.info.setVisibility(t.info.length() > 0 ? View.VISIBLE : View.GONE);
        if (!zeilen) t.info.setTextColor(a.getColor(fertig ? android.R.color.white : R.color.text));
        if (!zeilen) t.info.setBackground(u.flaeche(fertig ? a.getColor(R.color.gut) : a.getColor(R.color.sanft), 8, 0));
        t.rand.setVisibility(an ? View.VISIBLE : View.GONE);
        v.setContentDescription(d.name + ", " + info + (an ? ", ausgewählt" : ""));
        v.setSelected(an);
        v.setOnClickListener(x -> tippen.accept(d));
        t.lupe.setContentDescription(d.name + " groß ansehen");
        t.lupe.setOnClickListener(x -> gross.accept(i));
        return v;
    }

    private ImageView rund(int bild, int polster) {
        ImageView i = new ImageView(a);
        if (bild != 0) i.setImageResource(bild);
        i.setPadding(u.dp(polster), u.dp(polster), u.dp(polster), u.dp(polster));
        return i;
    }

    private View kachel() {
        Teile t = new Teile();
        FrameLayout f = new FrameLayout(a) { @Override protected void onMeasure(int b, int h) { super.onMeasure(b, View.MeasureSpec.makeMeasureSpec(View.MeasureSpec.getSize(b), View.MeasureSpec.EXACTLY)); } };
        f.setBackground(u.flaeche(a.getColor(R.color.hell), 12, a.getColor(R.color.linie)));
        f.setClipToOutline(true);
        t.symbol = u.bild(R.drawable.i_foto, R.color.leise);
        f.addView(t.symbol, new FrameLayout.LayoutParams(u.dp(36), u.dp(36), Gravity.CENTER));
        t.bild = new ImageView(a);
        t.bild.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(t.bild, new FrameLayout.LayoutParams(-1, -1));
        t.name = u.text("", 12, true, R.color.text);
        t.name.setMaxLines(1);
        t.name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        t.name.setBackgroundColor(0xEEFFFFFF);
        t.name.setPadding(u.dp(6), u.dp(3), u.dp(6), u.dp(4));
        f.addView(t.name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        t.info = u.text("", 11, true, R.color.text);
        t.info.setPadding(u.dp(6), u.dp(1), u.dp(6), u.dp(2));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        p.setMargins(u.dp(6), 0, 0, u.dp(28));
        f.addView(t.info, p);
        t.rand = new View(a);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(u.dp(12));
        g.setStroke(u.dp(4), a.getColor(R.color.marke));
        g.setColor(0x220B7A50);
        t.rand.setBackground(g);
        f.addView(t.rand, new FrameLayout.LayoutParams(-1, -1));
        t.haken = rund(0, 4);
        p = new FrameLayout.LayoutParams(u.dp(28), u.dp(28), Gravity.TOP | Gravity.START);
        p.setMargins(u.dp(7), u.dp(7), 0, 0);
        f.addView(t.haken, p);
        t.lupe = rund(R.drawable.i_lupe, 12);
        t.lupe.setImageTintList(android.content.res.ColorStateList.valueOf(a.getColor(R.color.text)));
        t.lupe.setBackground(new android.graphics.drawable.InsetDrawable(u.flaeche(0xEEFFFFFF, 16, 0), u.dp(7)));
        f.addView(t.lupe, new FrameLayout.LayoutParams(u.dp(46), u.dp(46), Gravity.TOP | Gravity.END));
        f.setTag(t);
        return f;
    }

    private View zeile() {
        Teile t = new Teile();
        FrameLayout f = new FrameLayout(a);
        f.setBackground(u.flaeche(Color.WHITE, 12, a.getColor(R.color.linie)));
        LinearLayout r = u.reihe();
        r.setPadding(u.dp(12), u.dp(8), u.dp(4), u.dp(8));
        t.haken = rund(0, 4);
        r.addView(t.haken, new LinearLayout.LayoutParams(u.dp(28), u.dp(28)));
        FrameLayout b = new FrameLayout(a);
        b.setBackground(u.flaeche(a.getColor(R.color.hell), 8, 0));
        b.setClipToOutline(true);
        t.symbol = u.bild(R.drawable.i_dokument, R.color.leise);
        b.addView(t.symbol, new FrameLayout.LayoutParams(u.dp(26), u.dp(26), Gravity.CENTER));
        t.bild = new ImageView(a);
        t.bild.setScaleType(ImageView.ScaleType.CENTER_CROP);
        b.addView(t.bild, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(52), u.dp(52));
        p.setMarginStart(u.dp(12));
        r.addView(b, p);
        LinearLayout s = u.senkrecht();
        s.setPadding(u.dp(12), 0, u.dp(4), 0);
        t.name = u.text("", 16, true, R.color.text);
        t.name.setMaxLines(1);
        t.name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        s.addView(t.name);
        t.info = u.text("", 14, false, R.color.leise);
        s.addView(t.info);
        r.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
        t.lupe = u.bildtaste(R.drawable.i_lupe, "", null);
        r.addView(t.lupe);
        f.addView(r);
        t.rand = new View(a);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(u.dp(12));
        g.setStroke(u.dp(3), a.getColor(R.color.marke));
        t.rand.setBackground(g);
        f.addView(t.rand, new FrameLayout.LayoutParams(-1, u.dp(68)));
        f.setTag(t);
        return f;
    }

    static String groesse(long b) {
        double x = b / 1024.0;
        String[] e = {"KB", "MB", "GB", "TB"};
        int i = 0;
        while (x >= 1000 && i < 3) { x /= 1024; i++; }
        return java.text.NumberFormat.getInstance(java.util.Locale.GERMANY).format(x < 10 && i > 0 ? Math.round(x * 10) / 10.0 : Math.max(1, Math.round(x))) + " " + e[i];
    }
}
