package io.github.sincecharge;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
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
        /** Milliseconds on screen and in the background, or 0. */
        final long front;
        final long back;

        App(String title, String summary, Drawable icon, long front, long back) {
            this.title = title;
            this.summary = summary;
            this.icon = icon;
            this.front = front;
            this.back = back;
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
        Stats stats;
        List<Stats.Charge> charges = Collections.emptyList();
        boolean charging;
    }

    private static final int SHORT_LIST = 5;
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private final Activity activity;
    private final Res res;
    private final int[] split;
    private final LayoutInflater inflater;
    private final LinearLayout body;
    private final TextView message;
    private final View usedRow;
    private final TextView used;
    private final TextView onTime;
    private final TextView offTime;
    private final GraphView levelGraph;
    private final GraphView activityGraph;
    private final TextView pale;
    private final TextView detailsHint;
    private final TextView appsTitle;
    private final TextView legend;
    private final LinearLayout apps;
    private final TextView more;
    private List<App> shown = Collections.emptyList();
    private boolean expanded;
    private Content content;
    private CharSequence period = "";
    private Dialog dialog;
    private DetailPage page;

    Panel(Activity activity) {
        super(activity);
        this.activity = activity;
        res = new Res(activity);
        inflater = activity.getLayoutInflater();
        split = new int[] {res.color("time_curve_theme_fg_color"),
                DetailPage.IDLE[DetailPage.night(activity) ? 1 : 0]};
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
        pale = small();
        pale.setText(Text.PALE.get());
        pale.setPadding(res.dp(16), 0, res.dp(16), res.dp(8));
        LayoutParams paleParams = wide();
        paleParams.topMargin = -res.dp(8);
        body.addView(pale, paleParams);

        ViewGroup screen = inflateSummary();
        onTime = screen.findViewById(res.id("screen_on_time"));
        offTime = screen.findViewById(res.id("screen_off_time"));
        body.addView(screen);
        activityGraph = new GraphView(res, false);
        activityGraph.setContentDescription(res.string("power_curve_screen_on_time"));
        body.addView(activityGraph, wide());

        detailsHint = small();
        body.addView(detailsRow(), wide());

        View titleLayout = inflater.inflate(res.layout("ranking_title_layout"), body, false);
        appsTitle = (TextView) Res.detach(titleLayout.findViewById(res.id("tips_text")));
        appsTitle.setClickable(false);
        appsTitle.setText(res.string("app_power_ranking"));
        LayoutParams titleParams = wide();
        titleParams.setMargins(res.dp(16), res.dp(8), res.dp(16), res.dp(8));
        body.addView(appsTitle, titleParams);
        legend = small();
        legend.setText(legend());
        legend.setPadding(res.dp(16), 0, res.dp(16), res.dp(4));
        body.addView(legend, wide());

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
        showMessage(Text.NO_DATA.get());
    }

    private TextView small() {
        TextView view = new TextView(activity);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTextColor(res.color("coui_color_secondary_neutral"));
        view.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        return view;
    }

    private View detailsRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(res.dp(68));
        row.setPadding(res.dp(16), res.dp(10), res.dp(16), res.dp(10));
        row.setBackground(DetailPage.ripple(false));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(new Icon(Icon.Shape.STATS, 0xffffffff, split[0], 0.5f));
        LayoutParams iconParams = new LayoutParams(res.dp(36), res.dp(36));
        iconParams.setMarginEnd(res.dp(16));
        row.addView(icon, iconParams);
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(VERTICAL);
        TextView title = new TextView(activity);
        title.setText(Text.DETAILS.get());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTextColor(res.color("coui_color_primary_neutral"));
        column.addView(title);
        column.addView(detailsHint);
        row.addView(column, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView next = new ImageView(activity);
        next.setImageDrawable(new Icon(Icon.Shape.NEXT,
                res.color("coui_color_secondary_neutral"), 0, 1));
        row.addView(next, new LayoutParams(res.dp(20), res.dp(20)));
        row.setOnClickListener(v -> {
            try {
                openDetails();
            } catch (Throwable t) {
                L.e("details", t);
                closeDetails();
            }
        });
        return row;
    }

    private CharSequence legend() {
        String front = "● " + Text.ON_SCREEN.get();
        SpannableString span = new SpannableString(
                front + "     ● " + Text.BACKGROUND.get());
        span.setSpan(new ForegroundColorSpan(split[0]), 0, 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int second = front.length() + 5;
        span.setSpan(new ForegroundColorSpan(split[1]), second, second + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return span;
    }

    void openDetails() {
        if (content == null || dialog != null) return;
        DetailPage[] created = new DetailPage[1];
        Dialog opened = DetailPage.dialog(activity, created);
        created[0].show(content, period);
        opened.setOnDismissListener(d -> {
            dialog = null;
            page = null;
        });
        opened.show();
        dialog = opened;
        page = created[0];
    }

    void closeDetails() {
        if (dialog != null) dialog.dismiss();
    }

    void setPeriod(CharSequence text) {
        period = text;
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisibility(VISIBLE);
        body.setVisibility(GONE);
    }

    void show(Content content) {
        this.content = content;
        Stats stats = content.stats;
        boolean forecast = stats != null && stats.forecast;
        pale.setVisibility(forecast && !content.charging ? VISIBLE : GONE);
        detailsHint.setText(forecast
                ? Text.HINT_UNTIL.get(DetailPage.moment(activity, stats.emptyAt))
                : Text.DETAILS_HINT.get());
        if (page != null) page.show(content, period);
        message.setVisibility(GONE);
        body.setVisibility(VISIBLE);
        usedRow.setVisibility(content.used >= 0 ? VISIBLE : GONE);
        if (content.used >= 0) {
            used.setText(emphasize(
                    NumberFormat.getPercentInstance().format(content.used / 100.0)));
        }
        onTime.setText(emphasize(duration(content.on)));
        offTime.setText(emphasize(duration(content.off)));
        levelGraph.setChart(content.chart, forecast && !content.charging ? stats.pace : 0);
        activityGraph.setChart(content.chart, 0);
        if (!same(shown, content.apps)) {
            shown = new ArrayList<>(content.apps);
            fillApps();
        }
        appsTitle.setVisibility(shown.isEmpty() ? GONE : VISIBLE);
        legend.setVisibility(longest(shown) > 0 ? VISIBLE : GONE);
        if (shown.isEmpty()) more.setVisibility(GONE);
    }

    private static boolean same(List<App> a, List<App> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).title.equals(b.get(i).title)
                    || !a.get(i).summary.equals(b.get(i).summary)
                    || a.get(i).back != b.get(i).back) {
                return false;
            }
        }
        return true;
    }

    private static long longest(List<App> apps) {
        long longest = 0;
        for (App app : apps) longest = Math.max(longest, app.front + app.back);
        return longest;
    }

    private void fillApps() {
        long longest = longest(shown);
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
            if (app.front + app.back > 0) {
                LayoutParams splitParams = wide();
                splitParams.topMargin = -res.dp(5);
                apps.addView(splitRow(app, longest), splitParams);
            }
            apps.addView(divider);
        }
        more.setVisibility(count < shown.size() ? VISIBLE : GONE);
        apps.setPadding(0, 0, 0, count < shown.size() ? 0 : res.dp(8));
    }

    /** Time on screen and in the background, drawn to the same scale for all apps. */
    private View splitRow(App app, long longest) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(res.dp(68), 0, res.dp(16), res.dp(12));
        SplitBar bar = new SplitBar(activity, 6);
        bar.set(new double[] {app.front / (double) longest, app.back / (double) longest}, split);
        row.addView(bar, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView back = small();
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        back.setGravity(Gravity.END);
        back.setMinWidth(res.dp(96));
        back.setPaddingRelative(res.dp(8), 0, 0, 0);
        if (app.back >= 60_000) back.setText(Text.IN_BACKGROUND.get(duration(app.back)));
        row.addView(back);
        return row;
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
