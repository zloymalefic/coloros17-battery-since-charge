package io.github.sincecharge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

public final class ChartTest {
    private static final long MIN = 60_000L;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static List<Chart.Block> blocks(long firstStart, int count) {
        List<Chart.Block> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new Chart.Block(firstStart + i * Period.BLOCK, 100 - i, 10 * MIN, 5 * MIN));
        }
        return list;
    }

    public static void main(String[] args) {
        TimeZone warsaw = TimeZone.getTimeZone("Europe/Warsaw");
        // 2026-12-25 11:00 in Warsaw, 48 stored blocks and the current one.
        long start = 1_798_192_800_000L;
        Chart day = Chart.build(blocks(start, 49), false, warsaw);
        check(day.step == 1, "hourly bars for a day");
        check(day.bars.size() == 25, "25 bars, got " + day.bars.size());
        check(day.bars.get(0).hour == 11, "first hour, got " + day.bars.get(0).hour);
        check(day.bars.get(13).hour == 0, "midnight");
        check(day.bars.get(0).level == 99, "level at the end of the hour");
        check(day.bars.get(0).on == 20 * MIN && day.bars.get(24).on == 10 * MIN, "sums");
        long on = 0;
        for (Chart.Bar b : day.bars) on += b.on;
        check(on == 490 * MIN, "nothing lost");

        // Starting at half past gives a half-filled first bar.
        Chart half = Chart.build(blocks(start + Period.BLOCK, 4), false, warsaw);
        check(half.bars.size() == 3 && half.bars.get(0).on == 10 * MIN, "half hour start");

        Chart week = Chart.build(blocks(start, 337), false, warsaw);
        check(week.bars.size() <= 37 && week.step == 6, "week step " + week.step);

        List<Chart.Block> charge = new ArrayList<>();
        int[] levels = {50, 48, 60, 80, -1, 78};
        for (int i = 0; i < levels.length; i++) {
            charge.add(new Chart.Block(start + i * Chart.HOUR, levels[i], 0, 0));
        }
        Chart c = Chart.build(charge, false, warsaw);
        check(!c.bars.get(1).charged && c.bars.get(2).charged && c.bars.get(3).charged
                && !c.bars.get(5).charged, "charging bars");
        check(c.bars.get(4).level == -1, "unknown level stays unknown");
        check(Chart.build(charge, true, warsaw).bars.get(5).charged, "charging now");

        byte[] file = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(1).putLong(25 * MIN).putLong(20 * MIN).array();
        long[] t = Chart.blockTimes(file);
        check(t[0] == 25 * MIN && t[1] == 5 * MIN, "block is capped at half an hour");
        check(Chart.blockTimes(new byte[8]) == null, "short file");
        check(Period.used("PowerSum=1.5, mDrainLevel=98, Fg") == 98, "used");
        check(Period.used("nothing") == -1, "used unknown");
        System.out.println("ChartTest passed");
    }
}
