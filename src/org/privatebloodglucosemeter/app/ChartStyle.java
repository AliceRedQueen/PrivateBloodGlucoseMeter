package org.privatebloodglucosemeter.app;

import android.content.SharedPreferences;

/** User-chosen colours for the charts, read from and written to the settings preferences. */
final class ChartStyle {
    static final int DEF_LOW = 0xFFD32F2F, DEF_IN = 0xFF2E9E4F, DEF_HIGH = 0xFFF57C00, DEF_BAND_ALPHA = 0x3A;
    static final String K_LOW = "colorLow", K_IN = "colorIn", K_HIGH = "colorHigh",
        K_LINE = "colorLine", K_ALPHA = "bandAlpha";

    final int low, inRange, high, line, bandAlpha;

    ChartStyle(int low, int inRange, int high, int line, int bandAlpha) {
        this.low = low;
        this.inRange = inRange;
        this.high = high;
        this.line = line;
        this.bandAlpha = bandAlpha;
    }

    /** @param accent the theme accent, used for the line unless the user picked a colour. */
    static ChartStyle from(SharedPreferences p, int accent) {
        return new ChartStyle(
            p.getInt(K_LOW, DEF_LOW),
            p.getInt(K_IN, DEF_IN),
            p.getInt(K_HIGH, DEF_HIGH),
            p.getInt(K_LINE, accent),
            p.getInt(K_ALPHA, DEF_BAND_ALPHA));
    }

    /** The given zone colour at the chosen band opacity. */
    int band(int color) { return (color & 0x00FFFFFF) | (bandAlpha << 24); }
}
