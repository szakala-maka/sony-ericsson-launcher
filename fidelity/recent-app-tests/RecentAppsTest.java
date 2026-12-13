package dev.k770.nativeui;

import dev.k770.nativeui.NativeAndroidBridge.App;
import dev.k770.nativeui.activity.RecentApps;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

import static dev.k770.nativeui.SonyApp.*;

public final class RecentAppsTest {
    private final NativeAndroidBridge bridge = new NativeAndroidBridge();
    private final NativeLauncherActivity host = bridge.host;
    private final SonyUi ui = new SonyUi(host);
    private int backs, launches;
    private final RecentApps panel = new RecentApps(ui, () -> backs++, () -> launches++);

    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    private void keys(int... keys) throws IOException {
        for (int key : keys) panel.key(key);
        panel.draw(null);
    }

    private void open() throws IOException {
        panel.open();
        keys();
    }

    private void record(int n) { RecentApps.record(host, "pkg/Activity" + n); }

    private void run() throws IOException {
        for (int i = 0; i < 10; i++) host.catalog.add(bridge.new App("pkg/Activity" + i, "App " + i));
        record(0);
        open();
        keys(SELECT, UP, DOWN, CLEAR);
        check(ui.body.startsWith("Off") && ui.keys.equals("Turn on/Back"), "explicit opt-in");
        check(ui.body.contains("opened here") && ui.body.contains("launcher process"), "scope");
        check(host.scans == 0 && host.prefs.writes == 0, "no reads of catalog or writes while off");
        keys(BACK);
        int frames = ui.frames;
        panel.refresh();
        keys(LSK, SELECT, BACK);
        check(ui.frames == frames && backs == 1, "closed panel ignores input and refresh");
        open();
        keys(LSK);
        check(Boolean.TRUE.equals(host.prefs.enabled) && ui.body.startsWith("No recent"), "starts empty");
        keys(SELECT, LSK, RSK);
        panel.refresh();
        keys();
        check(ui.more.equals(Collections.singletonList("Turn off")), "empty actions");
        keys(BACK, BACK);
        check(backs == 2, "Back cancels More then exits");

        for (int i = 0; i < 9; i++) record(i);
        record(3);
        open();
        check(ui.rows.equals(Arrays.asList("App 3", "App 8", "App 7", "App 6",
                "App 5", "App 4", "App 2", "App 1")), "bounded unique component order");
        keys(UP);
        check(ui.row == 7, "wrap up");
        keys(DOWN, DOWN);
        check(ui.row == 1 && ui.keys.equals("Open/More"), "wrap down");
        App replacement = bridge.new App("pkg/Activity8", "App 3");
        host.catalog.set(8, replacement);
        Collections.reverse(host.catalog);
        record(9);
        panel.refresh();
        keys();
        check(ui.row == 2 && ui.rows.get(2).equals("App 3"), "pin component after relabel and reorder");
        check(bridge.attempts == 0 && launches == 0, "never launch on open, draw, refresh or navigation");
        replacement.available = false;
        keys(SELECT);
        check(bridge.last == replacement && launches == 0 && ui.row == 2, "failure stays in place");
        host.catalog.remove(replacement);
        panel.refresh();
        keys(SELECT, LSK);
        check(ui.rows.get(2).equals("Unavailable") && ui.keys.equals("/More")
                && bridge.attempts == 1, "missing component cannot target duplicate label");
        replacement.available = true;
        host.catalog.add(replacement);
        panel.refresh();
        keys(LSK, SELECT);
        check(bridge.last == replacement && bridge.attempts == 2 && launches == 1, "fresh target and close");
        open();
        check(ui.row == 0 && ui.rows.get(0).equals("App 3"), "successful reopen moves to front");
        keys(RSK);
        check(ui.more.equals(Arrays.asList("Remove entry", "Clear list", "Turn off")), "More actions");
        record(7);
        panel.refresh();
        keys(SELECT);
        check(ui.more == null && ui.row == 1 && ui.rows.size() == 7 && ui.rows.get(1).equals("App 9")
                && ui.rows.get(2).equals("App 3"), "remove pinned entry, keep neighbor and same-label app");
        keys(RSK, DOWN, SELECT);
        check(ui.question.equals("Clear list?") && ui.keys.equals("Yes/No"), "confirmation");
        keys(RSK);
        check(ui.question.isEmpty() && ui.rows.size() == 7 && ui.row == 1, "No keeps rows and focus");
        keys(RSK, DOWN, LSK, BACK);
        check(ui.rows.size() == 7 && ui.more == null, "Back cancels");
        keys(RSK, DOWN, SELECT, LSK);
        check(ui.body.startsWith("No recent") && host.prefs.writes == 1, "confirmed clear keeps opt-in");
        record(1);
        panel.refresh();
        keys(RSK, DOWN, DOWN, SELECT);
        check(ui.body.startsWith("Off") && Boolean.FALSE.equals(host.prefs.enabled), "turn off");
        keys(LSK);
        check(ui.body.startsWith("No recent"), "turn off forgets history");
        record(2);
        panel.refresh();
        keys(RSK);
        for (int i = 9; i > 0; i--) if (i != 2) record(i);
        panel.refresh();
        keys();
        check(ui.more == null && ui.rows.size() == 8, "eviction cancels pending action");
        keys(RSK);
        RecentApps.clear();
        keys(SELECT);
        check(ui.body.startsWith("No recent") && host.prefs.writes == 3, "memory-only reset");
        keys(RSK, SELECT);
        check(ui.body.startsWith("Off") && host.prefs.writes == 4, "disable when empty");
        host.prefs.enabled = "invalid";
        record(2);
        open();
        check(ui.body.startsWith("Off") && host.prefs.writes == 4, "bad preference fails closed");
        check(bridge.attempts == 2 && launches == 1, "actions never launch");
    }

    public static void main(String[] args) throws IOException {
        new RecentAppsTest().run();
        System.out.println("Recent apps host checks passed");
    }
}
