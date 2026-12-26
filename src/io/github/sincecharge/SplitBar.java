package io.github.sincecharge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** One horizontal bar made of colored parts with small gaps. */
final class SplitBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final float height;
    private double[] parts = {};
    private int[] colors = {};

    SplitBar(Context context, float heightDp) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        height = heightDp;
        setForceDarkAllowed(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @param shares parts of the full width, at most 1 in total. Color 0 leaves a gap. */
    void set(double[] shares, int[] partColors) {
        parts = shares;
        colors = partColors;
        invalidate();
    }

    @Override
    protected void onMeasure(int width, int unused) {
        setMeasuredDimension(MeasureSpec.getSize(width), Math.round(height * dp));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int shown = 0;
        for (double part : parts) if (part > 0) shown++;
        float gap = 2 * dp;
        float width = getWidth() - gap * Math.max(0, shown - 1);
        float radius = Math.min(4 * dp, getHeight() / 2f);
        boolean mirrored = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float x = 0;
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] <= 0) continue;
            float size = Math.max(3 * dp, (float) (parts[i] * width));
            float end = Math.min(getWidth(), x + size);
            if (colors[i] != 0) {
                paint.setColor(colors[i]);
                float left = mirrored ? getWidth() - end : x;
                float right = mirrored ? getWidth() - x : end;
                canvas.drawRoundRect(left, 0, right, getHeight(), radius, radius, paint);
            }
            x = end + gap;
        }
    }
}
