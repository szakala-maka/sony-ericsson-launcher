import android.content.SharedPreferences;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.keypad.HardwareKeys;
import dev.k770.nativeui.keypad.KeySetup;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import static android.view.KeyEvent.*;

public final class KeySetupTest {
    private static final Map<String, Integer> saved = new HashMap<>();
    private static final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
            KeySetupTest.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class},
            (self, method, args) -> {
                switch (method.getName()) {
                    case "getInt": return saved.getOrDefault(args[0], (Integer) args[1]);
                    case "edit": return self;
                    case "remove": saved.remove(args[0]); return self;
                    case "putInt": saved.put((String) args[0], (Integer) args[1]); return self;
                    case "apply": return null;
                    default: throw new AssertionError(method);
                }
            });
    private static final SonyUi ui = new SonyUi();
    private static int exits;
    private static final KeySetup setup = new KeySetup(ui, prefs, () -> exits++);
    private static final int OK = KEYCODE_DPAD_CENTER, DOWN = KEYCODE_DPAD_DOWN, UP = KEYCODE_DPAD_UP;

    private static KeyEvent event(int action, int code, int repeat, int flags) {
        return new KeyEvent(100, action == ACTION_UP ? 850 : 100 + repeat * 100,
                action, code, repeat, 0, 3, 99, flags, 0);
    }
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError(ui.screen + " " + saved);
    }
    private static void send(int action, int code, int repeat, int flags) {
        check(setup.dispatch(event(action, code, repeat, flags)));
    }
    private static void tap(int... keys) {
        for (int key : keys) {
            send(ACTION_DOWN, key, 0, 0);
            send(ACTION_UP, key, 0, 0);
        }
    }
    private static void expect(String... fragments) throws IOException {
        setup.draw(null);
        for (String fragment : fragments) check(ui.screen.contains(fragment));
    }

    public static void main(String[] args) throws Exception {
        check(!setup.dispatch(event(ACTION_DOWN, OK, 0, 0)));
        setup.open(0);
        send(ACTION_UP, OK, 0, 0);
        send(ACTION_DOWN, DOWN, 2, 0);
        expect("Key setup/Test keys");
        tap(OK);
        send(ACTION_UP, OK, 0, 0);
        expect("Press a key");
        send(ACTION_DOWN, KEYCODE_F1, 0, 0);
        send(ACTION_DOWN, KEYCODE_F1, 4, 0);
        expect("Down", "Scan 99", "Action Left softkey", "Hold 400 ms", "Repeats 4");
        send(ACTION_UP, KEYCODE_F1, 0, 0);
        expect("Up", "Hold 750 ms", "Repeats 4");
        tap(KEYCODE_F2);
        expect("Right softkey", "Repeats 0");
        check(!ui.screen.contains("Left softkey"));
        tap(KEYCODE_BACK, DOWN, OK);
        expect("Left softkey/Change", "Current key/Default");
        tap(DOWN);
        expect("Left softkey/Change");
        tap(OK, OK);
        expect("reserved");
        send(ACTION_DOWN, KEYCODE_F4, 0, 0);
        send(ACTION_UP, KEYCODE_F4, 0, FLAG_CANCELED);
        expect("Press the new key");
        tap(KEYCODE_F4);
        expect("/No/Yes/No", "Use this key?", "F4");
        send(ACTION_DOWN, KEYCODE_F1, 1, 0);
        send(ACTION_UP, KEYCODE_F1, 0, 0);
        check(saved.isEmpty());
        tap(OK);
        check(saved.isEmpty());
        tap(OK, KEYCODE_F4, KEYCODE_F1);
        expect("Current key/F4");
        tap(KEYCODE_BACK, DOWN, OK, OK, KEYCODE_F4);
        expect("Already assigned");
        tap(KEYCODE_UNKNOWN, UP, OK);
        expect("Current key/Scan 99");
        tap(DOWN, OK, KEYCODE_F2);
        expect("Current key/Scan 99");
        tap(DOWN, OK, KEYCODE_F1);
        expect("Current key/Default");
        check("F4".equals(HardwareKeys.binding(prefs, KEYCODE_SOFT_LEFT)));

        setup.open(0);
        tap(UP, OK, KEYCODE_BACK);
        check(!saved.isEmpty());
        tap(OK, KEYCODE_F1);
        check(saved.isEmpty());
        send(ACTION_DOWN, KEYCODE_MENU, 0, 0);
        tap(KEYCODE_BACK);
        check(!setup.visible() && exits == 1);
        send(ACTION_DOWN, KEYCODE_MENU, 1, 0);
        send(ACTION_UP, KEYCODE_MENU, 0, 0);
        check(!setup.dispatch(event(ACTION_UP, KEYCODE_MENU, 0, 0)));

        setup.open(KEYCODE_SOFT_RIGHT);
        expect("Right softkey/Change");
        tap(OK, KEYCODE_F4);
        send(ACTION_DOWN, KEYCODE_F1, 0, 0);
        check(setup.dispatch(new KeyEvent(40, 100, ACTION_UP, KEYCODE_F1, 0, 0, 3, 99, 0, 0)));
        check(saved.isEmpty());
        setup.close();
        check(!setup.visible() && exits == 1 && saved.isEmpty());
        setup.open(KEYCODE_SOFT_LEFT);
        send(ACTION_UP, KEYCODE_F1, 0, 0);
        expect("Left softkey/Change");

        setup.open(0);
        for (int i = 0; i < 13; i++) tap(DOWN);
        tap(OK, OK, KEYCODE_F4, KEYCODE_F1);
        expect("Select/Change", "Current key/F4");
        tap(OK);
        send(ACTION_DOWN, KEYCODE_F4, 0, 0);
        send(ACTION_DOWN, KEYCODE_F4, 3, 0);
        send(ACTION_UP, KEYCODE_F4, 0, 0);
        expect("Select/No", "Use this key?");
        tap(KEYCODE_F4);
        expect("Select/Change");
        System.out.println("PASS modal navigation, tester, capture, confirmation, removal, reset and input isolation");
    }
}
