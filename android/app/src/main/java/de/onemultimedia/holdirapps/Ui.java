package de.onemultimedia.holdirapps;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kleine Helfer zum Bauen der Oberfläche. */
final class Ui {
    private static final Typeface[] schriften = new Typeface[10];
    final Context c;
    private final float dichte;

    Ui(Context c) { this.c = c; dichte = c.getResources().getDisplayMetrics().density; }

    int dp(float x) { return Math.round(x * dichte); }
    int farbe(int id) { return c.getColor(id); }

    static Typeface schrift(Context c, int staerke) {
        int i = staerke / 100;
        if (schriften[i] == null) {
            try {
                java.io.File f = new java.io.File(c.getCacheDir(), "onest.ttf");
                if (!f.exists()) try (java.io.InputStream in = c.getResources().openRawResource(R.font.onest); java.io.OutputStream o = new java.io.FileOutputStream(f)) {
                    Netz.kopiere(in, o, 1 << 20);
                }
                schriften[i] = new Typeface.Builder(f).setFontVariationSettings("'wght' " + staerke).build();
            } catch (java.io.IOException e) { /* Systemschrift */ }
            if (schriften[i] == null) schriften[i] = Typeface.create("sans-serif", staerke >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        }
        return schriften[i];
    }

    TextView text(CharSequence s, float sp, int staerke, int farbe) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(schrift(c, staerke));
        t.setTextColor(farbe(farbe));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, sp >= 20 ? 1.08f : 1.22f);
        return t;
    }

    TextView titel(String s) {
        TextView t = text(s, 20, 700, R.color.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    LinearLayout spalte() { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout zeile() { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    ImageView symbol(int id, int farbe) {
        ImageView v = new ImageView(c);
        v.setImageResource(id);
        v.setImageTintList(ColorStateList.valueOf(farbe(farbe)));
        return v;
    }

    ImageView bild(String datei, float radius, int breite) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackgroundColor(farbe(R.color.flaeche));
        runde(v, radius);
        if (datei != null) Bilder.zeige(v, datei, breite);
        return v;
    }

    void runde(View v, float radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View w, Outline o) { o.setRoundRect(0, 0, w.getWidth(), w.getHeight(), dp(radius)); }
        });
        v.setClipToOutline(true);
    }

    GradientDrawable flaeche(int farbe, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(farbe);
        g.setCornerRadius(dp(radius));
        return g;
    }

    Drawable tippbar(Drawable grund, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x22888888), grund, flaeche(0xFFFFFFFF, radius));
    }

    LinearLayout.LayoutParams lp(int b, int h) { return new LinearLayout.LayoutParams(b, h); }
    LinearLayout.LayoutParams voll(float oben) {
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(oben);
        return p;
    }
    LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); }
    LinearLayout.LayoutParams eng() { return lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
}
