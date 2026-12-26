package io.github.sincecharge;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds the third segment to the stock switch. Nothing is hooked: before each frame the
 * tab checks its views and puts back whatever the stock code has rebound. The stock tabs
 * keep running underneath and only their rows are collapsed while this tab is selected.
 */
final class Tab implements ViewTreeObserver.OnPreDrawListener {
    private static final int INDEX = 2;
    private static final long REFRESH = 60_000L;
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    /** One view id from each stock row that this tab replaces. */
    private static final String[] ROWS =
            {"usage_graph_layout", "group_title", "sipper_list", "sipper_extend"};

    private final Activity activity;
    private final Guard guard;
    private final Source source;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("SinceCharge-data");
    private final Runnable refresh = this::load;
    private final Runnable survived;
    private Handler worker;

    private View decor;
    private boolean ready;
    private boolean dead;
    private boolean resumed;
    private boolean selected;
    private int skippedFrames;

    private ViewGroup segment;
    private RelativeLayout host;
    private ViewGroup list;
    private Field labelsField;
    private Field listenerField;
    private Object ownListener;
    private String[] stockLabels;

    private LinearLayout panel;
    private View summary;
    private TextView onTime;
    private TextView offTime;
    private TextView message;
    private Source.Data data;

    private final int[] rowIds = new int[ROWS.length];
    private final Map<View, int[]> collapsed = new IdentityHashMap<>();
    private final Map<View, Integer> visibilities = new IdentityHashMap<>();
    private final Map<TextView, CharSequence[]> texts = new IdentityHashMap<>();
    private Drawable stockBackground;
    private Drawable ownBackground;

    Tab(Activity activity, Guard guard) {
        this.activity = activity;
        this.guard = guard;
        this.source = new Source(activity.getApplicationContext());
        this.survived = guard::survived;
    }

    void start() {
        guard.begin();
        for (int i = 0; i < ROWS.length; i++) rowIds[i] = id(ROWS[i]);
        thread.start();
        worker = new Handler(thread.getLooper());
        decor = activity.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnPreDrawListener(this);
        worker.post(() -> {
            try {
                source.prepare();
                main.post(() -> {
                    ready = true;
                    decor.invalidate();
                });
            } catch (Throwable t) {
                main.post(() -> fail("prepare", t));
            }
        });
        main.postDelayed(survived, 5000);
    }

    void resume() {
        resumed = true;
        if (selected) load();
    }

    void pause() {
        resumed = false;
        main.removeCallbacks(refresh);
        main.removeCallbacks(survived);
        guard.survived();
    }

    void stop() {
        dead = true;
        main.removeCallbacksAndMessages(null);
        if (decor != null) decor.getViewTreeObserver().removeOnPreDrawListener(this);
        thread.quitSafely();
    }

    @Override
    public boolean onPreDraw() {
        if (dead || !ready) return true;
        boolean changed;
        try {
            changed = update();
        } catch (Throwable t) {
            fail("update", t);
            return true;
        }
        // Skip a frame that would flash stock content, but never hold the screen back.
        if (changed && skippedFrames < 3) {
            skippedFrames++;
            decor.postInvalidateOnAnimation();
            return false;
        }
        skippedFrames = 0;
        return true;
    }

    private boolean update() throws Exception {
        if (segment == null || !segment.isAttachedToWindow()) {
            View foundHost = decor.findViewById(id("battery_ui_use_time_layout"));
            View found = foundHost == null ? null
                    : foundHost.findViewById(id("segment_button"));
            if (found != null && found != segment) return install(foundHost, found);
        }
        if (segment == null) return false;
        if (segment.isAttachedToWindow()) wrapListener();
        return selected && enforce();
    }

    // Switch

    private boolean install(View foundHost, View found) throws Exception {
        ViewGroup group = (ViewGroup) found;
        if (group.getWidth() == 0 || group.getChildCount() != 2) return false;
        Object position = group.getClass().getMethod("getSelectedSegmentPosition").invoke(group);
        if (!Integer.valueOf(0).equals(position)) return false;
        if (selected) deselect();

        Method setListener = null;
        for (Method m : group.getClass().getMethods()) {
            if (m.getName().equals("setOnSelectedSegmentChangeListener")) setListener = m;
        }
        if (setListener == null) throw new NoSuchMethodException("segment listener");
        Class<?> type = setListener.getParameterTypes()[0];
        Field labels = onlyField(group.getClass(), String[].class);
        Field listener = onlyField(group.getClass(), type);
        String[] current = (String[]) labels.get(group);
        if (current == null || current.length != 2 || listener.get(group) == null) return false;
        ViewGroup recycler = findRecycler(foundHost);
        if (recycler == null) throw new IllegalStateException("no list around the switch");

        host = (RelativeLayout) foundHost;
        list = recycler;
        labelsField = labels;
        listenerField = listener;
        stockLabels = current;
        ownListener = null;
        segment = group;
        buildPanel();
        setLabels(chooseLabels(group, current));
        // The stock code sets its two labels on every bind and skips the call when they
        // equal the stored array, so storing its array keeps the third segment in place.
        labelsField.set(segment, stockLabels);
        wrapListener();
        L.i("tab added");
        return true;
    }

    private void setLabels(String[] labels) throws Exception {
        segment.getClass().getMethod("setSegmentButtons", String[].class)
                .invoke(segment, (Object) labels);
    }

    private static String[] chooseLabels(ViewGroup group, String[] stock) {
        String language = Locale.getDefault().getLanguage();
        String week = language.equals("ru") ? "7 дней" : language.equals("zh") ? "7天" : "7 days";
        String own = language.equals("ru") ? "С зарядки"
                : language.equals("zh") ? "充电后" : "Since charge";
        TextView sample = (TextView) group.getChildAt(0);
        float needed = 0;
        for (String text : new String[] {stock[0], stock[1], own}) {
            needed += sample.getPaint().measureText(text)
                    + sample.getPaddingLeft() + sample.getPaddingRight();
        }
        int width = group.getWidth() - group.getPaddingLeft() - group.getPaddingRight();
        return new String[] {stock[0], needed <= width ? stock[1] : week, own};
    }

    private void wrapListener() throws Exception {
        Object current = listenerField.get(segment);
        if (current == null || current == ownListener) return;
        Class<?> type = listenerField.getType();
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    default: return "SinceChargeListener";
                }
            }
            if (!dead && args != null && args.length == 3 && args[1] instanceof Integer) {
                // Called on every animation frame, so both branches must be repeatable.
                if ((Integer) args[1] == INDEX) {
                    select();
                    return null;
                }
                deselect();
            }
            try {
                return method.invoke(current, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        ownListener = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler);
        listenerField.set(segment, ownListener);
    }

    private void select() {
        if (selected) return;
        selected = true;
        L.i("selected");
        load();
        decor.invalidate();
    }

    private void deselect() {
        if (!selected) return;
        selected = false;
        main.removeCallbacks(refresh);
        restore();
        L.i("deselected");
    }

    // Content

    private void buildPanel() {
        if (panel != null && panel.getParent() != null) {
            ((ViewGroup) panel.getParent()).removeView(panel);
        }
        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, 0, 0, dp(16));
        panel.setVisibility(View.GONE);

        int layout = activity.getResources().getIdentifier(
                "power_ranking_summary_time", "layout", activity.getPackageName());
        summary = activity.getLayoutInflater().inflate(layout, panel, false);
        onTime = summary.findViewById(id("screen_on_time"));
        offTime = summary.findViewById(id("screen_off_time"));
        summary.findViewById(id("screen_off_tips_layout")).setVisibility(View.GONE);
        // The row shares ids with a stock row, so drop them once the views are known.
        clearIds(summary);
        panel.addView(summary);

        message = new TextView(activity);
        message.setGravity(Gravity.CENTER);
        message.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        message.setTextColor(activity.getColor(activity.getResources().getIdentifier(
                "coui_color_secondary_neutral", "color", activity.getPackageName())));
        message.setPadding(dp(16), dp(24), dp(16), dp(16));
        panel.addView(message, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(RelativeLayout.BELOW, id("battery_ui_use_time_view_new"));
        host.addView(panel, params);

        ownBackground = activity.getDrawable(activity.getResources().getIdentifier(
                "ic_radius20_background", "drawable", activity.getPackageName()));
        fill();
    }

    private void load() {
        main.removeCallbacks(refresh);
        if (dead || !selected || !resumed) return;
        worker.post(() -> {
            try {
                Source.Data loaded = source.load();
                main.post(() -> {
                    if (dead) return;
                    data = loaded;
                    try {
                        fill();
                    } catch (Throwable t) {
                        fail("fill", t);
                    }
                });
            } catch (Throwable t) {
                main.post(() -> fail("load", t));
            }
        });
        main.postDelayed(refresh, REFRESH);
    }

    private void fill() {
        boolean loaded = data != null;
        boolean screen = loaded && data.hasScreen;
        summary.setVisibility(screen ? View.VISIBLE : loaded ? View.GONE : View.INVISIBLE);
        message.setVisibility(loaded && !screen ? View.VISIBLE : View.GONE);
        if (screen) {
            onTime.setText(emphasize(duration(data.on)));
            offTime.setText(emphasize(duration(data.off)));
        } else if (loaded) {
            message.setText(noDataText());
        }
    }

    private static String noDataText() {
        switch (Locale.getDefault().getLanguage()) {
            case "ru": return "Нет данных с последней зарядки до 100 %";
            case "zh": return "没有自上次充满电以来的数据";
            default: return "No data since the last charge to 100%";
        }
    }

    /** Applies the tab's state. @return true when something had to be changed. */
    private boolean enforce() {
        boolean changed = false;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (isReplaced(row)) {
                changed |= collapse(row);
            } else if (collapsed.containsKey(row)) {
                expand(row);
                changed = true;
            }
        }
        if (!segment.isAttachedToWindow()) return changed;

        changed |= show(panel, View.VISIBLE);
        Drawable background = host.getBackground();
        if (background != ownBackground) {
            stockBackground = background;
            host.setBackground(ownBackground);
        }
        changed |= override(host.findViewById(id("battery_ui_charge_info_row")), View.INVISIBLE);
        changed |= override(host.findViewById(id("battery_ui_charge_info_row_time")),
                View.INVISIBLE);
        if (data != null && data.hasPeriod && !data.stockHeader) {
            changed |= override(host.findViewById(id("battery_ui_subtitle_charge_row")),
                    View.VISIBLE);
            changed |= override(host.findViewById(id("battery_ui_all_use_time_new")), title());
            changed |= override(host.findViewById(id("battery_ui_all_use_text_new")), ago());
        }
        return changed;
    }

    private void restore() {
        for (View row : collapsed.keySet().toArray(new View[0])) expand(row);
        for (Map.Entry<View, Integer> e : visibilities.entrySet()) {
            e.getKey().setVisibility(e.getValue());
        }
        visibilities.clear();
        for (Map.Entry<TextView, CharSequence[]> e : texts.entrySet()) {
            if (e.getKey().getText().toString().equals(e.getValue()[1].toString())) {
                e.getKey().setText(e.getValue()[0]);
            }
        }
        texts.clear();
        if (panel != null) panel.setVisibility(View.GONE);
        if (host != null && stockBackground != null && host.getBackground() == ownBackground) {
            host.setBackground(stockBackground);
        }
        stockBackground = null;
    }

    private boolean isReplaced(View row) {
        for (int rowId : rowIds) {
            if (row.findViewById(rowId) != null) return true;
        }
        return false;
    }

    private boolean collapse(View row) {
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
        boolean known = collapsed.containsKey(row);
        if (known && row.getVisibility() == View.GONE && p.height == 0) return false;
        if (!known) {
            collapsed.put(row, new int[] {
                    p.height, p.topMargin, p.bottomMargin, row.getVisibility()});
        }
        p.height = 0;
        p.topMargin = 0;
        p.bottomMargin = 0;
        row.setLayoutParams(p);
        row.setVisibility(View.GONE);
        return true;
    }

    private void expand(View row) {
        int[] saved = collapsed.remove(row);
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
        p.height = saved[0];
        p.topMargin = saved[1];
        p.bottomMargin = saved[2];
        row.setLayoutParams(p);
        row.setVisibility(saved[3]);
    }

    private boolean override(View view, int visibility) {
        if (view == null || view.getVisibility() == visibility) return false;
        visibilities.put(view, view.getVisibility());
        view.setVisibility(visibility);
        return true;
    }

    private boolean override(TextView view, CharSequence text) {
        if (view == null || view.getText().toString().equals(text.toString())) return false;
        CharSequence[] saved = texts.get(view);
        boolean ownText = saved != null
                && view.getText().toString().equals(saved[1].toString());
        CharSequence stock = ownText ? saved[0] : view.getText();
        texts.put(view, new CharSequence[] {stock, text});
        view.setText(text);
        return true;
    }

    private static boolean show(View view, int visibility) {
        if (view.getVisibility() == visibility) return false;
        view.setVisibility(visibility);
        return true;
    }

    // Text, using the app's own strings where they exist

    private CharSequence title() {
        String text = string("last_charge_to_percent", 100);
        SpannableString span = new SpannableString(text);
        int at = text.indexOf("100");
        if (at >= 0) emphasize(span, at, Math.min(text.length(), at + 4));
        return span;
    }

    private String ago() {
        long minutes = Math.max(0, System.currentTimeMillis() - data.start + 30_000) / 60_000;
        int days = (int) (minutes / 1440);
        int hours = (int) (minutes / 60 % 24);
        int rest = (int) (minutes % 60);
        if (days > 0) return string("battery_history_days_ago_no_hours", days, hours);
        if (hours > 0) return string("battery_history_hours_ago_no_seconds", hours, rest);
        return string("battery_history_minutes_ago_no_seconds", rest);
    }

    private static String duration(long millis) {
        long minutes = (millis + 30_000) / 60_000;
        MeasureFormat format = MeasureFormat.getInstance(
                Locale.getDefault(), MeasureFormat.FormatWidth.SHORT);
        Measure rest = new Measure(minutes % 60, MeasureUnit.MINUTE);
        return minutes < 60 ? format.formatMeasures(rest)
                : format.formatMeasures(new Measure(minutes / 60, MeasureUnit.HOUR), rest);
    }

    private static CharSequence emphasize(String text) {
        SpannableString span = new SpannableString(text);
        Matcher m = DIGITS.matcher(text);
        while (m.find()) emphasize(span, m.start(), m.end());
        return span;
    }

    private static void emphasize(SpannableString span, int from, int to) {
        span.setSpan(new RelativeSizeSpan(1.1f), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    // Failure and helpers

    /** Puts the stock screen back and stays out of the way until the screen is reopened. */
    private void fail(String where, Throwable error) {
        if (dead) return;
        L.e(where + " failed, stock screen restored", error);
        try {
            selected = false;
            restore();
            if (segment != null && listenerField != null) {
                Object current = listenerField.get(segment);
                Object stock = current == ownListener ? current : null;
                labelsField.set(segment, null);
                setLabels(stockLabels);
                // Rebuilding selects the first segment, so tell the stock code about it.
                if (stock != null) {
                    listenerField.getType().getMethods()[0].invoke(stock, INDEX, 0, 1f);
                }
            }
            if (panel != null && panel.getParent() != null) host.removeView(panel);
        } catch (Throwable t) {
            L.e("restore", t);
        }
        stop();
        guard.survived();
    }

    private static ViewGroup findRecycler(View view) {
        for (Object p = view.getParent(); p instanceof ViewGroup; p = ((View) p).getParent()) {
            for (Class<?> c = p.getClass(); c != null; c = c.getSuperclass()) {
                if (c.getName().equals("androidx.recyclerview.widget.RecyclerView")) {
                    return (ViewGroup) p;
                }
            }
        }
        return null;
    }

    private static Field onlyField(Class<?> type, Class<?> fieldType) throws Exception {
        Field found = null;
        for (Field f : type.getDeclaredFields()) {
            if (f.getType() != fieldType) continue;
            if (found != null) throw new NoSuchFieldException("ambiguous " + fieldType);
            found = f;
        }
        if (found == null) throw new NoSuchFieldException("no " + fieldType);
        found.setAccessible(true);
        return found;
    }

    private static void clearIds(View view) {
        view.setId(View.NO_ID);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) clearIds(group.getChildAt(i));
        }
    }

    private String string(String name, Object... args) {
        return activity.getString(activity.getResources().getIdentifier(
                name, "string", activity.getPackageName()), args);
    }

    private int id(String name) {
        Context context = activity;
        int id = context.getResources().getIdentifier(name, "id", context.getPackageName());
        if (id == 0) throw new IllegalStateException("no view id " + name);
        return id;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
