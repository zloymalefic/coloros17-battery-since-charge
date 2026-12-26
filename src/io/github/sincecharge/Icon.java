package io.github.sincecharge;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Line icons on a 24 x 24 grid, optionally on a tinted circle. */
final class Icon extends Drawable {
    enum Shape { SCREEN, SCREEN_OFF, MOON, STATS, NEXT, BACK }

    private final Shape shape;
    private final int circle;
    private final float share;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path scaled = new Path();

    /**
     * @param circle color behind the icon, or 0
     * @param share size of the icon relative to the bounds
     */
    Icon(Shape shape, int color, int circle, float share) {
        this.shape = shape;
        this.circle = circle;
        this.share = share;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        fill.setColor(circle);
        build();
    }

    private void line(float... points) {
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
    }

    private void build() {
        switch (shape) {
            case SCREEN:
                path.addRoundRect(5, 1.8f, 19, 22.2f, 3, 3, Path.Direction.CW);
                path.addCircle(12, 12, 1.4f, Path.Direction.CW);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI / 4 * i;
                    float x = (float) Math.cos(angle);
                    float y = (float) Math.sin(angle);
                    line(12 + x * 3.7f, 12 + y * 3.7f, 12 + x * 4.3f, 12 + y * 4.3f);
                }
                break;
            case SCREEN_OFF:
                path.moveTo(5, 7);
                path.lineTo(5, 19.2f);
                path.arcTo(5, 16.2f, 11, 22.2f, 180, -90, false);
                path.lineTo(16, 22.2f);
                path.arcTo(13, 16.2f, 19, 22.2f, 90, -78, false);
                path.moveTo(19, 15);
                path.lineTo(19, 4.8f);
                path.arcTo(13, 1.8f, 19, 7.8f, 0, -90, false);
                path.lineTo(8, 1.8f);
                path.arcTo(5, 1.8f, 11, 7.8f, 270, -53, false);
                line(2.5f, 3.5f, 21.5f, 20.5f);
                break;
            case MOON:
                Path cut = new Path();
                path.addCircle(12, 12, 8.5f, Path.Direction.CW);
                cut.addCircle(16.2f, 7.8f, 7.4f, Path.Direction.CW);
                path.op(cut, Path.Op.DIFFERENCE);
                break;
            case STATS:
                line(5, 20, 5, 13);
                line(12, 20, 12, 4);
                line(19, 20, 19, 9);
                break;
            case NEXT:
                line(9, 5, 16, 12, 9, 19);
                break;
            case BACK:
                line(20, 12, 4, 12);
                line(10, 5, 3, 12, 10, 19);
                break;
        }
    }

    @Override
    public void draw(Canvas canvas) {
        float size = Math.min(getBounds().width(), getBounds().height());
        float x = getBounds().exactCenterX();
        float y = getBounds().exactCenterY();
        if (circle != 0) canvas.drawCircle(x, y, size / 2, fill);
        // A path drawn on a scaled canvas gets rough edges, so the path itself is scaled.
        float scale = size * share / 24;
        Matrix matrix = new Matrix();
        matrix.setTranslate(-12, -12);
        matrix.postScale(scale, scale);
        matrix.postTranslate(x, y);
        path.transform(matrix, scaled);
        stroke.setStrokeWidth(1.8f * scale);
        canvas.drawPath(scaled, stroke);
    }

    @Override
    public void setAlpha(int alpha) {
        stroke.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        stroke.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
