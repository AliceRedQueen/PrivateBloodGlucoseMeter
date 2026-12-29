package org.privatebloodglucosemeter.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/**
 * A small, self-contained HSV colour picker: a saturation/value square and a hue strip.
 * No third-party library and no layout resources, so it stays auditable and builds with the CLI.
 */
final class ColorPickerView extends View {
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint preview = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] hsv = {0f, 1f, 1f};
    private final RectF sv = new RectF(), hue = new RectF(), swatch = new RectF();

    ColorPickerView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(2f * dp);
    }

    void setColor(int color) { Color.colorToHSV(color | 0xFF000000, hsv); invalidate(); }
    int getColor() { return Color.HSVToColor(hsv); }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, (int) (220 * dp));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float pad = 8 * dp, hueW = 30 * dp, swatchH = 28 * dp;
        sv.set(pad, pad, w - hueW - 2 * pad, h - pad - swatchH - pad);
        hue.set(w - hueW - pad, pad, w - pad, sv.bottom);
        swatch.set(pad, sv.bottom + pad, w - pad, h - pad);
        int[] hues = new int[7];
        for (int i = 0; i < hues.length; i++) hues[i] = Color.HSVToColor(new float[] {i * 60f, 1f, 1f});
        huePaintShader = new LinearGradient(0, hue.top, 0, hue.bottom, hues, null, Shader.TileMode.CLAMP);
    }

    private Shader huePaintShader;

    @Override protected void onDraw(Canvas c) {
        // Saturation/value square for the current hue.
        int pureHue = Color.HSVToColor(new float[] {hsv[0], 1f, 1f});
        Shader sat = new LinearGradient(sv.left, 0, sv.right, 0, Color.WHITE, pureHue, Shader.TileMode.CLAMP);
        Shader val = new LinearGradient(0, sv.top, 0, sv.bottom, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
        fill.setShader(new ComposeShader(sat, val, PorterDuff.Mode.SRC_OVER));
        c.drawRect(sv, fill);
        fill.setShader(null);

        // Hue strip.
        fill.setShader(huePaintShader);
        c.drawRect(hue, fill);
        fill.setShader(null);

        // Preview swatch of the chosen colour.
        preview.setColor(getColor());
        c.drawRect(swatch, preview);
        mark.setColor(0x80FFFFFF);
        c.drawRect(swatch, mark);

        // Selectors.
        float sx = sv.left + hsv[1] * sv.width();
        float sy = sv.top + (1 - hsv[2]) * sv.height();
        mark.setColor(hsv[2] > 0.5f && hsv[1] < 0.5f ? 0xFF000000 : 0xFFFFFFFF);
        c.drawCircle(sx, sy, 6 * dp, mark);
        float hy = hue.top + hsv[0] / 360f * hue.height();
        c.drawRect(hue.left - 2 * dp, hy - 2 * dp, hue.right + 2 * dp, hy + 2 * dp, mark);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        if (x >= hue.left - 8 * dp) {
            hsv[0] = clamp((y - hue.top) / hue.height()) * 360f;
        } else {
            hsv[1] = clamp((x - sv.left) / sv.width());
            hsv[2] = 1 - clamp((y - sv.top) / sv.height());
        }
        invalidate();
        return true;
    }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
