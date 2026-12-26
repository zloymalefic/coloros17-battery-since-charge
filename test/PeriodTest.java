package io.github.sincecharge;

public final class PeriodTest {
    private static final long MIN = 60_000L;
    private static final long H = 60 * MIN;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        long day = 86_400_000L;
        long now = day + 10 * H + 32 * MIN;
        long slot = Period.slot(now, 0);
        check(slot == day + 10 * H + 30 * MIN, "slot");
        check(Period.slot(now, H) == slot, "slot with zone offset");

        // Charged to 100 % 23 h 43 min ago, at 10:49: nearest block edge is 11:00.
        check(Period.blocks(now - (23 * H + 43 * MIN), slot) == 47, "blocks round up to 11:00");
        check(Period.blocks(10 * H + 40 * MIN, slot) == 48, "blocks round down to 10:30");
        check(Period.blocks(now, slot) == 0, "charged just now");
        check(Period.blocks(slot, slot) == 0, "charged at slot start");

        check(Period.endOfBlock(100, 100, slot) == slot, "last block end");
        check(Period.blocks(Period.endOfBlock(53, 100, slot), slot) == 47, "history round trip");

        long[] t = Period.screenTimes("PowerSummary: PowerSum=1.5, mDrainLevel=88, FgTimeSum=1, "
                + "BgTimeSum=2 ActiveTime:12-26 10:30:00,on=13260000,off=2340000");
        check(t != null && t[0] == 13_260_000L && t[1] == 2_340_000L, "screen times");
        check(Period.screenTimes("PowerSummary: PowerSum=0 ActiveTime:null") == null, "no times");
        check(Period.screenTimes(null) == null, "null summary");

        check(Period.covered(new int[] {5, 6, 7, 8}, 8, 4), "covered");
        check(!Period.covered(new int[] {6, 7, 8}, 8, 4), "history too short");
        check(!Period.covered(new int[] {}, 8, 4), "empty history");
        check(!Period.covered(new int[] {1, 2}, 8, 4), "nothing inside");
        check(Period.covered(new int[] {}, 8, 0), "period inside the current block");
        System.out.println("PeriodTest passed");
    }
}
