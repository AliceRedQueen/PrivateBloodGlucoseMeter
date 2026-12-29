package org.privatebloodglucosemeter.app;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import org.privatebloodglucosemeter.core.ZoneStats;

/** Shows how often readings fall low / in range / high, as a donut, a stacked bar, or separate bars. */
final class ZoneChartView extends View {
    static final int DONUT = 0, STACKED = 1, BARS = 2;
    private static final String[] NAMES = {"Low", "In range", "High"};

    private final float dp;
    private final Paint seg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private ZoneStats stats = new ZoneStats(0, 0, 0);
    private int mode = DONUT;
    private int[] colors = {ChartStyle.DEF_LOW, ChartStyle.DEF_IN, ChartStyle.DEF_HIGH};

    ZoneChartView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        TypedArray a = c.obtainStyledAttributes(new int[] {android.R.attr.textColorSecondary});
        text.setColor(a.getColor(0, 0xFF808080));
        a.recycle();
        text.setTextSize(13 * dp);
        track.setColor(0x22808080);
    }

    void show(ZoneStats s, int mode, ChartStyle style) {
        this.stats = s;
        this.mode = mode;
        this.colors = new int[] {style.low, style.inRange, style.high};
        int[] pc = {s.percent(org.privatebloodglucosemeter.core.Zone.LOW),
            s.percent(org.privatebloodglucosemeter.core.Zone.IN_RANGE),
            s.percent(org.privatebloodglucosemeter.core.Zone.HIGH)};
        setContentDescription(s.total() == 0 ? "No readings in range"
            : "Time in zone: low " + pc[0] + "%, in range " + pc[1] + "%, high " + pc[2] + "%");
        invalidate();
    }

    private int[] counts() { return new int[] {stats.low, stats.inRange, stats.high}; }

    private int pct(int i) {
        return i == 0 ? stats.percent(org.privatebloodglucosemeter.core.Zone.LOW)
            : i == 1 ? stats.percent(org.privatebloodglucosemeter.core.Zone.IN_RANGE)
            : stats.percent(org.privatebloodglucosemeter.core.Zone.HIGH);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = 8 * dp;
        if (stats.total() == 0) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("No readings in range", w / 2, h / 2, text);
            text.setTextAlign(Paint.Align.LEFT);
            return;
        }
        switch (mode) {
            case STACKED: drawStacked(c, w, h, pad); break;
            case BARS: drawBars(c, w, h, pad); break;
            default: drawDonut(c, w, h, pad);
        }
    }

    private void drawDonut(Canvas c, float w, float h, float pad) {
        float legendH = 22 * dp * 3;
        float size = Math.min(w - 2 * pad, h - legendH - 2 * pad);
        float cx = w / 2, cy = pad + size / 2;
        float thick = size * 0.26f;
        r.set(cx - size / 2 + thick / 2, cy - size / 2 + thick / 2, cx + size / 2 - thick / 2, cy + size / 2 - thick / 2);
        seg.setStyle(Paint.Style.STROKE);
        seg.setStrokeWidth(thick);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(thick);
        c.drawArc(r, 0, 360, false, track);
        int[] cnt = counts();
        float start = -90;
        for (int i = 0; i < 3; i++) {
            if (cnt[i] == 0) continue;
            float sweep = cnt[i] * 360f / stats.total();
            seg.setColor(colors[i]);
            c.drawArc(r, start, sweep - 1.2f, false, seg);
            start += sweep;
        }
        // Centre: in-range %.
        text.setTextAlign(Paint.Align.CENTER);
        float big = text.getTextSize();
        text.setTextSize(20 * dp);
        text.setColor(colors[1]);
        c.drawText(pct(1) + "%", cx, cy + 4 * dp, text);
        text.setTextSize(11 * dp);
        resetTextColor();
        c.drawText("in range", cx, cy + 20 * dp, text);
        text.setTextSize(big);
        text.setTextAlign(Paint.Align.LEFT);
        legend(c, pad, cy + size / 2 + 6 * dp, w);
    }

    private void legend(Canvas c, float x, float y, float w) {
        float box = 11 * dp, line = 22 * dp;
        for (int i = 0; i < 3; i++) {
            float yy = y + i * line;
            seg.setStyle(Paint.Style.FILL);
            seg.setColor(colors[i]);
            c.drawRect(x, yy, x + box, yy + box, seg);
            c.drawText(NAMES[i] + "  " + pct(i) + "%", x + box + 6 * dp, yy + box, text);
        }
    }

    private void drawStacked(Canvas c, float w, float h, float pad) {
        float barH = 34 * dp, y = h / 2 - barH;
        float x = pad, usable = w - 2 * pad;
        int[] cnt = counts();
        seg.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            float seww = usable * cnt[i] / stats.total();
            if (seww <= 0) continue;
            seg.setColor(colors[i]);
            c.drawRect(x, y, x + seww, y + barH, seg);
            x += seww;
        }
        legend(c, pad, y + barH + 10 * dp, w);
    }

    private void drawBars(Canvas c, float w, float h, float pad) {
        float line = 30 * dp, barH = 16 * dp;
        float labelW = text.measureText("In range") + 8 * dp;
        float x0 = pad + labelW, usable = w - pad - x0 - 46 * dp;
        float top = (h - line * 3) / 2 + 6 * dp;
        track.setStyle(Paint.Style.FILL);
        seg.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            float y = top + i * line;
            c.drawText(NAMES[i], pad, y + barH, text);
            c.drawRect(x0, y, x0 + usable, y + barH, track);
            seg.setColor(colors[i]);
            c.drawRect(x0, y, x0 + usable * pct(i) / 100f, y + barH, seg);
            c.drawText(pct(i) + "%", x0 + usable + 6 * dp, y + barH, text);
        }
    }

    private void resetTextColor() {
        TypedArray a = getContext().obtainStyledAttributes(new int[] {android.R.attr.textColorSecondary});
        text.setColor(a.getColor(0, 0xFF808080));
        a.recycle();
    }
}
