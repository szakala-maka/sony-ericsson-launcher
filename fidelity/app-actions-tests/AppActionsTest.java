package dev.k770.nativeui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.UserHandle;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public final class AppActionsTest {
    private static final ComponentName MAIN = new ComponentName("example.app", "example.app.Main");
    private static final ComponentName OTHER = new ComponentName("example.app", "example.app.Other");
    private static final String COMPONENT = MAIN.flattenToString();

    public static void main(String[] args) {
        selection();
        bounds();
        launch();
        failures();
        System.out.println("PASS AppActions scope, labels, ordering, launch revalidation and failures");
    }

    private static ShortcutInfo action() {
        ShortcutInfo info = new ShortcutInfo(MAIN, " exact ", "Create", 2);
        info.dynamic = true;
        info.detail = "Create a file";
        return info;
    }

    private static void selection() {
        Context context = new Context();
        LauncherApps apps = context.apps;
        for (String invalid : Arrays.asList(null, "", "missing", "/Main", "example.app/.Main")) {
            assert AppActions.query(context, invalid).isEmpty();
        }
        assert apps.query == null;

        ShortcutInfo pinned = new ShortcutInfo(MAIN, "p", "\t Send\u202E\n\u00a0now ", 1);
        pinned.pinned = true;
        pinned.detail = new StringBuilder(" \u2066Send\u0000\u2028a\tmessage\u2069");
        ShortcutInfo manifest = new ShortcutInfo(MAIN, "m", "Send now", 1);
        manifest.manifest = true;
        apps.rows.addAll(Arrays.asList(null, action(), pinned, manifest, action()));
        List<AppActions.Item> items = AppActions.query(context, COMPONENT);
        assert MAIN.equals(apps.checkedActivity) && MAIN.getPackageName().equals(apps.checkedPackage);
        assert MAIN.equals(apps.query.activity) && MAIN.getPackageName().equals(apps.query.pkg);
        assert apps.query.flags == (1 | 2 | 8) && apps.query.ids == null;
        assert items.size() == 3;
        assert items.get(0).id.equals("m") && items.get(0).detail.isEmpty();
        assert items.get(1).id.equals("p") && items.get(1).rank == 1;
        assert items.get(1).label.equals("Send now") && items.get(1).detail.equals("Send a message");
        assert items.get(2).id.equals(" exact ");
        assert AppActions.start(context, COMPONENT, items.get(0)) && apps.launched == manifest;
        assert AppActions.start(context, COMPONENT, items.get(1)) && apps.launched == pinned;
        pinned.label = "Changed";
        assert items.get(1).label.equals("Send now");
        try {
            items.clear();
            throw new AssertionError("Mutable action list");
        } catch (UnsupportedOperationException expected) {}

        reject(info -> info.enabled = false);
        reject(info -> info.dynamic = false);
        reject(info -> info.user = new UserHandle(0));
        reject(info -> info.pkg = "other.app");
        reject(info -> info.activity = OTHER);
        reject(info -> info.activity = null);
        reject(info -> info.label = null);
        reject(info -> info.label = "\n\u202e \u2069");
        reject(info -> info.id = null);
        reject(info -> info.id = "");
    }

    private static void reject(Consumer<ShortcutInfo> change) {
        Context context = new Context();
        context.apps.rows.add(action());
        AppActions.Item item = AppActions.query(context, COMPONENT).get(0);
        change.accept(context.apps.rows.get(0));
        assert AppActions.query(context, COMPONENT).isEmpty();
        assert !AppActions.start(context, COMPONENT, item);
        assert context.apps.attempts == 0;
    }

    private static void bounds() {
        Context context = new Context();
        for (int i = 30; i >= 0; i--) {
            ShortcutInfo info = action();
            info.id = "id" + i;
            info.rank = i;
            context.apps.rows.add(info);
        }
        String fill = String.join("", Collections.nCopies(63, "a"));
        ShortcutInfo first = context.apps.rows.get(30);
        first.label = fill + "\ud83d\ude00tail";
        first.detail = fill + fill + fill;
        List<AppActions.Item> items = AppActions.query(context, COMPONENT);
        Collections.reverse(context.apps.rows);
        List<AppActions.Item> reversed = AppActions.query(context, COMPONENT);
        assert items.size() == 16 && reversed.size() == items.size();
        assert items.get(0).label.equals(fill) && items.get(0).detail.length() == 160;
        for (int i = 0; i < items.size(); i++) {
            assert items.get(i).id.equals("id" + i);
            assert reversed.get(i).id.equals(items.get(i).id);
        }
    }

    private static void launch() {
        Context context = new Context();
        LauncherApps apps = context.apps;
        apps.rows.add(action());
        AppActions.Item selected = AppActions.query(context, COMPONENT).get(0);
        apps.rows.clear();
        assert !AppActions.start(context, COMPONENT, selected);
        ShortcutInfo fresh = action();
        apps.rows.add(fresh);
        fresh.activity = OTHER;
        assert !AppActions.start(context, OTHER.flattenToString(), selected);
        fresh.activity = MAIN;
        fresh.label = "Other";
        assert !AppActions.start(context, COMPONENT, selected);
        fresh.label = "Create";
        fresh.detail = "Create another file";
        assert !AppActions.start(context, COMPONENT, selected);
        fresh.detail = "Create  a file";
        fresh.id = "exact";
        assert !AppActions.start(context, COMPONENT, selected);
        fresh.id = selected.id;
        fresh.rank = 4;
        assert !AppActions.start(context, COMPONENT, null);
        assert apps.attempts == 0;
        assert AppActions.start(context, COMPONENT, selected);
        assert apps.query.ids.equals(Collections.singletonList(selected.id));
        assert apps.launched == fresh && apps.attempts == 1;

        apps.launchFailure = new SecurityException();
        assert !AppActions.start(context, COMPONENT, selected);
        assert apps.attempts == 2;
        apps.launchFailure = null;
        apps.revokeAfterRead = true;
        assert !AppActions.start(context, COMPONENT, selected);
        assert apps.attempts == 2;
    }

    private static void failures() {
        Context context = new Context();
        LauncherApps apps = context.apps;
        apps.rows.add(action());
        AppActions.Item selected = AppActions.query(context, COMPONENT).get(0);
        apps.packageEnabled = false;
        assert AppActions.query(context, COMPONENT).isEmpty();
        assert !AppActions.start(context, COMPONENT, selected);
        apps.packageEnabled = true;
        apps.activityEnabled = false;
        assert AppActions.query(context, COMPONENT).isEmpty();
        assert !AppActions.start(context, COMPONENT, selected);
        apps.activityEnabled = true;
        apps.host = false;
        apps.query = null;
        failure(context, selected, SecurityException.class);
        assert apps.query == null;
        apps.host = true;
        apps.queryFailure = new SecurityException();
        failure(context, selected, SecurityException.class);
        apps.queryFailure = new IllegalArgumentException();
        failure(context, selected, IllegalStateException.class);
        apps.queryFailure = null;
        apps.rows = null;
        failure(context, selected, IllegalStateException.class);
        context.apps = null;
        failure(context, selected, IllegalStateException.class);
        assert apps.attempts == 0;
    }

    private static void failure(Context context, AppActions.Item item, Class<?> expected) {
        try {
            AppActions.query(context, COMPONENT);
            throw new AssertionError("Expected " + expected);
        } catch (RuntimeException failure) {
            assert expected.isInstance(failure) : failure;
        }
        assert !AppActions.start(context, COMPONENT, item);
    }
}
