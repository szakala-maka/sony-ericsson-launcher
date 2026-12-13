import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static android.view.KeyEvent.*;
import static dev.k770.nativeui.keypad.HardwareKeys.*;

public final class HardwareKeysTest {
    private static final Map<String,Object> data = new HashMap<>();
    private static final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
            HardwareKeysTest.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class},
            (self, method, args) -> {
                switch (method.getName()) {
                    case "getInt": return (Integer) data.getOrDefault(args[0], args[1]);
                    case "edit": return self;
                    case "putInt": data.put((String) args[0], args[1]); return self;
                    case "remove": data.remove(args[0]); return self;
                    case "apply": return null;
                    default: throw new AssertionError(method);
                }
            });
    private static int checks;
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
        checks++;
    }

    private static KeyEvent key(int code) { return event(code, 42, ACTION_DOWN, 0, 0, 0); }
    private static KeyEvent event(int code, int scan, int action, int repeat, int meta, int flags) {
        return new KeyEvent(100, 985, action, code, repeat, meta, 7, scan, flags, 257);
    }
    private static void translated(KeyEvent e, int target) {
        KeyEvent n = normalize(prefs, e);
        check(n.getKeyCode() == target, "translation " + e.getKeyCode() + " -> " + target);
        check(n.getDownTime() == e.getDownTime() && n.getEventTime() == e.getEventTime()
                && n.getAction() == e.getAction() && n.getRepeatCount() == e.getRepeatCount()
                && n.getFlags() == e.getFlags() && n.getSource() == e.getSource()
                && n.getMetaState() == e.getMetaState() && n.getScanCode() == e.getScanCode(),
                "event metadata");
        boolean dial = target >= KEYCODE_0 && target <= KEYCODE_POUND || target == KEYCODE_PLUS;
        check(n.getDeviceId() == (dial ? KeyCharacterMap.VIRTUAL_KEYBOARD : 7), "keyboard");
        check(normalize(prefs, n) == n, "no chaining");
    }
    private static void rejected(int target, KeyEvent raw) {
        Map<String,Object> before = new HashMap<>(data);
        check(!problem(prefs, target, raw).isEmpty() && !assign(prefs, target, raw)
                && before.equals(data), "must reject " + describe(raw));
    }

    public static void main(String[] args) {
        int[] targets = {KEYCODE_SOFT_LEFT, KEYCODE_SOFT_RIGHT, KEYCODE_CALL, KEYCODE_ENDCALL,
            KEYCODE_DEL, KEYCODE_ESCAPE, KEYCODE_F3, KEYCODE_MENU, KEYCODE_DPAD_UP,
            KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER,
            KEYCODE_0, KEYCODE_1, KEYCODE_2, KEYCODE_3, KEYCODE_4, KEYCODE_5, KEYCODE_6,
            KEYCODE_7, KEYCODE_8, KEYCODE_9, KEYCODE_STAR, KEYCODE_POUND, KEYCODE_PLUS};
        for (int target : targets) {
            KeyEvent f4 = key(KEYCODE_F4);
            check(problem(prefs, target, f4).isEmpty() && assign(prefs, target, f4), "assign");
            check("F4".equals(binding(prefs, target)), "alias label");
            KeyEvent builtin = key(target);
            check(normalize(prefs, builtin) == builtin, "standard key");
            rejected(KEYCODE_MENU, builtin);
            translated(event(KEYCODE_F4, 12, ACTION_DOWN, 3, 0, FLAG_LONG_PRESS), target);
            translated(event(KEYCODE_F4, 12, ACTION_UP, 0, 0, FLAG_CANCELED), target);
            clear(prefs, target);
            check("Default".equals(binding(prefs, target)) && normalize(prefs, f4) == f4, "clear");
        }
        for (int code : new int[]{KEYCODE_HOME, KEYCODE_BACK, KEYCODE_POWER, KEYCODE_VOLUME_UP,
                KEYCODE_VOLUME_DOWN, KEYCODE_VOLUME_MUTE, KEYCODE_MUTE, KEYCODE_APP_SWITCH,
                KEYCODE_CAMERA, KEYCODE_ENTER, KEYCODE_CLEAR, KEYCODE_FORWARD_DEL, KEYCODE_TAB,
                KEYCODE_SHIFT_LEFT, KEYCODE_CTRL_RIGHT, KEYCODE_ALT_LEFT, KEYCODE_META_RIGHT,
                KEYCODE_CAPS_LOCK, KEYCODE_NUM_LOCK, KEYCODE_F1, KEYCODE_F2, KEYCODE_F3,
                KEYCODE_NUMPAD_ENTER, KEYCODE_NUMPAD_ADD, KEYCODE_NUMPAD_MULTIPLY})
            rejected(KEYCODE_CALL, key(code));

        for (int lock : new int[]{0, META_NUM_LOCK_ON}) {
            for (int i = 0; i < 10; i++) {
                rejected(KEYCODE_0, key(KEYCODE_NUMPAD_0 + i));
                translated(event(KEYCODE_NUMPAD_0 + i, 17, ACTION_DOWN, 2, lock, 0), KEYCODE_0 + i);
                translated(event(KEYCODE_NUMPAD_0 + i, 17, ACTION_UP, 0, lock, 0), KEYCODE_0 + i);
            }
            translated(event(KEYCODE_NUMPAD_ENTER, 19, ACTION_DOWN, 0, lock, 0), KEYCODE_ENTER);
            translated(event(KEYCODE_NUMPAD_ADD, 20, ACTION_DOWN, 0, lock, 0), KEYCODE_PLUS);
            translated(event(KEYCODE_NUMPAD_MULTIPLY, 21, ACTION_DOWN, 0, lock, 0), KEYCODE_STAR);
        }
        rejected(KEYCODE_HOME, key(KEYCODE_F5));
        rejected(KEYCODE_CALL, event(KEYCODE_UNKNOWN, 0, ACTION_DOWN, 0, 0, 0));
        rejected(KEYCODE_CALL, event(KEYCODE_UNKNOWN, -1, ACTION_DOWN, 0, 0, 0));
        rejected(KEYCODE_CALL, event(KEYCODE_A, 5, ACTION_UP, 0, 0, 0));
        rejected(KEYCODE_CALL, event(KEYCODE_A, 5, ACTION_DOWN, 1, 0, 0));
        rejected(KEYCODE_CALL, event(KEYCODE_A, 5, ACTION_DOWN, 0, 0, FLAG_CANCELED));

        data.put("left-key", KEYCODE_F4);
        data.put("right-key", KEYCODE_F4);
        KeyEvent ambiguous = key(KEYCODE_F4);
        check(normalize(prefs, ambiguous) == ambiguous, "ambiguous legacy");
        data.put("right-key", "malformed");
        check("Default".equals(binding(prefs, KEYCODE_SOFT_RIGHT)), "malformed legacy");
        data.put("right-key", KEYCODE_VOLUME_UP);
        translated(key(KEYCODE_F4), KEYCODE_SOFT_LEFT);
        KeyEvent volume = key(KEYCODE_VOLUME_UP);
        check(normalize(prefs, volume) == volume, "unsafe legacy");
        rejected(KEYCODE_CALL, key(KEYCODE_F4));
        data.put("right-key", KEYCODE_F3);
        KeyEvent f3 = key(KEYCODE_F3);
        check(normalize(prefs, f3) == f3, "activity menu");
        translated(key(KEYCODE_F1), KEYCODE_SOFT_LEFT);
        translated(key(KEYCODE_F2), KEYCODE_SOFT_RIGHT);
        check(assign(prefs, KEYCODE_SOFT_LEFT, key(KEYCODE_A)), "replace legacy");
        check(!data.containsKey("left-key"), "no stale legacy alias");
        check(assign(prefs, KEYCODE_SOFT_LEFT, key(KEYCODE_A)), "same alias");
        for (int code : new int[]{KEYCODE_A, KEYCODE_NUMPAD_5}) {
            for (int meta : new int[]{META_SHIFT_ON, META_CTRL_ON, META_ALT_ON, META_META_ON}) {
                KeyEvent chord = event(code, 42, ACTION_DOWN, 0, meta, 0);
                rejected(KEYCODE_CALL, chord);
                check(normalize(prefs, chord) == chord, "modified key");
            }
        }
        KeyEvent scan = event(KEYCODE_UNKNOWN, KEYCODE_A, ACTION_DOWN, 0, 0, 0);
        check(assign(prefs, KEYCODE_5, scan), "scan alias");
        check(describe(scan).equals(binding(prefs, KEYCODE_5)), "scan description");
        rejected(KEYCODE_MENU, scan);
        translated(scan, KEYCODE_5);
        translated(key(KEYCODE_A), KEYCODE_SOFT_LEFT);
        KeyEvent other = event(KEYCODE_B, KEYCODE_A, ACTION_DOWN, 0, 0, 0);
        check(normalize(prefs, other) == other, "known key wins over scan");
        check(normalize(new Context(prefs), scan).getKeyCode() == KEYCODE_5, "context");
        KeyEvent text = event(KEYCODE_UNKNOWN, KEYCODE_A, ACTION_MULTIPLE, 0, 0, 0);
        check(normalize(prefs, text) == text, "multiple");
        check(assign(prefs, KEYCODE_F3, key(1001)), "vendor key");
        translated(key(1001), KEYCODE_F3);
        data.put("keypad.automatic", true);
        data.put("favourites", "keep");
        reset(prefs);
        check(data.size() == 2 && data.containsKey("keypad.automatic") && data.containsKey("favourites"),
                "scoped reset");
        check(normalize(prefs, scan) == scan, "reset scan");
        System.out.println("HardwareKeys passed " + checks + " checks");
    }
}
