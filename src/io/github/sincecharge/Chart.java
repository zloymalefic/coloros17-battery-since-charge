package io.github.sincecharge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** Groups half-hour blocks into the bars of both graphs. Free of Android classes for CI. */
final class Chart {
    static final long HOUR = 3_600_000L;
    private static final int MAX_BARS = 36;
    private static final int[] STEPS = {1, 2, 3, 4, 6, 12, 24};

    /** One stored half hour, or the unfinished current one. */
    static final class Block {
        final long start;
        /** Battery level at the end of the block, or -1 when unknown. */
        final int level;
        final long on;
        final long off;

        Block(long start, int level, long on, long off) {
            this.start = start;
            this.level = level;
            this.on = on;
            this.off = off;
        }
    }

    static final class Bar {
        /** Hour of day at the left edge, local time. */
        int hour;
        long start;
        int level = -1;
        boolean charged;
        long on;
        long off;
    }

    final int step;
    final List<Bar> bars = new ArrayList<>();

    private Chart(int step) {
        this.step = step;
    }

    static Chart build(List<Block> blocks, boolean chargingNow, TimeZone zone) {
        int hours = blocks.size() / 2 + 1;
        int step = STEPS[STEPS.length - 1];
        for (int candidate : STEPS) {
            if ((hours + candidate - 1) / candidate <= MAX_BARS) {
                step = candidate;
                break;
            }
        }
        Chart chart = new Chart(step);
        long size = step * HOUR;
        long lastKey = Long.MIN_VALUE;
        Bar bar = null;
        for (Block block : blocks) {
            long offset = zone.getOffset(block.start);
            long key = Math.floorDiv(block.start + offset, size);
            if (bar == null || key != lastKey) {
                bar = new Bar();
                bar.start = key * size - offset;
                bar.hour = (int) Math.floorMod(key * step, 24L);
                chart.bars.add(bar);
                lastKey = key;
            }
            if (block.level >= 0) bar.level = block.level;
            bar.on += block.on;
            bar.off += block.off;
        }
        int previous = -1;
        for (Bar b : chart.bars) {
            if (b.level < 0) continue;
            b.charged = previous >= 0 && b.level > previous;
            previous = b.level;
        }
        if (bar != null && chargingNow) bar.charged = true;
        return chart;
    }

    /** Block file: int, long on, long off, little endian. @return {on, off} or null. */
    static long[] blockTimes(byte[] file) {
        if (file == null || file.length < 20) return null;
        ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        long on = data.getLong(4);
        long off = data.getLong(12);
        if (on < 0 || off < 0) return null;
        on = Math.min(on, Period.BLOCK);
        return new long[] {on, Math.min(off, Period.BLOCK - on)};
    }
}
