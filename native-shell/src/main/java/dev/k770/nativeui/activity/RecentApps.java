package dev.k770.nativeui.activity;

import android.content.Context;
import android.graphics.Canvas;
import dev.k770.nativeui.NativeAndroidBridge.App;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;

/** Activity menu extension. Bridge launches and panel events run on the UI thread. */
public final class RecentApps {
    private static final String ENABLED = "recent-enabled";
    private static final int LIMIT = 8;
    // Keep only component IDs across activity recreation. App objects retain their host.
    private static final List<String> history = new ArrayList<>();

    private static boolean enabled(Context context) {
        try {
            return SonyEventsApp.prefs(context).getBoolean(ENABLED, false);
        } catch (ClassCastException invalidPreference) {
            return false;
        }
    }

    /** Called by the bridge only after Android accepted the launch. */
    public static void record(Context context, String componentId) {
        if (!enabled(context)) {
            clear();
            return;
        }
        if (componentId == null || componentId.isEmpty()) return;
        history.remove(componentId);
        history.add(0, componentId);
        if (history.size() > LIMIT) history.remove(LIMIT);
    }

    public static void clear() {
        history.clear();
    }

    private enum Page { CLOSED, OFF, LIST, MORE, CONFIRM }
    private static final String TITLE = "Recent apps";
    private static final String EXPLANATION = "Only the last " + LIMIT + " apps opened here appear "
            + "in this list. It clears when the launcher process ends.";
    private static final List<String> ACTIONS = Arrays.asList("Remove entry", "Clear list", "Turn off");
    private static final List<String> EMPTY_ACTIONS = Collections.singletonList("Turn off");

    private final SonyUi ui;
    private final Runnable back, launched;
    private final List<String> ids = new ArrayList<>();
    private final List<App> apps = new ArrayList<>();
    private Page page = Page.CLOSED;
    private int row, action;

    public RecentApps(SonyUi ui, Runnable back, Runnable launched) {
        this.ui = ui;
        this.back = back;
        this.launched = launched;
    }

    public void open() {
        close();
        page = Page.LIST;
        refresh();
    }

    public void close() {
        page = Page.CLOSED;
        ids.clear();
        apps.clear();
        row = action = 0;
    }

    public void refresh() {
        if (page == Page.CLOSED) return;
        if (!enabled(ui.activity)) {
            clear();
            close();
            page = Page.OFF;
        } else {
            String focus = ids.isEmpty() ? null : ids.get(row);
            ids.clear();
            ids.addAll(history);
            apps.clear();
            if (!ids.isEmpty()) {
                apps.addAll(Collections.nCopies(ids.size(), null));
                for (App app : ((NativeLauncherActivity) ui.activity).shortcutApps()) {
                    int index = ids.indexOf(app.componentId);
                    if (index >= 0) apps.set(index, app);
                }
            }
            // A pending action must never migrate to the occupant of an old row.
            int pinned = ids.indexOf(focus);
            if (pinned >= 0) row = pinned;
            else if (focus != null || !ids.isEmpty() || page == Page.OFF) {
                row = Math.max(0, Math.min(row, ids.size() - 1));
                page = Page.LIST;
            }
        }
        ui.invalidate();
    }

    private void setEnabled(boolean value) {
        clear();
        SonyEventsApp.prefs(ui.activity).edit().putBoolean(ENABLED, value).apply();
        refresh();
    }

    private List<String> actions() {
        return ids.isEmpty() ? EMPTY_ACTIONS : ACTIONS;
    }

    public void key(int key) {
        if (page == Page.CLOSED) return;
        if (key == BACK || (key == RSK && page != Page.LIST)) {
            if (page == Page.MORE || page == Page.CONFIRM) {
                page = Page.LIST;
                ui.invalidate();
            } else {
                close();
                back.run();
            }
            return;
        }
        if (!ids.equals(history)) {
            refresh();
            return;
        }
        boolean vertical = key == UP || key == DOWN;
        int step = key == UP ? -1 : 1;
        boolean accept = key == SELECT || key == LSK;
        switch (page) {
            case OFF:
                if (key == LSK) setEnabled(true);
                return;
            case LIST:
                if (key == RSK) {
                    action = 0;
                    page = Page.MORE;
                } else if (!ids.isEmpty()) {
                    if (vertical) row = Math.floorMod(row + step, ids.size());
                    else if (accept && apps.get(row) != null) {
                        if (apps.get(row).launch()) {
                            close();
                            launched.run();
                        } else refresh();
                        return;
                    }
                }
                break;
            case MORE:
                if (vertical) action = Math.floorMod(action + step, actions().size());
                else if (accept) {
                    if (ids.isEmpty() || action == 2) {
                        setEnabled(false);
                        return;
                    }
                    if (action == 0) {
                        history.remove(ids.get(row));
                        refresh();
                        return;
                    }
                    page = Page.CONFIRM;
                }
                break;
            case CONFIRM:
                if (accept) {
                    clear();
                    refresh();
                    return;
                }
                break;
            default: return;
        }
        ui.invalidate();
    }

    public void draw(Canvas c) throws IOException {
        if (page == Page.CLOSED) return;
        ui.background(c);
        if (page == Page.OFF) {
            ui.message(c, TITLE, "Off\n\n" + EXPLANATION, 0, "Turn on", "Back");
        } else if (ids.isEmpty()) {
            ui.message(c, TITLE, "No recent apps.\n\n" + EXPLANATION, 0, "", "More");
        } else {
            List<String> labels = new ArrayList<>();
            for (App app : apps) labels.add(app == null ? "Unavailable" : app.label);
            ui.list(c, TITLE, labels, row, apps.get(row) == null ? "" : "Open", "More");
        }
        if (page == Page.MORE) {
            ui.dimMessages(c);
            ui.messageMore(c, actions(), action, "Select", "Back");
        } else if (page == Page.CONFIRM) {
            ui.messageDelete(c, TITLE, "Clear list?", "Yes", "No");
        }
    }
}
