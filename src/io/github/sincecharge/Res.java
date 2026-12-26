package io.github.sincecharge;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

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

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private int find(String name, String type) {
        int id = context.getResources().getIdentifier(name, type, context.getPackageName());
        if (id == 0) throw new IllegalStateException("no " + type + " " + name);
        return id;
    }

    /** The stock code looks up its views by id in the same row, so ours must have none. */
    static void clearIds(View view) {
        view.setId(View.NO_ID);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) clearIds(group.getChildAt(i));
        }
    }

    static View detach(View view) {
        ((ViewGroup) view.getParent()).removeView(view);
        return view;
    }
}
