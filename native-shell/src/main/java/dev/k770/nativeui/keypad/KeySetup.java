package dev.k770.nativeui.keypad;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static android.view.KeyEvent.*;

/** Modal hardware key setup. Receives the physical event before launcher translation. */
public final class KeySetup {
    private enum Page { HIDDEN, ROOT, TEST, TARGET, CAPTURE, ASSIGN, REMOVE, RESET }
    private static final int[] TARGETS = {
        0, KEYCODE_SOFT_LEFT, KEYCODE_SOFT_RIGHT, KEYCODE_CALL, KEYCODE_ENDCALL,
        KEYCODE_DEL, KEYCODE_ESCAPE, KEYCODE_F3, KEYCODE_MENU, KEYCODE_DPAD_UP,
        KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER,
        KEYCODE_0, KEYCODE_1, KEYCODE_2, KEYCODE_3, KEYCODE_4, KEYCODE_5,
        KEYCODE_6, KEYCODE_7, KEYCODE_8, KEYCODE_9, KEYCODE_STAR, KEYCODE_POUND,
        KEYCODE_PLUS, -1
    };
    private static final List<String> LABELS = Arrays.asList(
        "Test keys", "Left softkey", "Right softkey", "Call", "End", "Clear", "Back",
        "Activity menu", "Menu", "Up", "Down", "Left", "Right", "Select",
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#", "+",
        "Restore defaults");
    private static final List<String> EDIT = Arrays.asList("Change", "Remove");
    private static final List<String> CHANGE = Collections.singletonList("Change");
    private static final List<String> CONFIRM = Arrays.asList("Yes", "No");

    private final SonyUi ui;
    private final SharedPreferences prefs;
    private final Runnable onClose;
    private Page page = Page.HIDDEN;
    private int row, choice;
    private String detail = "";
    private KeyEvent candidate;
    private final Set<String> held = new HashSet<>();
    private KeyEvent press;
    private int repeats;

    public KeySetup(SonyUi ui, SharedPreferences prefs, Runnable close) {
        this.ui = ui;
        this.prefs = prefs;
        this.onClose = close;
    }

    public void open(int target) {
        close();
        row = target == KEYCODE_SOFT_LEFT ? 1 : target == KEYCODE_SOFT_RIGHT ? 2 : 0;
        page = row == 0 ? Page.ROOT : Page.TARGET;
    }

    public boolean visible() { return page != Page.HIDDEN; }

    public void close() {
        held.clear();
        page = Page.HIDDEN;
        row = choice = repeats = 0;
        press = candidate = null;
        detail = "";
    }

    public void back() {
        if (!visible()) return;
        press = candidate = null;
        detail = "";
        choice = 0;
        switch (page) {
            case ROOT:
                // Keep consuming any other keys held across a user exit.
                page = Page.HIDDEN;
                onClose.run();
                break;
            case ASSIGN: case REMOVE: case CAPTURE:
                page = Page.TARGET;
                break;
            default:
                page = Page.ROOT;
        }
    }

    private static String identity(KeyEvent e) {
        return e.getDeviceId() + "/" + e.getKeyCode() + "/" + e.getScanCode();
    }

    public boolean dispatch(KeyEvent raw) {
        if (!visible() && held.isEmpty()) return false;
        int action = raw.getAction();
        if (action != ACTION_DOWN && action != ACTION_UP) return visible();
        String id = identity(raw);
        boolean fresh = action == ACTION_DOWN && raw.getRepeatCount() == 0;
        if (!visible()) {
            if (fresh) { held.remove(id); return false; }
            return action == ACTION_UP ? held.remove(id) : held.contains(id);
        }

        if (fresh) {
            if (!held.add(id)) return true;
            // A chord must never complete a capture or approve a pending change.
            press = held.size() == 1 || raw.getKeyCode() == KEYCODE_BACK ? new KeyEvent(raw) : null;
            repeats = 0;
        } else if (action == ACTION_UP) {
            if (press != null && identity(press).equals(id)
                    && raw.getDownTime() < press.getDownTime()) return true;
            held.remove(id);
        }
        // Ignore the release that opened the page, stray repeats and cancelled gestures.
        if (press == null || !identity(press).equals(id)) return true;
        if (raw.isCanceled()) { press = null; return true; }
        int key = HardwareKeys.normalize(prefs, press).getKeyCode();
        boolean back = press.getKeyCode() == KEYCODE_BACK || press.getKeyCode() == KEYCODE_ESCAPE;
        if (page == Page.TEST && !back && key != KEYCODE_ESCAPE) {
            repeats = Math.max(repeats, raw.getRepeatCount());
            detail = "Code " + raw.getKeyCode() + "\nScan " + raw.getScanCode()
                    + "\nAction " + label(key) + "\n" + (action == ACTION_UP ? "Up" : "Down")
                    + "\nHold " + Math.max(0, raw.getEventTime() - press.getDownTime())
                    + " ms\nRepeats " + repeats;
        }
        if (action == ACTION_UP) {
            KeyEvent down = press;
            press = null;
            if (back) back();
            else if (page == Page.CAPTURE) capture(down);
            else if (key == KEYCODE_ESCAPE) back();
            else if (page != Page.TEST) {
                if (key == KEYCODE_MENU && raw.getEventTime() - down.getDownTime() >= 650) return true;
                navigate(key, down);
            }
        }
        return true;
    }

    private static String label(int key) {
        if (key == KEYCODE_ENTER || key == KEYCODE_NUMPAD_ENTER) return "Select";
        if (key == KEYCODE_CLEAR) return "Clear";
        for (int i = 1; i < TARGETS.length - 1; i++)
            if (TARGETS[i] == key) return LABELS.get(i);
        return "Unassigned";
    }

    private void capture(KeyEvent down) {
        detail = HardwareKeys.problem(prefs, TARGETS[row], down);
        if (!detail.isEmpty()) return;
        candidate = down;
        choice = 1;
        page = Page.ASSIGN;
    }

    private void navigate(int key, KeyEvent down) {
        if (key == KEYCODE_SOFT_RIGHT) { back(); return; }
        if (key == KEYCODE_DPAD_UP || key == KEYCODE_DPAD_DOWN) {
            if (page == Page.ROOT) {
                int count = TARGETS.length;
                row = (row + (key == KEYCODE_DPAD_UP ? count - 1 : 1)) % count;
            } else if (page != Page.TARGET || hasBinding()) {
                choice = 1 - choice;
            }
            return;
        }
        boolean left = key == KEYCODE_SOFT_LEFT || key == KEYCODE_MENU;
        if (!left && key != KEYCODE_DPAD_CENTER && key != KEYCODE_ENTER
                && key != KEYCODE_NUMPAD_ENTER) return;
        if (page == Page.ROOT) {
            if (row == 0) page = Page.TEST;
            else if (row == TARGETS.length - 1) { page = Page.RESET; choice = 1; }
            else page = Page.TARGET;
        } else if (page == Page.TARGET) {
            page = choice == 0 ? Page.CAPTURE : Page.REMOVE;
        } else {
            // No is initially selected. A captured softkey cannot approve itself.
            if (left && candidate != null && identity(candidate).equals(identity(down))) return;
            if (!left && choice != 0) { back(); return; }
            if (page == Page.RESET) HardwareKeys.reset(prefs);
            else if (page == Page.REMOVE) HardwareKeys.clear(prefs, TARGETS[row]);
            else if (page == Page.ASSIGN && !HardwareKeys.assign(prefs, TARGETS[row], candidate)) {
                detail = HardwareKeys.problem(prefs, TARGETS[row], candidate);
                if (detail.isEmpty()) detail = "Could not save key.";
                candidate = null;
                page = Page.CAPTURE;
                return;
            }
            back();
        }
    }

    private boolean hasBinding() {
        return !"Default".equals(HardwareKeys.binding(prefs, TARGETS[row]));
    }

    public void draw(Canvas c) throws IOException {
        if (!visible()) return;
        // The launcher has already painted the theme background and status strip.
        String title = LABELS.get(row);
        switch (page) {
            case ROOT:
                ui.list(c, "Key setup", LABELS, row, "Select", "Back");
                break;
            case TEST:
                ui.message(c, title, detail.isEmpty() ? "Press a key.\nBack to finish." : detail, 0, "", "");
                break;
            case CAPTURE:
                ui.message(c, title, (detail.isEmpty() ? "" : detail + "\n\n")
                        + "Press the new key.\nBack to cancel.", 0, "", "");
                break;
            case TARGET:
                ui.list(c, title, hasBinding() ? EDIT : CHANGE, choice, "Select", "Back");
                body(c, "Current key\n" + HardwareKeys.binding(prefs, TARGETS[row]));
                break;
            default:
                ui.list(c, title, CONFIRM, choice, "Yes", "No");
                if (page == Page.RESET) body(c, "Restore all default keys?");
                else if (page == Page.REMOVE)
                    body(c, "Remove this key?\n" + HardwareKeys.binding(prefs, TARGETS[row]));
                else body(c, "Use this key?\n" + HardwareKeys.describe(candidate));
        }
    }

    private void body(Canvas c, String text) throws IOException {
        int y = 158;
        for (String line : ui.wrap(text, 20, 230)) {
            ui.text(c, line, 4, y, 20, ui.artwork.color("Text"));
            y += 23;
            if (y > 282) break;
        }
    }
}
