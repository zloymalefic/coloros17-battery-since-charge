package io.github.sincecharge;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.util.SparseIntArray;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Works out the period and collects its data. Background thread only. */
final class Source {
    private static final String BLOCKS =
            "/data/oplus/os/battery/oplus_battery_stats/screenactive/";

    /** One loaded state of the tab. */
    static final class Data {
        /** The stock header already describes the last charge to 100 %. */
        boolean stockHeader;
        boolean hasPeriod;
        long start;
        /** Null when there is nothing to show for the period. */
        Panel.Content content;
    }

    private final Context context;
    private final Map<String, Panel.App> known = new HashMap<>();
    private Finder finder;
    private String lastLog = "";

    Source(Context context) {
        this.context = context;
    }

    void prepare() throws Exception {
        finder = Finder.find(context.getClassLoader());
        L.i("query " + finder.query.getDeclaringClass().getName() + "."
                + finder.query.getName() + ", apps " + finder.apps.getName());
    }

    Data load() throws Exception {
        Data data = new Data();
        TimeZone zone = TimeZone.getDefault();
        long now = System.currentTimeMillis();
        long slot = Period.slot(now, zone.getOffset(now));
        int level = -1;
        long duration = -1;
        int lastId;
        int oldestId;
        int fullId;
        int blocks = -1;
        SparseIntArray levels = new SparseIntArray();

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
            if (level == 100 && duration >= 0) {
                data.stockHeader = true;
                data.hasPeriod = true;
                data.start = now - duration;
            } else if (fullId > 0 && lastId > 0) {
                data.hasPeriod = true;
                data.start = Period.endOfBlock(fullId, lastId, slot);
            }
            if (data.hasPeriod) {
                blocks = Period.blocks(data.start, slot);
                try (Cursor c = db.rawQuery("SELECT saved_id, MAX(battery_level)"
                        + " FROM battery_stats_list_v WHERE saved_id > ?"
                        + " GROUP BY saved_id", new String[] {"" + (lastId - blocks)})) {
                    while (c.moveToNext()) levels.put(c.getInt(0), c.getInt(1));
                }
            }
        }

        String summary = null;
        String detail = "";
        int[] ids = blockIds();
        if (data.hasPeriod && Period.covered(ids, lastId, blocks)) {
            Object stock = finder.instance.invoke(null, context);
            long from = slot - blocks * Period.BLOCK;
            long to = slot + Period.BLOCK;
            // The list refreshes the unfinished half hour, so the summary can reuse it.
            List<?> sippers = (List<?>) finder.apps.invoke(stock, from, to);
            summary = String.valueOf(finder.query.invoke(
                    stock, from, to, new ArrayList<Object>(), false));
            long[] total = Period.screenTimes(summary);
            if (total != null) {
                Panel.Content content = new Panel.Content();
                content.on = total[0];
                content.off = total[1];
                content.used = Period.used(summary);
                content.apps = apps(sippers);
                detail = chart(content, lastId, blocks, slot, levels, zone)
                        + ", apps " + content.apps.size() + "/" + sippers.size();
                data.content = content;
            }
        }

        String log = "header level=" + level + " duration=" + duration / 60_000 + "min"
                + ", ids " + oldestId + ".." + lastId + " full=" + fullId
                + ", blocks=" + blocks + " files=" + ids.length + ", " + summary + detail;
        if (!log.equals(lastLog)) L.i(log);
        lastLog = log;
        return data;
    }

    private String chart(Panel.Content content, int lastId, int blocks, long slot,
            SparseIntArray levels, TimeZone zone) {
        List<Chart.Block> list = new ArrayList<>();
        long on = 0;
        long off = 0;
        int missing = 0;
        for (int i = blocks - 1; i >= 0; i--) {
            int id = lastId - i;
            long[] times = null;
            try {
                times = Chart.blockTimes(
                        Files.readAllBytes(new File(BLOCKS, id + ".bin").toPath()));
            } catch (Exception e) {
                missing++;
            }
            if (times == null) times = new long[2];
            on += times[0];
            off += times[1];
            list.add(new Chart.Block(slot - (i + 1) * Period.BLOCK,
                    levels.get(id, -1), times[0], times[1]));
        }
        // What the total has beyond the stored blocks belongs to the unfinished one.
        long liveOn = Math.max(0, Math.min(Period.BLOCK, content.on - on));
        long liveOff = Math.max(0, Math.min(Period.BLOCK - liveOn, content.off - off));
        Intent battery = context.registerReceiver(
                null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int current = -1;
        boolean charging = false;
        if (battery != null) {
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            current = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100
                    / Math.max(1, scale);
            charging = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        }
        list.add(new Chart.Block(slot, current, liveOn, liveOff));
        content.chart = Chart.build(list, charging, zone);
        return ", bars " + content.chart.bars.size() + "x" + content.chart.step + "h"
                + " levels " + levels.size() + " missing " + missing
                + " stored on=" + on + " off=" + off;
    }

    private List<Panel.App> apps(List<?> sippers) throws Exception {
        List<Panel.App> result = new ArrayList<>();
        for (Object sipper : sippers) {
            String summary = (String) read(sipper, "mSummary");
            String key = read(sipper, "mDrainType") + ":" + read(sipper, "mUid") + ":"
                    + read(sipper, "mPackageName");
            Panel.App app = known.get(key);
            if (app == null) {
                app = describe(sipper);
                if (app == null) continue;
                known.put(key, app);
            }
            result.add(new Panel.App(app.title, summary == null ? "" : summary, app.icon));
        }
        return result;
    }

    /** @return the name and icon, or null for an app that is no longer installed. */
    private Panel.App describe(Object sipper) throws Exception {
        String title = (String) read(sipper, "mTitle");
        Drawable icon = (Drawable) read(sipper, "mIcon");
        if (title != null && !title.isEmpty() && icon != null) {
            return new Panel.App(title, "", icon);
        }
        PackageManager packages = context.getPackageManager();
        ApplicationInfo info = (ApplicationInfo) read(sipper, "mApplicationInfo");
        if (info == null) {
            try {
                String name = (String) read(sipper, "mPackageWithHighestDrain");
                if (name == null) return null;
                info = packages.getApplicationInfo(name, 0);
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
        return new Panel.App(info.loadLabel(packages).toString().trim(), "",
                packages.getApplicationIcon(info));
    }

    private static Object read(Object target, String name) throws Exception {
        Field field = target.getClass().getField(name);
        return field.get(target);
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
        return Arrays.copyOf(ids, count);
    }
}
