package io.github.sincecharge;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Logcat plus a small file that the module's action button exports. */
final class L {
    static final String TAG = "SinceCharge";
    private static final long MAX_BYTES = 256 * 1024;
    private static File file;

    private L() {}

    static synchronized void open(Context context) {
        File target = new File(context.getFilesDir(), "since_charge.log");
        if (target.length() > MAX_BYTES && !target.delete()) Log.w(TAG, "log not rotated");
        file = target;
    }

    static void i(String message) {
        Log.i(TAG, message);
        write("I " + message);
    }

    static void e(String message, Throwable error) {
        Log.e(TAG, message, error);
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        write("E " + message + "\n" + trace);
    }

    private static synchronized void write(String line) {
        if (file == null) return;
        String stamp = new SimpleDateFormat("MM-dd HH:mm:ss.SSS ", Locale.ROOT).format(new Date());
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write((stamp + line + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.w(TAG, "log file unavailable: " + e);
        }
    }
}
