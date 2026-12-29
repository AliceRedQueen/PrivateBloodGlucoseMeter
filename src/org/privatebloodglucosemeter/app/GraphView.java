package org.privatebloodglucosemeter.app;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.privatebloodglucosemeter.core.Reading;

/** The 14 days up to the newest reading. No target bands: the app gives no advice. */
final class GraphView extends View {
    private static final int DAYS = 14;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d");
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final List<Reading> points = new ArrayList<>();
    private boolean mmol;

    GraphView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        TypedArray a = c.obtainStyledAttributes(new int[] {android.R.attr.colorAccent, android.R.attr.textColorSecondary});
        line.setColor(a.getColor(0, 0xFF0B8090));
        text.setColor(a.getColor(1, 0xFF808080));
        a.recycle();
        line.setStrokeWidth(1.5f * dp);
        text.setTextSize(12 * dp);
        grid.setColor(0x40808080);
        grid.setStrokeWidth(dp);
    }

    void show(List<Reading> newestFirst, boolean mmol) {
        this.mmol = mmol;
        points.clear();
        for (Reading r : newestFirst) {
            if (!r.isPlottable()) continue;
            if (!points.isEmpty() && r.baseTime.isBefore(points.get(0).baseTime.minusDays(DAYS))) break;
            points.add(r);
        }
        setContentDescription(points.isEmpty() ? "No readings to graph" : "Graph of " + points.size() + " readings");
        invalidate();
    }

    /** Places every point on the meter's current clock, so a clock change does not bend the line. */
    private LocalDateTime at(Reading r) { return r.baseTime.plusMinutes(points.get(0).offsetMinutes); }

    private static long sec(LocalDateTime t) { return t.toEpochSecond(ZoneOffset.UTC); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (points.isEmpty()) {
            c.drawText("No readings to graph yet", 8 * dp, getHeight() / 2f, text);
            return;
        }
        float step = mmol ? 5 : 100, top = step;
        for (Reading r : points) while (r.in(mmol).floatValue() > top) top += step;
        float left = 36 * dp, right = getWidth() - 8 * dp, high = 14 * dp, low = getHeight() - 22 * dp;
        for (float v = 0; v <= top; v += step) {
            float y = low - (low - high) * v / top;
            c.drawLine(left, y, right, y, grid);
            c.drawText(String.valueOf((int) v), 4 * dp, y + 4 * dp, text);
        }
        LocalDateTime end = at(points.get(0)), start = end.minusDays(DAYS);
        c.drawText(DAY.format(start), left, getHeight() - 4 * dp, text);
        String e = DAY.format(end);
        c.drawText(e, right - text.measureText(e), getHeight() - 4 * dp, text);
        float px = 0, py = 0;
        for (int i = 0; i < points.size(); i++) {
            Reading r = points.get(i);
            float x = left + (right - left) * (sec(at(r)) - sec(start)) / (DAYS * 86400f);
            float y = low - (low - high) * r.in(mmol).floatValue() / top;
            if (i > 0) c.drawLine(px, py, x, y, line);
            c.drawCircle(x, y, 3 * dp, line);
            px = x;
            py = y;
        }
    }
}
