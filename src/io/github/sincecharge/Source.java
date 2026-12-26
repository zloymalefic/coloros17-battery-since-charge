package io.github.sincecharge;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.util.ArrayList;
import java.util.TimeZone;

/** Works out the period and asks the stock code for its screen time. Background thread only. */
final class Source {
    private static final String BLOCKS =
            "/data/oplus/os/battery/oplus_battery_stats/screenactive/";

    /** One loaded state of the tab. */
    static final class Data {
        /** The stock header already describes the last charge to 100 %. */
        boolean stockHeader;
        boolean hasPeriod;
        long start;
        boolean hasScreen;
        long on;
        long off;
    }

    private final Context context;
    private Finder finder;
    private String lastLog = "";

    Source(Context context) {
        this.context = context;
    }

    void prepare() throws Exception {
        finder = Finder.find(context.getClassLoader());
        L.i("query " + finder.query.getDeclaringClass().getName() + "."
                + finder.query.getName());
    }

    Data load() throws Exception {
        Data data = new Data();
        long now = System.currentTimeMillis();
        long slot = Period.slot(now, TimeZone.getDefault().getOffset(now));
        int lastId;
        int oldestId;
        int fullId;
        int level = -1;
        long duration = -1;

        File path = context.getDatabasePath("BatteryStats.db");
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(
                path.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            try (Cursor c = db.rawQuery("SELECT last_charge_battery_level,"
                    + " last_charge_full_duration_time FROM battery_usage_time_list"
                    + " ORDER BY _id DESC LIMIT 1", null)) {
                if (c.moveToFirst()) {
                    level = c.getInt(0);
                    duration = c.getLong(1);
                }
            }
            lastId = Math.max(
                    number(db, "SELECT MAX(saved_id) FROM battery_stats_list_v"),
                    number(db, "SELECT MAX(saved_id) FROM battery_stats_list_last"));
            oldestId = number(db, "SELECT MIN(saved_id) FROM battery_stats_list_v");
            fullId = number(db, "SELECT MAX(saved_id) FROM battery_stats_list_v"
                    + " WHERE battery_level >= 100");
        }

        if (level == 100 && duration >= 0) {
            data.stockHeader = true;
            data.hasPeriod = true;
            data.start = now - duration;
        } else if (fullId > 0 && lastId > 0) {
            data.hasPeriod = true;
            data.start = Period.endOfBlock(fullId, lastId, slot);
        }

        int blocks = -1;
        int files = 0;
        String summary = null;
        if (data.hasPeriod) {
            blocks = Period.blocks(data.start, slot);
            int[] ids = blockIds();
            files = ids.length;
            if (Period.covered(ids, lastId, blocks)) {
                Object stock = finder.instance.invoke(null, context);
                Object result = finder.query.invoke(stock, slot - blocks * Period.BLOCK,
                        slot + Period.BLOCK, new ArrayList<Object>(), true);
                summary = String.valueOf(result);
                long[] times = Period.screenTimes(summary);
                if (times != null) {
                    data.hasScreen = true;
                    data.on = times[0];
                    data.off = times[1];
                }
            }
        }

        String log = "header level=" + level + " duration=" + duration / 60_000 + "min"
                + ", ids " + oldestId + ".." + lastId + " full=" + fullId
                + ", blocks=" + blocks + " files=" + files + ", " + summary;
        if (!log.equals(lastLog)) L.i(log);
        lastLog = log;
        return data;
    }

    private static int number(SQLiteDatabase db, String sql) {
        try (Cursor c = db.rawQuery(sql, null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private static int[] blockIds() {
        String[] names = new File(BLOCKS).list();
        if (names == null) return new int[0];
        int[] ids = new int[names.length];
        int count = 0;
        for (String name : names) {
            if (!name.endsWith(".bin")) continue;
            try {
                ids[count] = Integer.parseInt(name.substring(0, name.length() - 4));
                count++;
            } catch (NumberFormatException ignored) {
                // Not a block file.
            }
        }
        return java.util.Arrays.copyOf(ids, count);
    }
}
