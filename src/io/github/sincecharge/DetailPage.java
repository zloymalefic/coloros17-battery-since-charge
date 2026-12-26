package io.github.sincecharge;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.List;

/** The "Detailed stats" page: the forecast, the drain rate and recent charges. */
final class DetailPage extends ScrollView {
    /** Checked for contrast and color blindness against the card, light then dark. */
    static final int[] IDLE = {0xffe86a00, 0xffe07818};
    static final int[] NIGHT = {0xff8a24b8, 0xffb23fb8};
    private static final int[] CHARGE = {0xff0f9d24, 0xff24b232};
    private static final int[] TRACK = {0xffe6e6e6, 0xff3a3a3a};
    private static final int[] PAGE = {0xfff0f1f2, 0xff000000};

    private final Res res;
    private final int theme;
    private final TextView subtitle;
    private final LinearLayout cards;

    DetailPage(Activity activity, Runnable back) {
        super(activity);
        res = new Res(activity);
        theme = night(activity) ? 1 : 0;
        setBackgroundColor(res.attribute("couiColorBackgroundWithCard", PAGE[theme]));
        setClipToPadding(false);
        setFillViewport(true);

        LinearLayout column = column();
        column.setPadding(res.dp(16), res.dp(8), res.dp(16), res.dp(24));
        addView(column);

        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView arrow = new ImageView(activity);
        arrow.setImageDrawable(new Icon(Icon.Shape.BACK, primary(), 0, 1));
        arrow.setPadding(res.dp(14), res.dp(14), res.dp(14), res.dp(14));
        arrow.setBackground(ripple(true));
        arrow.setContentDescription(Text.BACK.get());
        arrow.setOnClickListener(v -> back.run());
        LinearLayout.LayoutParams arrowParams =
                new LinearLayout.LayoutParams(res.dp(48), res.dp(48));
        arrowParams.setMarginStart(-res.dp(10));
        arrowParams.setMarginEnd(res.dp(6));
        bar.addView(arrow, arrowParams);
        TextView title = text(20, primary());
        title.setText(Text.DETAILS.get());
        title.setTypeface(Typeface.create(title.getTypeface(), Typeface.BOLD));
        title.setAccessibilityHeading(true);
        bar.addView(title);
        column.addView(bar);

        subtitle = text(13, secondary());
        subtitle.setPadding(res.dp(4), res.dp(2), res.dp(4), res.dp(12));
        column.addView(subtitle);
        cards = column();
        column.addView(cards);
    }

    /** Opens the page over the whole screen. */
    @SuppressWarnings("deprecation")
    static Dialog dialog(Activity activity, DetailPage[] created) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        DetailPage page = new DetailPage(activity, dialog::dismiss);
        created[0] = page;
        dialog.setContentView(page);
        Window window = dialog.getWindow();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setWindowAnimations(android.R.style.Animation_Activity);
        window.setDecorFitsSystemWindows(false);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(0);
        window.setNavigationBarColor(0);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        dialog.setOnShowListener(d -> {
            WindowInsetsController bars = window.getInsetsController();
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (bars != null) bars.setSystemBarsAppearance(night(activity) ? 0 : light, light);
        });
        return dialog;
    }

    static boolean night(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    void show(Panel.Content content, CharSequence period) {
        subtitle.setText(period);
        subtitle.setVisibility(period.length() > 0 ? VISIBLE : GONE);
        cards.removeAllViews();
        forecast(content);
        speed(content);
        charges(content.charges);
    }

    // Cards

    private void forecast(Panel.Content content) {
        LinearLayout card = card(Text.FORECAST.get());
        Stats stats = content.stats;
        if (stats == null || !stats.forecast) {
            card.addView(note(Text.TOO_EARLY.get(), 0));
            return;
        }
        LinearLayout row = new LinearLayout(getContext());
        row.setBaselineAligned(false);
        if (stats.screenLeft >= 0) {
            row.addView(value(Panel.duration(stats.screenLeft), Text.SCREEN_LEFT.get()), share());
        }
        row.addView(value(Text.UNTIL.get(moment(getContext(), stats.emptyAt)),
                Text.LASTS.get()), share());
        card.addView(row);
        String note = Text.PER_CHARGE.get(Panel.duration(stats.perCharge));
        card.addView(note(content.charging ? Text.UNPLUGGED.get() + " " + note : note, 10));
    }

    private void speed(Panel.Content content) {
        Stats stats = content.stats;
        if (stats == null || stats.shares == null) {
            LinearLayout card = card(Text.SPEED_EMPTY.get());
            card.addView(note(stats != null && stats.forecast
                    ? Text.NEED_IDLE.get() : Text.TOO_EARLY.get(), 0));
            return;
        }
        int total = 0;
        for (int part : stats.shares) total += part;
        LinearLayout card = card(Text.SPEED.get(percent(total, 0)));
        int[] colors = {res.color("time_curve_theme_fg_color"), IDLE[theme], NIGHT[theme]};
        double[] parts = new double[3];
        for (int i = 0; i < 3; i++) parts[i] = stats.shares[i] / (double) Math.max(1, total);
        SplitBar bar = new SplitBar(getContext(), 22);
        bar.set(parts, colors);
        card.addView(bar);

        Icon.Shape[] icons = {Icon.Shape.SCREEN, Icon.Shape.SCREEN_OFF, Icon.Shape.MOON};
        Text[] names = {Text.DAY_SCREEN, Text.DAY_IDLE, Text.NIGHT};
        LinearLayout row = new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setPadding(0, res.dp(16), 0, 0);
        for (int i = 0; i < 3; i++) {
            LinearLayout cell = column();
            cell.setPaddingRelative(0, 0, i < 2 ? res.dp(8) : 0, 0);
            ImageView icon = new ImageView(getContext());
            icon.setImageDrawable(new Icon(icons[i], colors[i],
                    colors[i] & 0xffffff | 0x24000000, 0.6f));
            cell.addView(icon, new LinearLayout.LayoutParams(res.dp(44), res.dp(44)));
            TextView number = text(18, primary());
            number.setText(Panel.emphasize(percent(stats.shares[i], 0)));
            number.setPadding(0, res.dp(8), 0, 0);
            cell.addView(number);
            TextView rate = text(13, primary());
            rate.setText(stats.rates[i] < 0 ? "—"
                    : Text.PER_HOUR.get(percent(stats.rates[i], 1)));
            cell.addView(rate);
            TextView name = text(13, secondary());
            name.setText(names[i].get());
            name.setPadding(0, res.dp(2), 0, 0);
            cell.addView(name);
            row.addView(cell, share());
        }
        card.addView(row);
        card.addView(note(Text.ESTIMATE.get(), 12));
    }

    private void charges(List<Stats.Charge> charges) {
        LinearLayout card = card(Text.CHARGES.get());
        if (charges.isEmpty()) {
            card.addView(note(Text.NO_CHARGES.get(), 0));
            return;
        }
        for (int i = 0; i < charges.size(); i++) {
            Stats.Charge charge = charges.get(i);
            LinearLayout line = new LinearLayout(getContext());
            line.setPadding(0, i == 0 ? 0 : res.dp(16), 0, res.dp(8));
            TextView when = text(14, primary());
            String time = DateUtils.formatDateRange(getContext(), charge.start, charge.end,
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME
                            | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_ALL
                            | DateUtils.FORMAT_NO_YEAR);
            when.setText(charge.ongoing
                    ? moment(getContext(), charge.start) + ", " + Text.ONGOING.get() : time);
            line.addView(when, share());
            TextView levels = text(14, primary());
            levels.setText(NumberFormat.getInstance().format(charge.from) + " → "
                    + percent(charge.to, 0));
            levels.setPaddingRelative(res.dp(12), 0, 0, 0);
            line.addView(levels);
            card.addView(line);
            SplitBar bar = new SplitBar(getContext(), 6);
            bar.set(new double[] {charge.from / 100.0, (charge.to - charge.from) / 100.0,
                    (100 - charge.to) / 100.0},
                    new int[] {TRACK[theme], CHARGE[theme], TRACK[theme]});
            card.addView(bar);
        }
        card.addView(note(Text.HALF_HOUR.get(), 12));
    }

    // Pieces

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout card(String title) {
        LinearLayout card = column();
        card.setBackground(res.drawable("ic_radius20_background"));
        card.setPadding(res.dp(16), res.dp(16), res.dp(16), res.dp(16));
        TextView heading = text(14, secondary());
        heading.setText(title);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, 0, 0, res.dp(12));
        card.addView(heading);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = res.dp(12);
        cards.addView(card, params);
        return card;
    }

    private View value(String number, String name) {
        LinearLayout cell = column();
        cell.setPaddingRelative(0, 0, res.dp(16), 0);
        TextView top = text(18, primary());
        top.setText(Panel.emphasize(number));
        cell.addView(top);
        TextView bottom = text(13, secondary());
        bottom.setText(name);
        bottom.setPadding(0, res.dp(2), 0, 0);
        cell.addView(bottom);
        return cell;
    }

    private TextView note(String value, int top) {
        TextView note = text(13, secondary());
        note.setText(value);
        note.setPadding(0, res.dp(top), 0, 0);
        return note;
    }

    private TextView text(int size, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        return view;
    }

    private static LinearLayout.LayoutParams share() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private int primary() {
        return res.color("coui_color_primary_neutral");
    }

    private int secondary() {
        return res.color("coui_color_secondary_neutral");
    }

    /**  round true for a circle, false for the whole rectangle */
    static RippleDrawable ripple(boolean round) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(round ? GradientDrawable.OVAL : GradientDrawable.RECTANGLE);
        mask.setColor(0xffffffff);
        return new RippleDrawable(ColorStateList.valueOf(0x22808080), null, mask);
    }

    static String percent(double value, int digits) {
        NumberFormat format = NumberFormat.getPercentInstance();
        format.setMaximumFractionDigits(digits);
        return format.format(value / 100);
    }

    /** A time rounded to half an hour, with the day unless it is close. */
    static String moment(Context context, long time) {
        long rounded = Math.round(time / (double) Period.BLOCK) * Period.BLOCK;
        int flags = DateUtils.FORMAT_SHOW_TIME;
        if (Math.abs(rounded - System.currentTimeMillis()) > 18 * Chart.HOUR) {
            flags |= DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_ALL;
        }
        return DateUtils.formatDateTime(context, rounded, flags);
    }
}
