package io.github.sincecharge;

import android.content.Context;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Stops the module after repeated crashes shortly after the screen opens. */
final class Guard {
    private static final int LIMIT = 3;
    private final File file;

    Guard(Context context) {
        file = new File(context.getFilesDir(), "since_charge.guard");
    }

    boolean blocked() {
        return read() >= LIMIT;
    }

    void begin() {
        write(read() + 1);
    }

    void survived() {
        write(0);
    }

    /** A new module version starts with a clean counter. */
    private int read() {
        try {
            String[] parts = new String(Files.readAllBytes(file.toPath()),
                    StandardCharsets.UTF_8).trim().split(" ");
            return parts[0].equals(Version.NAME) ? Integer.parseInt(parts[1]) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private void write(int count) {
        try {
            Files.write(file.toPath(),
                    (Version.NAME + " " + count).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            L.e("guard", e);
        }
    }
}
