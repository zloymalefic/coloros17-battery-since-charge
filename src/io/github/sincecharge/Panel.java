package io.github.sincecharge;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everything below the header of the tab, assembled from the app's own layouts. */
final class Panel extends LinearLayout {
    static final class App {
        final String title;
        final String summary;
        final Drawable icon;

        App(String title, String summary, Drawable icon) {
            this.title = title;
            this.summary = summary;
            this.icon = icon;
        }
    }

    /** Values to show. Without screen times the panel shows a message. */
    static final class Content {
        /** Battery used, in percent, or -1 when unknown. */
        int used = -1;
        long on;
        long off;
        Chart chart;
        List<App> apps = Collections.emptyList();
    }

    private static final int SHORT_LIST = 5;
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private final Res res;
    private final LayoutInflater inflater;
    private final LinearLayout body;
    private final TextView message;
    private final View usedRow;
    private final TextView used;
    private final TextView onTime;
    private final TextView offTime;
    private final GraphView levelGraph;
    private final GraphView activityGraph;
    private final TextView appsTitle;
    private final LinearLayout apps;
    private final TextView more;
    private List<App> shown = Collections.emptyList();
    private boolean expanded;

    Panel(Activity activity) {
        super(activity);
        res = new Res(activity);
        inflater = activity.getLayoutInflater();
        setOrientation(VERTICAL);

        message = new TextView(activity);
        message.setGravity(Gravity.CENTER);
        message.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        message.setTextColor(res.color("coui_color_secondary_neutral"));
        message.setPadding(res.dp(16), res.dp(40), res.dp(16), res.dp(40));
        addView(message, wide());

        body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        addView(body, wide());

        ViewGroup usedSummary = inflateSummary();
        usedRow = usedSummary;
        used = usedSummary.findViewById(res.id("screen_on_time"));
        ((TextView) usedSummary.findViewById(res.id("screen_on_text")))
                .setText(res.string("battery_ui_power_consumption"));
        usedSummary.getChildAt(1).setVisibility(GONE);
        body.addView(usedSummary);
        levelGraph = new GraphView(res, true);
        levelGraph.setContentDescription(res.string("battery_ui_power_consumption"));
        body.addView(levelGraph, wide());

        ViewGroup screen = inflateSummary();
        onTime = screen.findViewById(res.id("screen_on_time"));
        offTime = screen.findViewById(res.id("screen_off_time"));
        body.addView(screen);
        activityGraph = new GraphView(res, false);
        activityGraph.setContentDescription(res.string("power_curve_screen_on_time"));
        body.addView(activityGraph, wide());

        View titleLayout = inflater.inflate(res.layout("ranking_title_layout"), body, false);
        appsTitle = (TextView) Res.detach(titleLayout.findViewById(res.id("tips_text")));
        appsTitle.setClickable(false);
        appsTitle.setText(res.string("app_power_ranking"));
        LayoutParams titleParams = wide();
        titleParams.setMargins(res.dp(16), res.dp(8), res.dp(16), res.dp(8));
        body.addView(appsTitle, titleParams);

        apps = new LinearLayout(activity);
        apps.setOrientation(VERTICAL);
        body.addView(apps, wide());

        View moreLayout = inflater.inflate(
                res.layout("sipper_extend_button_layout"), body, false);
        more = (TextView) Res.detach(moreLayout.findViewById(res.id("sipper_extend")));
        more.setOnClickListener(v -> {
            expanded = true;
            fillApps();
        });
        LayoutParams moreParams = wide();
        moreParams.setMargins(res.dp(16), res.dp(16), res.dp(16), res.dp(18));
        body.addView(more, moreParams);

        Res.clearIds(this);
        showLoading();
    }

    private static LayoutParams wide() {
        return new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private ViewGroup inflateSummary() {
        ViewGroup row = (ViewGroup) inflater.inflate(
                res.layout("power_ranking_summary_time"), body, false);
        row.findViewById(res.id("screen_off_tips_layout")).setVisibility(GONE);
        return row;
    }

    void showLoading() {
        showMessage(res.string("data_collecting"));
    }

    void showNoData() {
        switch (Locale.getDefault().getLanguage()) {
            case "ru":
                showMessage("Нет данных с последней зарядки до 100 %");
                break;
            case "zh":
                showMessage("没有自上次充满电以来的数据");
                break;
            default:
                showMessage("No data since the last charge to 100%");
        }
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisibility(VISIBLE);
        body.setVisibility(GONE);
    }

    void show(Content content) {
        message.setVisibility(GONE);
        body.setVisibility(VISIBLE);
        usedRow.setVisibility(content.used >= 0 ? VISIBLE : GONE);
        if (content.used >= 0) {
            used.setText(emphasize(
                    NumberFormat.getPercentInstance().format(content.used / 100.0)));
        }
        onTime.setText(emphasize(duration(content.on)));
        offTime.setText(emphasize(duration(content.off)));
        levelGraph.setChart(content.chart);
        activityGraph.setChart(content.chart);
        if (!same(shown, content.apps)) {
            shown = new ArrayList<>(content.apps);
            fillApps();
        }
        appsTitle.setVisibility(shown.isEmpty() ? GONE : VISIBLE);
        if (shown.isEmpty()) more.setVisibility(GONE);
    }

    private static boolean same(List<App> a, List<App> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).title.equals(b.get(i).title)
                    || !a.get(i).summary.equals(b.get(i).summary)) {
                return false;
            }
        }
        return true;
    }

    private void fillApps() {
        apps.removeAllViews();
        int count = expanded ? shown.size() : Math.min(SHORT_LIST, shown.size());
        for (int i = 0; i < count; i++) {
            App app = shown.get(i);
            // The outer view draws a card of its own, so only its content is used.
            ViewGroup outer = (ViewGroup) inflater.inflate(
                    res.layout("power_sipper_pref"), apps, false);
            ((ImageView) outer.findViewById(res.id("icon"))).setImageDrawable(app.icon);
            ((TextView) outer.findViewById(res.id("title"))).setText(app.title);
            ((TextView) outer.findViewById(res.id("summary"))).setText(app.summary);
            outer.findViewById(res.id("item_arrow_icon")).setVisibility(GONE);
            View divider = outer.findViewById(res.id("divider_line"));
            divider.setVisibility(i < count - 1 ? VISIBLE : GONE);
            View row = outer.getChildAt(0);
            Res.detach(row);
            Res.detach(divider);
            Res.clearIds(row);
            Res.clearIds(divider);
            apps.addView(row);
            apps.addView(divider);
        }
        more.setVisibility(count < shown.size() ? VISIBLE : GONE);
        apps.setPadding(0, 0, 0, count < shown.size() ? 0 : res.dp(8));
    }

    static String duration(long millis) {
        long minutes = (millis + 30_000) / 60_000;
        MeasureFormat format = MeasureFormat.getInstance(
                Locale.getDefault(), MeasureFormat.FormatWidth.SHORT);
        Measure rest = new Measure(minutes % 60, MeasureUnit.MINUTE);
        return minutes < 60 ? format.formatMeasures(rest)
                : format.formatMeasures(new Measure(minutes / 60, MeasureUnit.HOUR), rest);
    }

    static CharSequence emphasize(String text) {
        SpannableString span = new SpannableString(text);
        Matcher m = DIGITS.matcher(text);
        while (m.find()) emphasize(span, m.start(), m.end());
        return span;
    }

    static void emphasize(SpannableString span, int from, int to) {
        span.setSpan(new RelativeSizeSpan(1.1f), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
