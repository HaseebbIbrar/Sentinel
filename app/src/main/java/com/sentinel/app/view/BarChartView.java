package com.sentinel.app.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Small dependency-free bar chart. Vertical (e.g. 24 hours) or horizontal (e.g. categories with
 * labels). One bar can be highlighted (e.g. the current hour).
 */
public class BarChartView extends View {
    private final List<String> labels = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean horizontal;
    private int color = 0xFF22D3EE;
    private int highlightColor = 0xFFF43F5E;
    private int highlight = -1;
    private int labelEvery = 1;

    public BarChartView(Context c) { this(c, null); }

    public BarChartView(Context c, AttributeSet a) {
        super(c, a);
        text.setColor(0xFF8FA6BF);
        text.setTextSize(sp(10));
        valueText.setColor(0xFFE6F1FA);
        valueText.setTextSize(sp(11));
    }

    public void setData(List<String> l, List<Double> v, boolean horizontal) {
        labels.clear();
        values.clear();
        labels.addAll(l);
        values.addAll(v);
        this.horizontal = horizontal;
        requestLayout();
        invalidate();
    }

    public void setHighlight(int index) { highlight = index; invalidate(); }

    public void setColor(int c) { color = c; invalidate(); }

    public void setLabelEvery(int n) { labelEvery = Math.max(1, n); invalidate(); }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = horizontal ? (int) (values.size() * dp(26) + dp(4)) : (int) dp(150);
        setMeasuredDimension(w, resolveSize(h, hSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (values.isEmpty()) return;
        double max = 0;
        for (double v : values) max = Math.max(max, v);
        if (max <= 0) max = 1;
        if (horizontal) drawHorizontal(canvas, max); else drawVertical(canvas, max);
    }

    private void drawVertical(Canvas c, double max) {
        float labelH = sp(14);
        float h = getHeight() - labelH;
        float slot = (float) getWidth() / values.size();
        float gap = Math.min(dp(3), slot * 0.25f);
        for (int i = 0; i < values.size(); i++) {
            float bh = (float) (h * values.get(i) / max);
            float left = i * slot + gap / 2;
            rect.set(left, h - bh, left + slot - gap, h);
            bar.setColor(i == highlight ? highlightColor : color);
            c.drawRoundRect(rect, dp(2), dp(2), bar);
            if (i % labelEvery == 0 && i < labels.size()) {
                String l = labels.get(i);
                c.drawText(l, left + (slot - gap) / 2 - text.measureText(l) / 2, getHeight() - sp(2), text);
            }
        }
    }

    private void drawHorizontal(Canvas c, double max) {
        float labelW = getWidth() * 0.42f;
        float valueW = dp(48);
        float barMax = getWidth() - labelW - valueW;
        float row = dp(26);
        for (int i = 0; i < values.size(); i++) {
            float top = i * row + dp(4);
            String l = i < labels.size() ? labels.get(i) : "";
            while (text.measureText(l) > labelW - dp(6) && l.length() > 3) l = l.substring(0, l.length() - 2) + "…";
            text.setTextSize(sp(11));
            c.drawText(l, 0, top + row * 0.62f, text);
            float bw = (float) (barMax * values.get(i) / max);
            rect.set(labelW, top + dp(4), labelW + Math.max(dp(2), bw), top + row - dp(6));
            bar.setColor(i == highlight ? highlightColor : color);
            c.drawRoundRect(rect, dp(3), dp(3), bar);
            String v = format(values.get(i));
            c.drawText(v, labelW + bw + dp(6), top + row * 0.62f, valueText);
        }
        text.setTextSize(sp(10));
    }

    private static String format(double v) {
        if (v >= 1000) return String.format(java.util.Locale.US, "%.1fk", v / 1000);
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }
}
