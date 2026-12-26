package io.github.sincecharge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

public final class StatsTest {
    private static final long MIN = 60_000L;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long NOON = 1_798_200_000_000L;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static boolean near(double a, double b, double by) {
        return Math.abs(a - b) <= by;
    }

    private static void add(List<Chart.Block> list, int count, double[] level,
            long on, double perHour) {
        for (int i = 0; i < count; i++) {
            level[0] -= perHour / 2;
            list.add(new Chart.Block(NOON + list.size() * Period.BLOCK,
                    (int) Math.round(level[0]), on, 0));
        }
    }

    public static void main(String[] args) {
        check(NOON % 86_400_000L == 12 * Chart.HOUR, "noon");

        // 5 h of screen at 8 %/h, 7 h idle at 1 %/h, then a night at 1 %/h.
        List<Chart.Block> list = new ArrayList<>();
        double[] level = {100};
        add(list, 10, level, 30 * MIN, 8);
        add(list, 14, level, 0, 1);
        add(list, 14, level, 0, 1);
        long now = NOON + list.size() * Period.BLOCK;
        Stats s = Stats.of(list, now, false, 54, UTC);
        check(s.drop == 54, "drop " + s.drop);
        check(near(s.rates[0], 8, 0.3) && near(s.rates[1], 1, 0.2) && near(s.rates[2], 1, 0.2),
                "rates " + Arrays.toString(s.rates));
        check(s.shares[0] + s.shares[1] + s.shares[2] == 54, "shares add up");
        check(near(s.shares[0], 40, 1) && near(s.shares[2], 7, 1), "shares");
        check(s.forecast && near(s.screenLeft / (double) Chart.HOUR, 46 / 8.0, 0.3), "screen left");
        check(near((s.emptyAt - now) / (double) Chart.HOUR, 46 * 19 / 54.0, 0.1), "empty at");
        check(near(s.perCharge / (double) Chart.HOUR, 500 / 54.0, 0.1), "per charge");
        Stats scaled = Stats.of(list, now, false, 60, UTC);
        check(scaled.shares[0] + scaled.shares[1] + scaled.shares[2] == 60, "stock total");
        check(scaled.rates[0] == s.rates[0], "rates do not depend on the stock total");

        // Charging in between is not drain, and neither is time on the charger at 100 %.
        List<Chart.Block> charge = new ArrayList<>();
        int[] levels = {100, 100, 95, 90, 99, 94, 94, 94, 93, 93, 93};
        for (int i = 0; i < levels.length; i++) {
            charge.add(new Chart.Block(NOON + i * Period.BLOCK, levels[i],
                    i == 2 || i == 3 || i == 5 ? 30 * MIN : 0, 0));
        }
        Stats c = Stats.of(charge, NOON + 11 * Period.BLOCK, false, -1, UTC);
        check(c.drop == 16 && c.time == 8 * Period.BLOCK, "charge skipped " + c.drop);
        check(c.rates[2] == -1 && c.shares[2] == 0, "no night yet");

        check(!Stats.of(list.subList(0, 1), NOON + Period.BLOCK, false, 4, UTC).forecast,
                "too early");
        Stats busy = Stats.of(list.subList(0, 10), NOON + 10 * Period.BLOCK, false, 40, UTC);
        check(busy.shares == null && busy.forecast && busy.screenLeft == -1,
                "no idle time to compare with");
        // A missing level must not blame the next block for the whole gap.
        List<Chart.Block> gap = new ArrayList<>(list);
        gap.set(5, new Chart.Block(gap.get(5).start, -1, 0, 0));
        check(Stats.of(gap, now, false, 54, UTC).drop == 46, "gap");

        check(Arrays.equals(Stats.share(new double[] {1, 1, 1}, 100), new int[] {34, 33, 33}),
                "rounding");
        check(Arrays.equals(Stats.share(new double[3], 10), new int[3]), "nothing to share");

        List<Stats.Level> history = new ArrayList<>();
        int[] all = {50, 60, 80, 80, 90, 85, 86, 85, -1, 30, 100, 100, 95, 97};
        for (int i = 0; i < all.length; i++) {
            history.add(new Stats.Level(NOON + i * Period.BLOCK, all[i]));
        }
        List<Stats.Charge> found = Stats.charges(history, false, 5);
        check(found.size() == 2, "charges " + found.size());
        check(found.get(0).from == 30 && found.get(0).to == 100, "newest first");
        check(found.get(1).from == 50 && found.get(1).to == 90 && found.get(1).start == NOON
                && found.get(1).end == NOON + 4 * Period.BLOCK, "a pause does not split a charge");
        history.add(new Stats.Level(NOON + 14 * Period.BLOCK, 99));
        List<Stats.Charge> live = Stats.charges(history, true, 1);
        check(live.size() == 1 && live.get(0).ongoing && live.get(0).to == 99, "charging now");
        System.out.println("StatsTest passed");
    }
}
