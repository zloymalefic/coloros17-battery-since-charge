package io.github.sincecharge;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.text.format.DateFormat;
import android.view.View;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Bar graph with the proportions and colors of the stock "Today" graphs. */
final class GraphView extends View {
    private static final float HEIGHT = 146;
    private static final float TOP = 27;
    private static final float BOTTOM = 33;
    private static final float SIDE = 16;
    private static final float LABELS = 36;
    private static final float TIME_TOP = 119;
    private static final int MIN_SLOTS = 12;
    private static final int FORECAST_HOURS = 12;

    private final Res res;
    private final boolean levels;
    private final float dp;
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int[] main;
    private final int[] charged;
    private final int background;
    private final Paint dashes = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Chart chart;
    /** Expected drop in percent per millisecond, or 0 for no forecast. */
    private double pace;

    /** @param levels true for the battery level, false for screen activity */
    GraphView(Res res, boolean levels) {
        super(res.context);
        this.res = res;
        this.levels = levels;
        dp = getResources().getDisplayMetrics().density;
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(0.6f * dp);
        grid.setColor(res.color("curve_y_label_line_color"));
        text.setTextSize(10 * dp);
        text.setColor(res.color("curve_y_label_color"));
        text.setFontVariationSettings("'wght' 500");
        main = levels
                ? new int[] {res.color("curve_theme_discharge_color"),
                        res.color("curve_theme_discharge_color2")}
                : new int[] {res.color("time_curve_theme_fg_color"),
                        res.color("time_curve_theme_fg_color2")};
        charged = new int[] {res.color("curve_theme_green_color"),
                res.color("curve_theme_green_color2")};
        background = res.color("time_curve_theme_bg_color");
        dashes.setStyle(Paint.Style.STROKE);
        dashes.setStrokeWidth(0.8f * dp);
        dashes.setColor(main[0]);
        dashes.setPathEffect(new DashPathEffect(new float[] {2 * dp, 2 * dp}, 0));
        setForceDarkAllowed(false);
    }

    void setChart(Chart value, double expectedPace) {
        chart = value;
        pace = expectedPace;
        invalidate();
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Math.round(HEIGHT * dp));
    }

    private float y(float share) {
        return (TOP + (HEIGHT - TOP - BOTTOM) * (1 - Math.max(0, Math.min(1, share)))) * dp;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (chart == null || chart.bars.isEmpty()) return;
        String[] labels = labels();
        float labelWidth = LABELS * dp;
        for (String label : labels) labelWidth = Math.max(labelWidth, text.measureText(label));
        float left = SIDE * dp;
        float width = getWidth() - labelWidth - 2 * SIDE * dp;

        Paint.FontMetrics metrics = text.getFontMetrics();
        text.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i < 3; i++) {
            float line = y(i / 2f);
            canvas.drawLine(left, line, left + width, line, grid);
            canvas.drawText(labels[i], getWidth() - SIDE * dp,
                    line - (metrics.ascent + metrics.descent) / 2, text);
        }

        int count = chart.bars.size();
        int ahead = pace > 0 ? Math.max(1, FORECAST_HOURS / chart.step) : 0;
        float slot = width / Math.max(MIN_SLOTS, count + ahead);
        float half = Math.min(16 * dp, slot * 0.6f) / 2;
        float full = chart.step * (float) Chart.HOUR;
        for (int i = 0; i < count; i++) {
            Chart.Bar bar = chart.bars.get(i);
            float center = left + slot * (i + 0.5f);
            if (levels) {
                if (bar.level > 0) {
                    draw(canvas, center, half, y(bar.level / 100f), y(0),
                            bar.charged ? charged : main);
                }
                continue;
            }
            float on = y(bar.on / full);
            if (bar.off > 0) {
                draw(canvas, center, half, y((bar.on + bar.off) / full),
                        Math.min(y(0), on + radius()), new int[] {background, background});
            }
            if (bar.on > 0) draw(canvas, center, half, on, y(0), main);
        }
        for (int i = 1; i <= ahead; i++) {
            double level = chart.bars.get(count - 1).level - pace * full * i;
            if (level <= 1) break;
            float center = left + slot * (count - 0.5f + i);
            float inset = dashes.getStrokeWidth() / 2;
            path.reset();
            path.addRoundRect(center - half + inset, y((float) level / 100) + inset,
                    center + half - inset, y(0), radius(), radius(), Path.Direction.CW);
            canvas.drawPath(path, dashes);
        }
        drawTimes(canvas, left, slot, metrics, ahead);
    }

    private float radius() {
        return 1.6f * dp;
    }

    private void draw(Canvas canvas, float center, float half, float top, float bottom,
            int[] colors) {
        if (bottom - top < 0.5f) return;
        float r = Math.min(radius(), bottom - top);
        path.reset();
        path.addRoundRect(center - half, top, center + half, bottom,
                new float[] {r, r, r, r, 0, 0, 0, 0}, Path.Direction.CW);
        fill.setShader(new LinearGradient(0, top, 0, bottom, colors[0], colors[1],
                Shader.TileMode.CLAMP));
        canvas.drawPath(path, fill);
    }

    private void drawTimes(Canvas canvas, float left, float slot, Paint.FontMetrics metrics,
            int ahead) {
        text.setTextAlign(Paint.Align.CENTER);
        float baseline = TIME_TOP * dp - metrics.ascent - metrics.descent;
        int count = chart.bars.size();
        String now = res.string("battery_ui_now");
        float half = text.measureText(now) / 2;
        float center = Math.max(left + half, left + slot * (count - 0.5f));
        canvas.drawText(now, center, baseline, text);
        float limit = center - half;
        float after = center + half;

        boolean dates = count * chart.step > 48;
        int every = dates ? 24 : count > 13 ? 4 : 2;
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        SimpleDateFormat format = new SimpleDateFormat(dates ? "d.MM"
                : DateFormat.is24HourFormat(getContext()) ? "H" : "h a", locale);
        for (int i = count - 2; i >= 0; i--) {
            Chart.Bar bar = chart.bars.get(i);
            if (bar.hour % every != 0) continue;
            String label = format.format(new Date(bar.start));
            half = text.measureText(label) / 2;
            center = Math.max(left + half, left + slot * (i + 0.5f));
            if (center + half + 6 * dp > limit) continue;
            canvas.drawText(label, center, baseline, text);
            limit = center - half;
        }
        Chart.Bar last = chart.bars.get(count - 1);
        for (int i = 1; i <= ahead; i++) {
            if ((last.hour + i * chart.step) % 24 % every != 0) continue;
            String label = format.format(new Date(last.start + i * chart.step * Chart.HOUR));
            half = text.measureText(label) / 2;
            center = left + slot * (count - 0.5f + i);
            if (center - half - 6 * dp < after) continue;
            canvas.drawText(label, center, baseline, text);
            after = center + half;
        }
    }

    /** Labels for 0, a half and the full height. */
    private String[] labels() {
        if (levels) {
            NumberFormat percent = NumberFormat.getPercentInstance();
            return new String[] {percent.format(0), percent.format(0.5), percent.format(1)};
        }
        int minutes = chart.step * 60;
        return new String[] {time(0, minutes), time(minutes / 2, minutes), time(minutes, minutes)};
    }

    private String time(int minutes, int full) {
        return full >= 120 && full % 120 == 0
                ? res.string("one_key_time_hour", minutes / 60)
                : res.string("battery_history_minutes_no_seconds", minutes);
    }
}
