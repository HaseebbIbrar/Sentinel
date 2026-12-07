package com.sentinel.app.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * Animated radar: rotating sweep, range rings, and "blips" (hotspot zones) placed by their real
 * bearing and distance from the centre. A blip flares up when the sweep passes over it.
 * Used on the splash screen (decorative blips) and on the Safety Radar (real nearby zones).
 */
public class RadarView extends View {

    public static class Blip {
        final float bearingDeg;   // 0 = north, clockwise
        final float distance01;   // 0 = centre, 1 = outer ring
        final int color;
        final float size;
        public Blip(float bearingDeg, float distance01, int color, float size) {
            this.bearingDeg = bearingDeg;
            this.distance01 = Math.max(0f, Math.min(1f, distance01));
            this.color = color;
            this.size = size;
        }
    }

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweepLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centre = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint levelRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Blip> blips = new ArrayList<>();
    private final Matrix matrix = new Matrix();

    private float angle;          // current sweep angle, degrees, 0 = north
    private int accent = 0xFF22D3EE;
    private int levelColor = 0;   // 0 = no outer level ring
    private ValueAnimator animator;
    private SweepGradient gradient;

    public RadarView(Context c) { this(c, null); }

    public RadarView(Context c, AttributeSet a) {
        super(c, a);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(1.2f));
        cross.setStyle(Paint.Style.STROKE);
        cross.setStrokeWidth(dp(0.8f));
        sweepLine.setStrokeWidth(dp(2f));
        sweepLine.setStrokeCap(Paint.Cap.ROUND);
        levelRing.setStyle(Paint.Style.STROKE);
        levelRing.setStrokeWidth(dp(5f));
        applyAccent();
    }

    public void setAccent(int color) {
        accent = color;
        gradient = null;
        applyAccent();
        invalidate();
    }

    /** Outer ring colour showing the current risk level (0 to hide). */
    public void setLevelColor(int color) {
        levelColor = color;
        invalidate();
    }

    public void setBlips(List<Blip> list) {
        blips.clear();
        if (list != null) blips.addAll(list);
        invalidate();
    }

    private void applyAccent() {
        ring.setColor(withAlpha(accent, 0x55));
        cross.setColor(withAlpha(accent, 0x30));
        sweepLine.setColor(accent);
        centre.setColor(accent);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(3200);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            angle = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        gradient = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) - dp(8);
        if (r <= 0) return;

        if (levelColor != 0) {
            levelRing.setColor(levelColor);
            canvas.drawCircle(cx, cy, r + dp(3), levelRing);
        }
        for (int i = 1; i <= 4; i++) canvas.drawCircle(cx, cy, r * i / 4f, ring);
        canvas.drawLine(cx - r, cy, cx + r, cy, cross);
        canvas.drawLine(cx, cy - r, cx, cy + r, cross);

        // sweep: a fading wedge trailing the line
        if (gradient == null) {
            gradient = new SweepGradient(cx, cy,
                    new int[]{Color.TRANSPARENT, Color.TRANSPARENT, withAlpha(accent, 0x70)},
                    new float[]{0f, 0.75f, 1f});
        }
        matrix.reset();
        matrix.setRotate(angle - 90, cx, cy); // SweepGradient starts at 3 o'clock; our 0 is north
        gradient.setLocalMatrix(matrix);
        sweep.setShader(gradient);
        canvas.drawCircle(cx, cy, r, sweep);
        double a = Math.toRadians(angle - 90);
        canvas.drawLine(cx, cy, cx + (float) (r * Math.cos(a)), cy + (float) (r * Math.sin(a)), sweepLine);

        for (Blip b : blips) {
            double ba = Math.toRadians(b.bearingDeg - 90);
            float bx = cx + (float) (r * b.distance01 * Math.cos(ba));
            float by = cy + (float) (r * b.distance01 * Math.sin(ba));
            float since = ((angle - b.bearingDeg) % 360 + 360) % 360; // degrees since the sweep passed
            float flare = Math.max(0f, 1f - since / 240f);
            float size = dp(b.size);
            glow.setColor(withAlpha(b.color, (int) (40 + 120 * flare)));
            canvas.drawCircle(bx, by, size * (1.6f + flare), glow);
            blipPaint.setColor(withAlpha(b.color, (int) (150 + 105 * flare)));
            canvas.drawCircle(bx, by, size, blipPaint);
        }
        canvas.drawCircle(cx, cy, dp(4), centre);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
