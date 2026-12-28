package de.onemultimedia.rundumheldmobil;

import de.onemultimedia.rundumheldmobil.putz.PutzActivity;
import android.content.Intent;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bausteine der Oberfläche: Texte, Tasten und Flächen im Aussehen der Webseite. */
public final class Bau {
    private final Activity a;
    private final float dichte;
    private final Typeface normal, fett;

    Bau(Activity a) {
        this.a = a;
        dichte = a.getResources().getDisplayMetrics().density;
        Typeface t = a.getResources().getFont(R.font.onest);
        normal = Typeface.create(t, 400, false);
        fett = Typeface.create(t, 700, false);
    }

    int dp(float x) { return Math.round(x * dichte); }

    TextView text(String s, float sp, boolean dick, int farbe) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(dick ? fett : normal);
        if (dick) t.setFontVariationSettings("'wght' 700");
        t.setTextColor(a.getColor(farbe));
        return t;
    }

    TextView absatz(String s, float unten) {
        TextView t = text(s, 16, false, R.color.leise);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, dp(6), 0, dp(unten));
        return t;
    }

    Drawable flaeche(int farbe, float ecke, int rand) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(ecke));
        g.setColor(farbe);
        if (rand != 0) g.setStroke(dp(1), rand);
        return new RippleDrawable(ColorStateList.valueOf(0x33000000), g, null);
    }

    TextView taste(String s, boolean rot, View.OnClickListener l) {
        TextView t = text(s, 16, true, rot ? android.R.color.white : R.color.text);
        t.setBackground(flaeche(rot ? a.getColor(R.color.marke) : Color.WHITE, 16, rot ? 0 : a.getColor(R.color.linie)));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(52));
        t.setPadding(dp(18), 0, dp(18), 0);
        t.setOnClickListener(l);
        return t;
    }

    ImageView bild(int was, int farbe) {
        ImageView i = new ImageView(a);
        i.setImageResource(was);
        i.setImageTintList(ColorStateList.valueOf(a.getColor(farbe)));
        return i;
    }

    /** Runde Bildtaste, 48 dp groß. */
    ImageView bildtaste(int was, String name, View.OnClickListener l) {
        ImageView i = bild(was, R.color.text);
        i.setPadding(dp(12), dp(12), dp(12), dp(12));
        i.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), null, null));
        i.setContentDescription(name);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        i.setOnClickListener(l);
        return i;
    }

    View zeile(String name, View.OnClickListener l) {
        LinearLayout z = senkrecht();
        TextView t = text(name, 17, false, R.color.text);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(56));
        z.addView(t);
        z.addView(linie());
        z.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, new ColorDrawable(Color.WHITE)));
        z.setOnClickListener(l);
        return z;
    }

    View linie() {
        View s = new View(a);
        s.setBackgroundColor(a.getColor(R.color.linie));
        s.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1)));
        return s;
    }

    View luft(float h) { View v = new View(a); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h))); return v; }
    LinearLayout senkrecht() { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout reihe() { LinearLayout l = new LinearLayout(a); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    /** Umschalter am unteren Rand: Dateien sichern oder Handy aufräumen. */
    public static View leiste(Activity a, boolean putz) {
        Bau u = new Bau(a);
        LinearLayout l = u.senkrecht(), r = u.reihe();
        l.setBackgroundColor(Color.WHITE);
        l.addView(u.linie());
        String[] namen = {"Sichern", "Aufräumen"};
        int[] bilder = {R.drawable.i_pc, R.drawable.i_cleaning_services};
        for (int i = 0; i < 2; i++) {
            boolean an = (i == 1) == putz;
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
            k.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, new ColorDrawable(Color.WHITE)));
            if (!an) k.setOnClickListener(v -> {
                a.startActivity(new Intent(a, putz ? MainActivity.class : PutzActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                if (putz) a.finish();
            });
            r.addView(k, new LinearLayout.LayoutParams(0, -2, 1));
        }
        l.addView(r);
        return l;
    }
}
