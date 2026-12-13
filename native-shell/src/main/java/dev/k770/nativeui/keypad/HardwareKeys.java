package dev.k770.nativeui.keypad;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import static android.view.KeyEvent.*;

/** Stateless physical aliases shared by the launcher and its auxiliary activities. */
public final class HardwareKeys {
    private HardwareKeys() {}

    private static final int[] TARGETS = {
        KEYCODE_SOFT_LEFT, KEYCODE_SOFT_RIGHT, KEYCODE_CALL, KEYCODE_ENDCALL,
        KEYCODE_DEL, KEYCODE_ESCAPE, KEYCODE_F3, KEYCODE_MENU,
        KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT,
        KEYCODE_DPAD_CENTER, KEYCODE_0, KEYCODE_1, KEYCODE_2, KEYCODE_3, KEYCODE_4,
        KEYCODE_5, KEYCODE_6, KEYCODE_7, KEYCODE_8, KEYCODE_9,
        KEYCODE_STAR, KEYCODE_POUND, KEYCODE_PLUS
    };
    private static final String[] KEYS = new String[TARGETS.length];
    static {
        for (int i = 0; i < TARGETS.length; i++) KEYS[i] = "keypad.alias." + TARGETS[i];
    }

    public static KeyEvent normalize(Context context, KeyEvent raw) {
        return normalize(context.getSharedPreferences("native-launcher", Context.MODE_PRIVATE), raw);
    }

    public static KeyEvent normalize(SharedPreferences prefs, KeyEvent raw) {
        if (raw.getAction() != ACTION_DOWN && raw.getAction() != ACTION_UP) return raw;
        int code = raw.getKeyCode();
        int target;
        if (code == KEYCODE_F1) target = KEYCODE_SOFT_LEFT;
        else if (code == KEYCODE_F2) target = KEYCODE_SOFT_RIGHT;
        else if (!raw.hasNoModifiers()) return raw;
        else if (code >= KEYCODE_NUMPAD_0 && code <= KEYCODE_NUMPAD_9)
            target = KEYCODE_0 + code - KEYCODE_NUMPAD_0;
        else if (code == KEYCODE_NUMPAD_MULTIPLY) target = KEYCODE_STAR;
        else if (code == KEYCODE_NUMPAD_ADD) target = KEYCODE_PLUS;
        else if (code == KEYCODE_NUMPAD_ENTER) target = KEYCODE_ENTER;
        else {
            int source = source(raw);
            if (source == 0) return raw;
            target = 0;
            for (int i = 0; i < TARGETS.length; i++) {
                if (stored(prefs, i) == source) {
                    if (target != 0) return raw; // Ambiguous saved data.
                    target = TARGETS[i];
                }
            }
            if (target == 0) return raw;
        }

        // getUnicodeChar() otherwise consults the vendor keyboard's character map.
        boolean dial = (target >= KEYCODE_0 && target <= KEYCODE_9)
                || target == KEYCODE_STAR || target == KEYCODE_POUND || target == KEYCODE_PLUS;
        return new KeyEvent(raw.getDownTime(), raw.getEventTime(), raw.getAction(), target,
                raw.getRepeatCount(), raw.getMetaState(),
                dial ? KeyCharacterMap.VIRTUAL_KEYBOARD : raw.getDeviceId(),
                raw.getScanCode(), raw.getFlags(), raw.getSource());
    }

    // Positive keycodes and negative scan codes occupy disjoint namespaces.
    // An identified key never inherits the scan binding of an unidentified one.
    private static int source(KeyEvent raw) {
        int code = raw.getKeyCode();
        if (raw.isSystem()) return 0;
        if (code == KEYCODE_UNKNOWN) return raw.getScanCode() > 0 ? -raw.getScanCode() : 0;
        return assignable(code) ? code : 0;
    }

    // Keep navigation, system controls, modifiers and the entire dial pad available
    // even if an older launcher stored one of those keys as a softkey.
    private static boolean assignable(int code) {
        if (code <= 0) return false;
        return (code >= KEYCODE_A && code <= KEYCODE_Z)
                || (code >= KEYCODE_F4 && code <= KEYCODE_F12)
                || (code >= KEYCODE_GRAVE && code <= KEYCODE_AT)
                || code == KEYCODE_COMMA || code == KEYCODE_PERIOD || code == KEYCODE_SPACE
                || code == KEYCODE_FOCUS || code == KEYCODE_CAMERA
                || (code >= KEYCODE_PROG_RED && code <= KEYCODE_PROG_BLUE)
                || (code >= KEYCODE_MACRO_1 && code <= KEYCODE_MACRO_4)
                || KeyEvent.isGamepadButton(code)
                || code > KeyEvent.getMaxKeyCode(); // OEM key outside Android's named range.
    }

    private static int index(int target) {
        for (int i = 0; i < TARGETS.length; i++) if (TARGETS[i] == target) return i;
        return -1;
    }

    private static String legacy(int target) {
        if (target == KEYCODE_SOFT_LEFT) return "left-key";
        if (target == KEYCODE_SOFT_RIGHT) return "right-key";
        return null;
    }

    private static int stored(SharedPreferences prefs, int i) {
        try {
            int value = prefs.getInt(KEYS[i], 0);
            if (value < 0 && value != Integer.MIN_VALUE) return value;
            String old = legacy(TARGETS[i]);
            if (value == 0 && old != null) value = prefs.getInt(old, 0);
            return assignable(value) ? value : 0;
        } catch (ClassCastException malformed) {
            return 0;
        }
    }

    public static String problem(SharedPreferences prefs, int target, KeyEvent raw) {
        if (index(target) < 0) return "Unknown keypad action";
        if (raw.getAction() != ACTION_DOWN || raw.getRepeatCount() != 0 || raw.isCanceled())
            return "Press a key once";
        if (!raw.hasNoModifiers()) return "Release modifier keys first";
        int source = source(raw);
        if (source == 0) return raw.getKeyCode() == KEYCODE_UNKNOWN
                ? "No usable key or scan code" : "That key is reserved";
        for (int i = 0; i < TARGETS.length; i++) {
            if (TARGETS[i] != target && stored(prefs, i) == source)
                return "Already assigned to " + label(TARGETS[i]);
        }
        return "";
    }

    public static boolean assign(SharedPreferences prefs, int target, KeyEvent raw) {
        if (!problem(prefs, target, raw).isEmpty()) return false;
        SharedPreferences.Editor edit = prefs.edit().putInt(KEYS[index(target)], source(raw));
        String old = legacy(target);
        if (old != null) edit.remove(old);
        edit.apply();
        return true;
    }

    /** Display the additional physical key, or the default when no alias exists. */
    public static String binding(SharedPreferences prefs, int target) {
        int i = index(target);
        if (i < 0) return "";
        int value = stored(prefs, i);
        return value == 0 ? "Default" : label(value);
    }

    public static void clear(SharedPreferences prefs, int target) {
        int i = index(target);
        if (i < 0) return;
        SharedPreferences.Editor edit = prefs.edit().remove(KEYS[i]);
        String old = legacy(target);
        if (old != null) edit.remove(old);
        edit.apply();
    }

    public static void reset(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit().remove("left-key").remove("right-key");
        for (String key : KEYS) edit.remove(key);
        edit.apply();
    }

    public static String describe(KeyEvent raw) {
        if (raw.getKeyCode() != KEYCODE_UNKNOWN) return label(raw.getKeyCode());
        return raw.getScanCode() > 0 ? label(-raw.getScanCode()) : "Unknown";
    }

    private static String label(int source) {
        if (source == 0) return "";
        if (source < 0) return "Scan " + -source;
        String name = KeyEvent.keyCodeToString(source);
        return name.startsWith("KEYCODE_") ? name.substring(8).replace('_', ' ') : "Code " + source;
    }
}
