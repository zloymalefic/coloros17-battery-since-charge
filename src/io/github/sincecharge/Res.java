package io.github.sincecharge;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;

/** Looks up the host app's own resources by name. */
final class Res {
    final Context context;

    Res(Context context) {
        this.context = context;
    }

    int id(String name) {
        return find(name, "id");
    }

    int layout(String name) {
        return find(name, "layout");
    }

    int color(String name) {
        return context.getColor(find(name, "color"));
    }

    Drawable drawable(String name) {
        return context.getDrawable(find(name, "drawable"));
    }

    String string(String name, Object... args) {
        int id = find(name, "string");
        return args.length == 0 ? context.getString(id) : context.getString(id, args);
    }

    /** A color from the app's theme, or the fallback when it is not there. */
    int attribute(String name, int fallback) {
        int id = context.getResources().getIdentifier(name, "attr", context.getPackageName());
        TypedValue value = new TypedValue();
        if (id == 0 || !context.getTheme().resolveAttribute(id, value, true)) return fallback;
        if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return value.resourceId != 0 ? context.getColor(value.resourceId) : fallback;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private int find(String name, String type) {
        int id = context.getResources().getIdentifier(name, type, context.getPackageName());
        if (id == 0) throw new IllegalStateException("no " + type + " " + name);
        return id;
    }

    /**
     * The stock code looks up its views by id in the same row, so ours must not have the
     * same ones. Views inside a RelativeLayout are placed by id and get new ids instead.
     * Call before the first layout.
     */
    static void clearIds(View view) {
        view.setId(View.NO_ID);
        clearChildIds(view);
    }

    private static void clearChildIds(View view) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (group instanceof RelativeLayout) {
                replaceId((RelativeLayout) group, child);
            } else {
                child.setId(View.NO_ID);
            }
            clearChildIds(child);
        }
    }

    private static void replaceId(RelativeLayout group, View child) {
        int old = child.getId();
        if (old == View.NO_ID) return;
        int id = View.generateViewId();
        child.setId(id);
        for (int i = 0; i < group.getChildCount(); i++) {
            RelativeLayout.LayoutParams params =
                    (RelativeLayout.LayoutParams) group.getChildAt(i).getLayoutParams();
            int[] rules = params.getRules().clone();
            for (int verb = 0; verb < rules.length; verb++) {
                if (rules[verb] == old) params.addRule(verb, id);
            }
        }
    }

    static View detach
(View view) {
        ((ViewGroup) view.getParent()).removeView(view);
        return view;
    }
}
