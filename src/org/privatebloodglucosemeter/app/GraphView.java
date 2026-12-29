package org.privatebloodglucosemeter.app;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.privatebloodglucosemeter.core.Reading;
import org.privatebloodglucosemeter.core.Zone;

/**
 * Plots readings over a visible time window. Behind the line sit three colour bands
 * (low / in range / high) from the user's own thresholds; the app gives no advice.
 * Pinch to zoom the time axis and drag to pan; the range buttons set the starting window.
 */
final class GraphView extends View {
    private static final double MGDL_PER_MMOL = 18.0156;
    private static final double MIN_SPAN = 1800; // 30 minutes, the tightest zoom

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint band = new Paint();
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final List<Reading> points = new ArrayList<>(); // newest first
    private boolean mmol;
    private int lowMgdl = 70, highMgdl = 180;
    private ChartStyle style;
    private double dataStart, dataEnd, winStart, winEnd;

    private final ScaleGestureDetector scaler;
    private final GestureDetector panner;

    GraphView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        TypedArray a = c.obtainStyledAttributes(new int[] {android.R.attr.textColorSecondary});
        text.setColor(a.getColor(0, 0xFF808080));
        a.recycle();
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * dp);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        text.setTextSize(12 * dp);
        grid.setColor(0x24808080);
        grid.setStrokeWidth(dp);

        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (points.isEmpty()) return false;
                double span = winEnd - winStart;
                double focusTime = winStart + rel(d.getFocusX()) * span;
                double newSpan = clampSpan(span / d.getScaleFactor());
                winStart = focusTime - rel(d.getFocusX()) * newSpan;
                winEnd = winStart + newSpan;
                clampWindow();
                invalidate();
                return true;
            }
        });
        panner = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (points.isEmpty()) return false;
                double dt = dx / plotWidth() * (winEnd - winStart);
                winStart += dt;
                winEnd += dt;
                clampWindow();
                invalidate();
                return true;
            }
        });
    }

    private float plotLeft() { return 40 * dp; }
    private float plotRight() { return getWidth() - 10 * dp; }
    private float plotWidth() { return Math.max(1, plotRight() - plotLeft()); }
    /** Fraction across the plot of a screen x. */
    private double rel(float x) { return Math.max(0, Math.min(1, (x - plotLeft()) / plotWidth())); }

    private double clampSpan(double s) {
        double max = Math.max(dataEnd - dataStart, MIN_SPAN);
        return Math.max(MIN_SPAN, Math.min(s, max));
    }

    private void clampWindow() {
        double span = clampSpan(winEnd - winStart);
        if (winStart < dataStart) winStart = dataStart;
        winEnd = winStart + span;
        if (winEnd > dataEnd) { winEnd = dataEnd; winStart = winEnd - span; }
        if (winStart < dataStart) winStart = dataStart;
    }

    void show(List<Reading> newestFirst, boolean mmol, int rangeDays, int lowMgdl, int highMgdl, ChartStyle style) {
        this.mmol = mmol;
        this.lowMgdl = lowMgdl;
        this.highMgdl = highMgdl;
        this.style = style;
        points.clear();
        for (Reading r : newestFirst) if (r.isPlottable()) points.add(r);
        if (!points.isEmpty()) {
            dataStart = sec(at(points.get(points.size() - 1)));
            dataEnd = sec(at(points.get(0)));
            if (dataEnd <= dataStart) dataEnd = dataStart + 3600;
            winEnd = dataEnd;
            winStart = rangeDays > 0 ? Math.max(dataStart, dataEnd - rangeDays * 86400.0) : dataStart;
            clampWindow();
        }
        setContentDescription(points.isEmpty() ? "No readings to graph" : "Graph of " + points.size() + " readings");
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (points.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        scaler.onTouchEvent(e);
        if (!scaler.isInProgress()) panner.onTouchEvent(e);
        return true;
    }

    /** Places every point on the meter's current clock, so a clock change does not bend the line. */
    private LocalDateTime at(Reading r) { return r.baseTime.plusMinutes(points.get(0).offsetMinutes); }

    private static long sec(LocalDateTime t) { return t.toEpochSecond(ZoneOffset.UTC); }

    private double toUnit(double mgdl) { return mmol ? mgdl / MGDL_PER_MMOL : mgdl; }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (points.isEmpty() || style == null) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("No readings to graph yet", getWidth() / 2f, getHeight() / 2f, text);
            text.setTextAlign(Paint.Align.LEFT);
            return;
        }
        float left = plotLeft(), right = plotRight(), high = 14 * dp, low = getHeight() - 24 * dp;
        double span = winEnd - winStart;

        // Vertical scale from the points currently in view (plus the high band).
        double lowU = toUnit(lowMgdl), highU = toUnit(highMgdl);
        double dataMax = highU;
        boolean any = false;
        for (Reading r : points) {
            double ts = sec(at(r));
            if (ts < winStart || ts > winEnd) continue;
            any = true;
            dataMax = Math.max(dataMax, r.in(mmol).doubleValue());
        }
        if (!any) for (Reading r : points) dataMax = Math.max(dataMax, r.in(mmol).doubleValue());
        double step = mmol ? 2 : 50;
        double top = Math.max(step, Math.ceil(dataMax * 1.08 / step) * step);

        // Colour bands.
        drawBand(c, left, right, low, high, top, 0, lowU, style.band(style.low));
        drawBand(c, left, right, low, high, top, lowU, highU, style.band(style.inRange));
        drawBand(c, left, right, low, high, top, highU, top, style.band(style.high));

        // Grid + value labels.
        for (double v = 0; v <= top + 0.001; v += step) {
            float y = yOf(v, top, low, high);
            c.drawLine(left, y, right, y, grid);
            c.drawText(trim(v), 4 * dp, y + 4 * dp, text);
        }
        drawTimeAxis(c, left, right, span);

        // Clip the plot area so the zoomed/panned line and points stay inside it.
        c.save();
        c.clipRect(left, high, right, low);
        line.setColor(style.line);
        float px = 0, py = 0;
        boolean first = true;
        for (int i = points.size() - 1; i >= 0; i--) { // oldest to newest for a left-to-right line
            Reading r = points.get(i);
            float x = (float) (left + plotWidth() * (sec(at(r)) - winStart) / span);
            float y = yOf(r.in(mmol).doubleValue(), top, low, high);
            if (!first) c.drawLine(px, py, x, y, line);
            px = x; py = y; first = false;
        }
        for (int i = 0; i < points.size(); i++) {
            Reading r = points.get(i);
            float x = (float) (left + plotWidth() * (sec(at(r)) - winStart) / span);
            float y = yOf(r.in(mmol).doubleValue(), top, low, high);
            int color = colorFor(r);
            dot.setStyle(Paint.Style.FILL);
            dot.setColor(color);
            boolean newest = i == 0;
            c.drawCircle(x, y, (newest ? 5f : 3f) * dp, dot);
            if (newest) { // a ring in the point's own colour marks the most recent reading
                dot.setStyle(Paint.Style.STROKE);
                dot.setStrokeWidth(2f * dp);
                dot.setColor((color & 0x00FFFFFF) | 0xAA000000);
                c.drawCircle(x, y, 8f * dp, dot);
            }
        }
        c.restore();
    }

    private int colorFor(Reading r) {
        switch (Zone.of(r.in(false), lowMgdl, highMgdl)) {
            case LOW: return style.low;
            case HIGH: return style.high;
            default: return style.inRange;
        }
    }

    private float yOf(double v, double top, float low, float high) {
        return (float) (low - (low - high) * v / top);
    }

    private void drawBand(Canvas c, float left, float right, float low, float high,
            double top, double from, double to, int fill) {
        if (to <= from || from >= top) return;
        band.setColor(fill);
        c.drawRect(left, yOf(Math.min(to, top), top, low, high), right, yOf(Math.max(from, 0), top, low, high), band);
    }

    private void drawTimeAxis(Canvas c, float left, float right, double span) {
        double days = span / 86400;
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(days <= 2 ? "HH:mm" : days > 120 ? "MMM" : "MMM d");
        int ticks = 4;
        float baseline = getHeight() - 6 * dp;
        for (int i = 0; i <= ticks; i++) {
            LocalDateTime t = LocalDateTime.ofEpochSecond((long) (winStart + span * i / ticks), 0, ZoneOffset.UTC);
            float x = left + (right - left) * i / ticks;
            String s = fmt.format(t);
            float w = text.measureText(s);
            float tx = i == 0 ? x : i == ticks ? x - w : x - w / 2;
            tx = Math.max(left, Math.min(tx, right - w));
            c.drawText(s, tx, baseline, text);
        }
    }

    private static String trim(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }
}
