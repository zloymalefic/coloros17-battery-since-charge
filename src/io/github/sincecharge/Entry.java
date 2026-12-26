package io.github.sincecharge;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;

/** Started by the native part. Waits for the application, then watches one activity. */
public final class Entry {
    private static final String SCREEN =
            "com.oplus.powermanager.fuelgaue.PowerConsumptionActivity";
    private static final Map<Activity, Tab> TABS = new IdentityHashMap<>();

    private Entry() {}

    public static void init() {
        Thread thread = new Thread(Entry::waitForApplication, "SinceCharge-init");
        thread.setDaemon(true);
        thread.start();
    }

    private static void waitForApplication() {
        try {
            Method current = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication");
            for (int i = 0; i < 6000; i++) {
                Application app = (Application) current.invoke(null);
                if (app != null && app.getBaseContext() != null) {
                    new Handler(Looper.getMainLooper()).postAtFrontOfQueue(() -> attach(app));
                    return;
                }
                Thread.sleep(5);
            }
            Log.w(L.TAG, "application did not start");
        } catch (Throwable t) {
            Log.e(L.TAG, "init", t);
        }
    }

    private static void attach(Application app) {
        try {
            L.open(app);
            L.i("module " + Version.NAME + ", battery "
                    + app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName
                    + ", sdk " + android.os.Build.VERSION.SDK_INT);
            Guard guard = new Guard(app);
            if (guard.blocked()) {
                L.i("disabled after repeated crashes, reinstall or update to retry");
                return;
            }
            app.registerActivityLifecycleCallbacks(new Callbacks(guard));
            attachRunning(guard);
        } catch (Throwable t) {
            L.e("attach", t);
        }
    }

    /** Covers the case where the activity was created before the callbacks were registered. */
    private static void attachRunning(Guard guard) {
        try {
            Class<?> type = Class.forName("android.app.ActivityThread");
            Object thread = type.getMethod("currentActivityThread").invoke(null);
            Field field = type.getDeclaredField("mActivities");
            field.setAccessible(true);
            for (Object record : ((Map<?, ?>) field.get(thread)).values()) {
                Field activity = record.getClass().getDeclaredField("activity");
                activity.setAccessible(true);
                open((Activity) activity.get(record), guard);
            }
        } catch (Throwable t) {
            L.e("running activities not checked", t);
        }
    }

    private static void open(Activity activity, Guard guard) {
        if (activity == null || TABS.containsKey(activity)
                || !SCREEN.equals(activity.getClass().getName())) {
            return;
        }
        try {
            Tab tab = new Tab(activity, guard);
            TABS.put(activity, tab);
            tab.start();
        } catch (Throwable t) {
            L.e("tab not started", t);
        }
    }

    private static final class Callbacks implements Application.ActivityLifecycleCallbacks {
        private final Guard guard;

        Callbacks(Guard guard) {
            this.guard = guard;
        }

        @Override
        public void onActivityResumed(Activity activity) {
            open(activity, guard);
            Tab tab = TABS.get(activity);
            if (tab != null) tab.resume();
        }

        @Override
        public void onActivityPaused(Activity activity) {
            Tab tab = TABS.get(activity);
            if (tab != null) tab.pause();
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            Tab tab = TABS.remove(activity);
            if (tab != null) tab.stop();
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle state) {}

        @Override
        public void onActivityStarted(Activity activity) {}

        @Override
        public void onActivityStopped(Activity activity) {}

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
    }
}
