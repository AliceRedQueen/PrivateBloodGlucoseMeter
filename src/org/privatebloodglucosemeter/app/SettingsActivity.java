package org.privatebloodglucosemeter.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Lets the user choose the chart colours and band opacity. Built to grow: more settings go here. */
public final class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private int accent;
    private int pad;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("Settings");
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        TypedArray a = obtainStyledAttributes(new int[] {android.R.attr.colorAccent});
        accent = a.getColor(0, 0xFF0B8090);
        a.recycle();
        pad = (int) (16 * getResources().getDisplayMetrics().density);

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setOnApplyWindowInsetsListener((v, w) -> {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left + pad, i.top + pad, i.right + pad, i.bottom + pad);
            return WindowInsets.CONSUMED;
        });
        scroll.addView(root);

        root.addView(header("Chart colours"));
        colorRow(root, "Low (below range)", ChartStyle.K_LOW, ChartStyle.DEF_LOW);
        colorRow(root, "In range", ChartStyle.K_IN, ChartStyle.DEF_IN);
        colorRow(root, "High (above range)", ChartStyle.K_HIGH, ChartStyle.DEF_HIGH);
        colorRow(root, "Line", ChartStyle.K_LINE, accent);

        root.addView(header("Band opacity"));
        alphaRow(root);

        Button reset = new Button(this);
        reset.setText("Reset colours to defaults");
        reset.setOnClickListener(v -> {
            prefs.edit().remove(ChartStyle.K_LOW).remove(ChartStyle.K_IN).remove(ChartStyle.K_HIGH)
                .remove(ChartStyle.K_LINE).remove(ChartStyle.K_ALPHA).apply();
            recreate();
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = pad;
        root.addView(reset, rp);

        setContentView(scroll);
    }

    private TextView header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(0, pad, 0, pad / 2);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private void colorRow(LinearLayout parent, String title, String key, int def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, pad / 2, 0, pad / 2);
        row.setClickable(true);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(15);

        View swatch = new View(this);
        swatch.setBackgroundColor(prefs.getInt(key, def));
        int sw = (int) (40 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(sw, sw);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(swatch, sp);

        row.setOnClickListener(v -> pickColor(title, prefs.getInt(key, def), chosen -> {
            prefs.edit().putInt(key, chosen).apply();
            swatch.setBackgroundColor(chosen);
        }));
        parent.addView(row);
    }

    private interface OnColor { void picked(int color); }

    private void pickColor(String title, int current, OnColor cb) {
        ColorPickerView picker = new ColorPickerView(this);
        picker.setColor(current);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(picker, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Choose", (d, w) -> cb.picked(picker.getColor()))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void alphaRow(LinearLayout parent) {
        TextView hint = new TextView(this);
        hint.setText("How solid the coloured zone bands look behind the line.");
        hint.setTextSize(13);
        parent.addView(hint);

        SeekBar bar = new SeekBar(this);
        bar.setMax(180);
        bar.setProgress(prefs.getInt(ChartStyle.K_ALPHA, ChartStyle.DEF_BAND_ALPHA));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) prefs.edit().putInt(ChartStyle.K_ALPHA, Math.max(8, p)).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        parent.addView(bar, lp);
    }
}
