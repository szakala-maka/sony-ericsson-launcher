package dev.k770.nativeui.jme;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import android.widget.Toast;
import dev.k770.nativeui.AppMenuPins;
import dev.k770.nativeui.NativeAndroidBridge;
import dev.k770.nativeui.SonyUi;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.jme.MenuTest.*;

final class PinTest {
    private static final String MAIN = "demo/demo.Main", ALIAS = "demo/demo.Alias";
    private static final class Prefs implements SharedPreferences {
        final HashMap<String, String> values = new HashMap<>();
        public String getString(String key, String fallback) { return values.getOrDefault(key, fallback); }
        public Editor edit() {
            return new Editor() {
                final HashMap<String, String> edits = new HashMap<>();
                public Editor putString(String key, String value) { edits.put(key, value); return this; }
                public void apply() { values.putAll(edits); }
            };
        }
    }

    private static Canvas draw(SonyJmeApp menu) throws Exception {
        // The separate archive checks exercise suite resources. Skip their asynchronous load here.
        Field started = SonyJmeApp.class.getDeclaredField("loadingStarted");
        started.setAccessible(true);
        started.setBoolean(menu, true);
        Canvas canvas = new Canvas();
        menu.draw(canvas);
        return canvas;
    }

    static void run() throws Exception {
        Prefs prefs = new Prefs();
        AppMenuPins pins = new AppMenuPins(prefs);
        check(!pins.toggle(true, null) && !pins.toggle(false, "demo")
                && !pins.toggle(false, MAIN + "\n" + ALIAS) && prefs.values.isEmpty(), "invalid component");
        check(pins.toggle(false, MAIN) && pins.toggle(false, ALIAS) && pins.toggle(true, MAIN), "add");
        pins = new AppMenuPins(prefs);
        check(pins.components(false).equals(Arrays.asList(MAIN, ALIAS))
                && pins.contains(true, MAIN) && !pins.contains(true, ALIAS), "persist exact components");
        NativeAndroidBridge bridge = new NativeAndroidBridge();
        bridge.catalog.add(bridge.new App(ALIAS, "Demo"));
        bridge.catalog.add(bridge.new App(MAIN, "Demo"));
        SonyUi ui = new SonyUi();
        SonyJmeApp menu = new SonyJmeApp(ui, pins, bridge);
        Bundle returning = new Bundle();
        returning.putBoolean("android-return", true);
        menu.open("Applications", returning);
        menu.resume();
        state(menu, 2, 0, 0);
        press(menu, SELECT, DOWN);
        state(menu, 3, 0, 0);
        check(ui.drawers == 1 && MAIN.equals(menu.save().getString("component")), "Android apps row");
        menu.key(SELECT, 0, 1);
        menu.key(LSK, 0, 1);
        check(bridge.launches.isEmpty(), "no automatic launch");
        press(menu, SELECT, DOWN, LSK);
        check(bridge.launches.equals(Arrays.asList(MAIN, ALIAS)), "launch only selected component");
        press(menu, RSK, DOWN);
        draw(menu);
        check(ui.more.equals(Arrays.asList("Remove shortcut", "App info")), "pin actions");
        Bundle saved = menu.save();
        pins.toggle(false, MAIN);
        menu = new SonyJmeApp(ui, pins, bridge);
        menu.restore(saved);
        menu.resume();
        state(menu, 3, 1, 1);
        check(ALIAS.equals(menu.save().getString("component")) && ui.activity.launches == 0,
                "recreate More by component after reorder");
        press(menu, SELECT);
        check(ui.activity.launches == 1 && "package:demo".equals(ui.activity.last.data)
                && "android.settings.APPLICATION_DETAILS_SETTINGS".equals(ui.activity.last.action), "app info");
        bridge.catalog.remove(0);
        press(menu, SELECT);
        check(bridge.launches.size() == 2 && Toast.shown == 1
                && draw(menu).labels.get(212).startsWith("Unavailable"), "no fallback to package sibling");
        bridge.catalog.add(bridge.new App(ALIAS, "Renamed"));
        menu.resume();
        check("Renamed".equals(draw(menu).labels.get(212)), "refresh label after reinstall");
        pins.toggle(false, MAIN);
        press(menu, RSK, SELECT);
        check(!pins.contains(false, ALIAS) && pins.contains(false, MAIN), "remove alias only");
        menu.restore(saved);
        menu.resume();
        state(menu, 0, 0, 0);
        check(bridge.launches.size() == 2 && ui.activity.launches == 1, "removed pin cannot transfer action");

        menu.open("Games", null);
        menu.resume();
        press(menu, UP);
        state(menu, 2, 0, 0);
        check(MAIN.equals(draw(menu).icons.get(161)), "first Games pin icon");
        press(menu, SELECT, RSK);
        menu.key(SELECT, 0, 1);
        check(pins.contains(true, MAIN) && bridge.launches.size() == 3 && ui.drawers == 1, "Games launch");
        bridge.catalog.clear();
        menu.resume();
        press(menu, SELECT);
        check(!pins.contains(true, MAIN) && pins.contains(false, MAIN), "remove missing shortcut independently");
        for (int i = 0; i < 10; i++) {
            String id = "test/test.Item" + i;
            pins.toggle(true, id);
            bridge.catalog.add(0, bridge.new App(id, "Item " + i));
        }
        menu.open("Games", null);
        menu.resume();
        press(menu, UP);
        state(menu, 11, 0, 0);
        Canvas last = draw(menu);
        check(ui.focus == 12 && last.labels.size() == 7 && "Item 3".equals(last.labels.get(88))
                && "Item 9".equals(last.labels.get(274)) && "test/test.Item9".equals(last.icons.get(254)),
                "scroll labels and icons with focus");
        press(menu, DOWN);
        state(menu, 0, 0, 0);
        String invalid = MAIN + "\n" + MAIN;
        prefs.values.put("android-menu-games", invalid);
        check(!pins.toggle(true, ALIAS) && invalid.equals(prefs.values.get("android-menu-games"))
                && pins.contains(false, MAIN), "preserve malformed preference");
        System.out.println("Independent pins, aliases, refresh, recreation, launch, More and scrolling passed");
    }
}
