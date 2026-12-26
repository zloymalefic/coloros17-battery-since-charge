package io.github.sincecharge;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure period arithmetic, kept free of Android classes so CI can test it. */
final class Period {
    /** The system stores battery statistics in half-hour blocks. */
    static final long BLOCK = 30 * 60_000L;

    private static final Pattern ACTIVE =
            Pattern.compile("ActiveTime:.*\\bon=(-?\\d+),\\s*off=(-?\\d+)");

    private static final Pattern DRAIN = Pattern.compile("mDrainLevel=(\\d+)");

    private Period() {}

    /** Start of the half hour that contains {@code now} in local time. */
    static long slot(long now, long zoneOffset) {
        return Math.floorDiv(now + zoneOffset, BLOCK) * BLOCK - zoneOffset;
    }

    /** Number of finished blocks between start and slot, rounded to the nearest block. */
    static int blocks(long start, long slot) {
        if (start >= slot) return 0;
        return (int) ((slot - start + BLOCK / 2) / BLOCK);
    }

    /** Block {@code id} was written at its end, and {@code lastId} was written at {@code slot}. */
    static long endOfBlock(int id, int lastId, long slot) {
        return slot - (long) (lastId - id) * BLOCK;
    }

    /** @return {on, off} in milliseconds, or null when the summary holds no screen time. */
    static long[] screenTimes(String summary) {
        if (summary == null) return null;
        Matcher m = ACTIVE.matcher(summary);
        if (!m.find()) return null;
        long on = Long.parseLong(m.group(1));
        long off = Long.parseLong(m.group(2));
        return on < 0 || off < 0 ? null : new long[] {on, off};
    }

    /** @return battery used in percent of capacity, or -1 when unknown. */
    static int used(String summary) {
        if (summary == null) return -1;
        Matcher m = DRAIN.matcher(summary);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * True when stored blocks reach back to the start of the period.
     *
     * @param ids block ids that exist on disk
     */
    static boolean covered(int[] ids, int lastId, int blocks) {
        if (blocks == 0) return true;
        int oldest = Integer.MAX_VALUE;
        int inside = 0;
        for (int id : ids) {
            oldest = Math.min(oldest, id);
            if (id > lastId - blocks && id <= lastId) inside++;
        }
        return inside > 0 && oldest <= lastId - blocks + 1;
    }
}
