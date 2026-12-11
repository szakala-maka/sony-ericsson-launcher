package dev.k770.nativeui.settings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** One allowlist for the privileged boundary, independently testable without Android. */
public final class SettingsPolicy {
    private SettingsPolicy() {}
    public static final String[] KEYS = {"screen_brightness", "screen_brightness_mode",
        "screen_off_timeout", "accelerometer_rotation", "user_rotation", "sound_effects_enabled",
        "haptic_feedback_enabled", "vibrate_when_ringing", "auto_time", "auto_time_zone",
        "lock_screen_lock_after_timeout"};
    private static final Set<String> ZONES = new HashSet<>(Arrays.asList(java.util.TimeZone.getAvailableIDs()));
    public static String namespace(String name) {
        if ("auto_time".equals(name) || "auto_time_zone".equals(name)) return "global";
        if ("lock_screen_lock_after_timeout".equals(name)) return "secure";
        for (String key : KEYS) if (key.equals(name)) return "system";
        throw new IllegalArgumentException("Setting is not allowed");
    }
    public static int value(String name, String input) {
        namespace(name);
        if (input == null || !input.matches("[0-9]{1,9}")) throw new IllegalArgumentException("Enter a whole number");
        int n = Integer.parseInt(input);
        int min = 0, max = 1;
        if ("screen_brightness".equals(name)) { min = 1; max = 255; }
        else if ("screen_off_timeout".equals(name)) { min = 15000; max = 1800000; }
        else if ("lock_screen_lock_after_timeout".equals(name)) max = 1800000;
        else if ("user_rotation".equals(name)) max = 3;
        if (n < min || n > max) throw new IllegalArgumentException("Value outside supported range");
        return n;
    }
    public static String radio(String radio) {
        if (!"wifi".equals(radio) && !"bluetooth".equals(radio) && !"data".equals(radio) && !"airplane".equals(radio))
            throw new IllegalArgumentException("Radio is not allowed");
        return radio;
    }
    public static String zone(String id) {
        if (!ZONES.contains(id)) throw new IllegalArgumentException("Unknown time zone");
        return id;
    }
    public static long clock(long millis) {
        // A bounded 2000..2099 range also avoids 32-bit/vendor date overflow surprises.
        if (millis < 946684800000L || millis >= 4102444800000L) throw new IllegalArgumentException("Use a date in 2000-2099");
        return millis;
    }
}
