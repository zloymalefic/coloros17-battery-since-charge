package io.github.sincecharge;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Shows the module's real panel with made-up data, for screenshots in CI. */
public final class PreviewActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String language = getIntent().getStringExtra("lang");
        Locale.setDefault(language == null ? Locale.ENGLISH : Locale.forLanguageTag(language));
        getActionBar().hide();
        Res res = new Res(this);
        int count = getIntent().getIntExtra("blocks", 48);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(res.drawable("card"));
        TextView title = new TextView(this);
        title.setText("Last charge to 100%");
        title.setTextSize(18);
        title.setTextColor(res.color("coui_color_primary_neutral"));
        title.setPadding(res.dp(16), res.dp(17), res.dp(16), res.dp(4));
        card.addView(title);
        Panel panel = new Panel(this);
        card.addView(panel);
        panel.show(content(count));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(res.color("page"));
        scroll.setPadding(res.dp(16), res.dp(48), res.dp(16), res.dp(24));
        scroll.addView(card);
        setContentView(scroll);
        panel.setPeriod("Last charge to 100%, 1 day ago");
        if (getIntent().getBooleanExtra("details", false)) scroll.post(panel::openDetails);
    }

    private Panel.Content content(int count) {
        long minute = 60_000L;
        // 11:00 UTC, so a day-long period crosses midnight.
        long slot = 1_798_196_400_000L + count * Period.BLOCK;
        List<Chart.Block> blocks = new ArrayList<>();
        long on = 0;
        long off = 0;
        double level = 100;
        for (int i = 0; i <= count; i++) {
            long start = slot - (count - i) * Period.BLOCK;
            int hour = (int) (start / Chart.HOUR % 24);
            boolean night = hour >= 1 && hour < 8;
            long blockOn = (night ? 0 : (i * 7) % 26) * minute;
            long blockOff = (night ? 1 : i % 4) * minute;
            level -= night ? 0.4 : 0.3 + blockOn / (double) minute * 0.13;
            if (count == 48 && i == 20) level += 12;
            on += blockOn;
            off += blockOff;
            blocks.add(new Chart.Block(start, (int) Math.max(3, level), blockOn, blockOff));
        }
        Panel.Content content = new Panel.Content();
        content.used = -1;
        content.on = on;
        content.off = off;
        content.chart = Chart.build(blocks, false, TimeZone.getTimeZone("UTC"));
        content.stats = Stats.of(blocks, slot + Period.BLOCK / 2, false, -1,
                TimeZone.getTimeZone("UTC"));
        if (content.stats.shares != null) content.used = content.stats.drop;
        // The forecast counts from the real clock on screen, so move it there.
        content.stats.emptyAt += System.currentTimeMillis() - slot;
        List<Stats.Level> levels = new ArrayList<>();
        int[] history = {60, 40, 23, 70, 100, 80, 55, 31, 60, 94, 70, 57, 78, 60};
        for (int i = 0; i < history.length; i++) {
            levels.add(new Stats.Level(slot - (history.length - i) * Period.BLOCK, history[i]));
        }
        content.charges = count < 5 ? new ArrayList<>() : Stats.charges(levels, false, 5);
        Drawable icon = getDrawable(android.R.drawable.sym_def_app_icon);
        content.apps = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            content.apps.add(new Panel.App("App " + i,
                    (30 / i) + ".5%  |  " + (90 / i) + " min", icon,
                    90 / i * minute, i == 3 ? 0 : i * 9 * minute));
        }
        return content;
    }
}
