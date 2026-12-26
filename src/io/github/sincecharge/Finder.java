package io.github.sincecharge;

import android.content.Context;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

/** Finds the app's interval query by its shape, because its name is obfuscated. */
final class Finder {
    /** Name in Battery 1.3.7. Only a shortcut: its shape is checked like any other class. */
    private static final String HINT = "s9.j";
    private static final Pattern OBFUSCATED =
            Pattern.compile("[a-z][a-z0-9]{0,2}\\.[a-zA-Z][a-zA-Z0-9]{0,2}");

    final Method instance;
    final Method query;
    final Method apps;

    private Finder(Method instance, Method query, Method apps) {
        this.instance = instance;
        this.query = query;
        this.apps = apps;
    }

    static Finder find(ClassLoader loader) throws Exception {
        Finder found = check(HINT, loader);
        if (found != null) return found;
        long begin = System.currentTimeMillis();
        for (String name : classNames(loader)) {
            if (!OBFUSCATED.matcher(name).matches()) continue;
            found = check(name, loader);
            if (found != null) {
                L.i("query found by shape: " + name + " in "
                        + (System.currentTimeMillis() - begin) + " ms");
                return found;
            }
        }
        throw new ClassNotFoundException("interval query not found");
    }

    /**
     * Shape: a singleton getter {@code static T get(Context)},
     * {@code List apps(long start, long end)} and
     * {@code R query(long start, long end, ArrayList out, boolean refresh)}, where R is
     * built from (long, long).
     */
    private static Finder check(String name, ClassLoader loader) {
        try {
            Class<?> type = Class.forName(name, false, loader);
            Method getter = null;
            Method query = null;
            Method apps = null;
            for (Method m : type.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                boolean isStatic = Modifier.isStatic(m.getModifiers());
                if (isStatic && m.getReturnType() == type
                        && p.length == 1 && p[0] == Context.class) {
                    getter = m;
                } else if (!isStatic && p.length == 4 && p[0] == long.class
                        && p[1] == long.class && p[2] == ArrayList.class
                        && p[3] == boolean.class && !m.getReturnType().isPrimitive()) {
                    m.getReturnType().getDeclaredConstructor(long.class, long.class);
                    query = m;
                } else if (!isStatic && p.length == 2 && p[0] == long.class
                        && p[1] == long.class && m.getReturnType() == List.class) {
                    apps = m;
                }
            }
            if (getter == null || query == null || apps == null) return null;
            getter.setAccessible(true);
            query.setAccessible(true);
            apps.setAccessible(true);
            return new Finder(getter, query, apps);
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static Iterable<String> classNames(ClassLoader loader) throws Exception {
        ArrayList<String> names = new ArrayList<>();
        Object pathList = read(loader, Class.forName("dalvik.system.BaseDexClassLoader"),
                "pathList");
        Object elements = read(pathList, pathList.getClass(), "dexElements");
        for (int i = 0; i < Array.getLength(elements); i++) {
            Object element = Array.get(elements, i);
            Object dex = read(element, element.getClass(), "dexFile");
            if (dex == null) continue;
            Enumeration<String> entries = ((dalvik.system.DexFile) dex).entries();
            names.addAll(Collections.list(entries));
        }
        return names;
    }

    private static Object read(Object target, Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
