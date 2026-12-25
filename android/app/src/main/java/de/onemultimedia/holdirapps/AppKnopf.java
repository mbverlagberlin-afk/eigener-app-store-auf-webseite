package de.onemultimedia.holdirapps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.view.Gravity;
import android.widget.TextView;

/** Knopf einer App: holen, Fortschritt, öffnen oder aktualisieren. */
final class AppKnopf extends TextView implements Laden.Horcher {
    private final App app;
    private final boolean gross;
    private final Ui ui;
    private final Paint stift = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path form = new Path();
    private final RectF r = new RectF();
    private int fuellung = -1;

    AppKnopf(Context c, App app, boolean gross, java.util.function.Consumer<App> tipp) {
        super(c);
        this.app = app;
        this.gross = gross;
        ui = new Ui(c);
        setTypeface(Ui.schrift(c, 700));
        setTextSize(gross ? 17 : 14);
        setGravity(Gravity.CENTER);
        setIncludeFontPadding(false);
        setMinHeight(ui.dp(gross ? 52 : 48));
        setMinWidth(ui.dp(96));
        setPadding(ui.dp(14), 0, ui.dp(14), 0);
        setClickable(true);
        setFocusable(true);
        setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(android.view.View v, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(v, i);
                i.setClassName("android.widget.Button");
            }
        });
        setOnClickListener(v -> tipp.accept(app));
        geaendert(false);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); Laden.dazu(this); geaendert(false); }
    @Override protected void onDetachedFromWindow() { Laden.weg(this); super.onDetachedFromWindow(); }

    @Override public void geaendert(boolean nur) {
        int f = app.fortschritt;
        boolean betont = true;
        String t;
        fuellung = -1;
        if (f == App.WARTET) { t = "Wartet"; betont = false; }
        else if (f == App.INSTALLIERT_GERADE) { t = "Installiert …"; betont = false; }
        else if (f >= 0) { t = f + " %"; betont = false; fuellung = f; }
        else if (Build.VERSION.SDK_INT < app.minSdk) { t = "Geht nicht"; betont = false; }
        else if (app.hatUpdate()) t = gross ? "Aktualisieren" : "Update";
        else if (app.installiert != null) { t = "Öffnen"; betont = false; }
        else t = gross ? "App holen" : "Holen";
        if (!t.contentEquals(getText())) {
            setText(t);
            setContentDescription(app.name + ": " + t);
        }
        setTextColor(betont ? 0xFFFFFFFF : ui.farbe(R.color.text));
        stift.setColor(ui.farbe(betont ? R.color.rot : R.color.flaeche));
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float innen = gross ? 0 : ui.dp(5); // sichtbar 38 dp, antippbar 48 dp
        r.set(0, innen, getWidth(), getHeight() - innen);
        form.rewind();
        form.addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW);
        int farbe = stift.getColor();
        if (isPressed()) stift.setAlpha(200);
        c.drawPath(form, stift);
        if (fuellung > 0) {
            c.save();
            c.clipPath(form);
            stift.setColor(ui.farbe(R.color.gelb));
            stift.setAlpha(150);
            c.drawRect(r.left, r.top, r.width() * fuellung / 100f, r.bottom, stift);
            c.restore();
        }
        stift.setColor(farbe);
        super.onDraw(c);
    }

    @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
}
