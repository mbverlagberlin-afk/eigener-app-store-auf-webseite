package de.onemultimedia.holdirnews;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Sternzeichen für ein Widget wählen. */
public final class Wahl extends Activity {
    private int id;

    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }

    @Override @SuppressWarnings("deprecation") protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        setResult(RESULT_CANCELED, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return; }
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(20), dp(20), dp(28));
        TextView t = text("Welches Sternzeichen bist du?", 26);
        t.setPadding(0, 0, 0, dp(12));
        l.addView(t);
        for (String[] z : Widget.ZEICHEN) zeile(l, z[1], z[3], z[0]);
        zeile(l, "Ohne Horoskop", "Nur Schlagzeilen", "ohne");
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Color.WHITE);
        s.setFitsSystemWindows(true);
        s.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        s.addView(l);
        setContentView(s);
    }

    private TextView text(String s, float sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(getResources().getFont(R.font.onest));
        t.setTextColor(getColor(R.color.text));
        return t;
    }

    private void zeile(LinearLayout l, String name, String dazu, String k) {
        LinearLayout z = new LinearLayout(this);
        z.setGravity(Gravity.CENTER_VERTICAL);
        z.setMinimumHeight(dp(56));
        z.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, new ColorDrawable(Color.WHITE)));
        z.addView(text(name, 17), new LinearLayout.LayoutParams(0, -2, 1));
        TextView d = text(dazu, 14);
        d.setTextColor(getColor(R.color.leise));
        z.addView(d);
        z.setOnClickListener(v -> {
            Widget.werte(this).edit().putString("zeichen" + id, k).apply();
            Widget.zeichne(this, AppWidgetManager.getInstance(this), id);
            Widget.hole(this);
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            finish();
        });
        l.addView(z);
        View s = new View(this);
        s.setBackgroundColor(getColor(R.color.linie));
        l.addView(s, new LinearLayout.LayoutParams(-1, dp(1)));
    }
}
