package app.southstar21.extension.instagram.compat;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.lang.reflect.Method;

import app.southstar21.extension.instagram.settings.Settings;

/**
 * Reads HushGram's settings, when its patches are in the same Instagram, so the menu can say
 * which of them clash with these patches. Read only: HushGram's own process writes them.
 * <p>
 * HushGram keeps its switches in {@code morphe_prefs} under {@code hushgram_} keys and doesn't
 * store a value equal to its default, so a missing key means the default. Which of its patches
 * were applied is answered by its {@code SettingsStatus} class, one static method per patch.
 */
final class HushGram {
    private static final String STATUS_CLASS = "app.hushgram.extension.instagram.settings.SettingsStatus";
    private static final String ENTRY_CLASS = "app.hushgram.extension.instagram.settings.SettingsEntry";
    private static final String PREFERENCES = "morphe_prefs";

    private static Class<?> status;
    private static boolean looked;

    private HushGram() {
    }

    /** Whether HushGram's patches are in this Instagram. */
    static boolean installed() {
        return statusClass() != null;
    }

    /**
     * HushGram paused, or in safe mode: every switch of it reads as off until Instagram restarts,
     * so nothing it does can clash.
     */
    static boolean paused() {
        if (bool("hushgram_paused", false) || bool("hushgram_safe_mode", false)) return true;
        Context context = Settings.applicationOrNull();
        if (context == null) return false;
        try {
            File dir = context.getExternalFilesDir(null);
            return dir != null && new File(dir, "hushgram-safe-mode").exists();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Whether the HushGram patch behind {@code statusMethod} was applied. */
    static boolean inBuild(String statusMethod) {
        Class<?> c = statusClass();
        if (c == null) return false;
        try {
            Method method = c.getMethod(statusMethod);
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Opens HushGram's settings screen over {@code activity}. False if that didn't work. */
    static boolean openSettings(android.app.Activity activity) {
        try {
            Class<?> entry = Class.forName(ENTRY_CLASS, true, HushGram.class.getClassLoader());
            Object shown = entry.getMethod("open", android.app.Activity.class).invoke(null, activity);
            return Boolean.TRUE.equals(shown);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean bool(String key, boolean defaultValue) {
        SharedPreferences prefs = preferences();
        if (prefs == null) return defaultValue;
        try {
            return prefs.getBoolean(key, defaultValue);
        } catch (ClassCastException e) {
            return defaultValue;
        }
    }

    static String string(String key, String defaultValue) {
        SharedPreferences prefs = preferences();
        if (prefs == null) return defaultValue;
        try {
            String value = prefs.getString(key, defaultValue);
            return value == null ? defaultValue : value;
        } catch (ClassCastException e) {
            return defaultValue;
        }
    }

    private static SharedPreferences preferences() {
        Context context = Settings.applicationOrNull();
        return context == null ? null : context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static Class<?> statusClass() {
        if (!looked) {
            try {
                status = Class.forName(STATUS_CLASS, false, HushGram.class.getClassLoader());
            } catch (Throwable t) {
                status = null;
            }
            looked = true;
        }
        return status;
    }
}
