package io.github.sincecharge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** Drain rates, the forecast and the charge history. Free of Android classes for CI. */
final class Stats {
    static final int NIGHT_END = 7;
    static final int SCREEN = 0;
    static final int IDLE = 1;
    static final int NIGHT = 2;

    private static final double HOUR = Chart.HOUR;
    /** Below these the numbers would be mostly rounding noise. */
    private static final int MIN_DROP = 5;
    private static final long MIN_TIME = 2 * Chart.HOUR;
    private static final long MIN_SCREEN = 10 * 60_000L;
    private static final int MIN_CHARGE = 3;
    /** A longer pause splits one charge into two. */
    private static final long MAX_PAUSE = 2 * Period.BLOCK;

    /** Battery level at the end of a stored block. */
    static final class Level {
        final long end;
        final int level;

        Level(long end, int level) {
            this.end = end;
            this.level = level;
        }
    }

    static final class Charge {
        long start;
        long end;
        int from;
        int to;
        boolean ongoing;
    }

    /** Whole percents by day with the screen on, by day with it off, and at night. */
    int[] shares;
    /** Percent per hour for the same three, or -1 when there was no such time. */
    final double[] rates = {-1, -1, -1};
    /** Enough data for the forecast. */
    boolean forecast;
    /** Percent per millisecond at the average pace. */
    double pace;
    /** Milliseconds of continuous screen time left, or -1. */
    long screenLeft = -1;
    /** When the battery runs out at the average pace. */
    long emptyAt;
    /** Milliseconds of screen time that a full charge gives at this pace. */
    long perCharge;
    /** Measured drop in percent and the time it took, for the log. */
    int drop;
    long time;

    /**
     * The level is only known in whole percents every half hour. The rate with the screen off
     * comes from blocks where it stayed off, and the rest of the drop is the screen's.
     *
     * @param blocks blocks since the last charge to 100 %, the unfinished one last
     * @param used the stock total in percent, which the shares must add up to, or -1
     */
    static Stats of(List<Chart.Block> blocks, long now, boolean charging, int used,
            TimeZone zone) {
        Stats s = new Stats();
        double[] drops = new double[3];
        long[] times = new long[3];
        double idleDrop = 0;
        long idleTime = 0;
        double nightIdleDrop = 0;
        long nightIdleTime = 0;
        long screen = 0;
        int dayDrop = 0;
        int previous = 100;
        boolean full = true;
        for (int i = 0; i < blocks.size(); i++) {
            Chart.Block b = blocks.get(i);
            int before = previous;
            previous = b.level;
            if (b.level < 0 || before < 0) continue;
            // Kept on the charger after reaching 100 %.
            if (full && b.level >= 100) continue;
            full = false;
            if (b.level > before || charging && i == blocks.size() - 1) continue;
            long length = Math.max(0, Math.min(now, b.start + Period.BLOCK) - b.start);
            long on = Math.min(b.on, length);
            int lost = before - b.level;
            int hour = (int) Math.floorMod(
                    Math.floorDiv(b.start + zone.getOffset(b.start), Chart.HOUR), 24L);
            boolean idle = on < 60_000L;
            s.drop += lost;
            s.time += length;
            screen += on;
            if (hour < NIGHT_END) {
                drops[NIGHT] += lost;
                times[NIGHT] += length;
                if (idle) {
                    nightIdleDrop += lost;
                    nightIdleTime += length;
                }
            } else {
                dayDrop += lost;
                times[SCREEN] += on;
                times[IDLE] += length - on;
                if (idle) {
                    idleDrop += lost;
                    idleTime += length;
                }
            }
        }
        if (idleTime < MIN_TIME) {
            idleDrop += nightIdleDrop;
            idleTime += nightIdleTime;
        }
        if (s.drop < MIN_DROP || s.time < MIN_TIME) return s;

        if (idleTime >= MIN_TIME || times[SCREEN] < MIN_SCREEN) {
            drops[IDLE] = times[SCREEN] < MIN_SCREEN ? dayDrop
                    : Math.min(dayDrop, idleDrop / idleTime * times[IDLE]);
            drops[SCREEN] = dayDrop - drops[IDLE];
            for (int i = 0; i < 3; i++) {
                if (times[i] >= MIN_SCREEN) s.rates[i] = drops[i] / (times[i] / HOUR);
            }
            s.shares = share(drops, used > 0 ? used : s.drop);
        }

        int level = previous;
        if (level > 0) {
            s.forecast = true;
            s.pace = s.drop / (double) s.time;
            s.emptyAt = now + Math.round(level / s.pace);
            if (s.rates[SCREEN] > 0) {
                s.screenLeft = Math.round(level / s.rates[SCREEN] * HOUR);
            }
            s.perCharge = Math.round(screen * 100.0 / s.drop);
        }
        return s;
    }

    /** Scales the parts to a whole total and rounds them so that they still add up to it. */
    static int[] share(double[] parts, int total) {
        double sum = 0;
        for (double part : parts) sum += part;
        int[] result = new int[parts.length];
        if (sum <= 0) return result;
        double[] rest = new double[parts.length];
        int left = total;
        for (int i = 0; i < parts.length; i++) {
            double exact = parts[i] / sum * total;
            result[i] = (int) Math.floor(exact);
            rest[i] = exact - result[i];
            left -= result[i];
        }
        for (; left > 0; left--) {
            int best = 0;
            for (int i = 1; i < rest.length; i++) if (rest[i] > rest[best]) best = i;
            result[best]++;
            rest[best] = -1;
        }
        return result;
    }

    /** @return charges, newest first. The levels must be in order of time. */
    static List<Charge> charges(List<Level> levels, boolean chargingNow, int limit) {
        List<Charge> result = new ArrayList<>();
        Level previous = null;
        Charge open = null;
        for (Level next : levels) {
            if (next.level < 0) continue;
            if (previous != null) {
                if (open != null && (next.level < previous.level
                        || next.end - open.end > MAX_PAUSE + Period.BLOCK)) {
                    open = null;
                }
                if (next.level > previous.level) {
                    if (open == null) {
                        open = new Charge();
                        open.start = Math.max(previous.end, next.end - Period.BLOCK);
                        open.from = previous.level;
                        result.add(open);
                    }
                    open.to = next.level;
                    open.end = next.end;
                }
            }
            previous = next;
        }
        if (open != null) open.ongoing = chargingNow;
        result.removeIf(c -> c.to - c.from < MIN_CHARGE);
        Collections.reverse(result);
        return new ArrayList<>(result.subList(0, Math.min(limit, result.size())));
    }
}
