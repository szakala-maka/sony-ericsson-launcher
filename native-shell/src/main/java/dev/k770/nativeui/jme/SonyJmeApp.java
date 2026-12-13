package dev.k770.nativeui.jme;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.LruCache;
import android.widget.Toast;
import dev.k770.nativeui.AppMenuPins;
import dev.k770.nativeui.NativeAndroidBridge;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SonyJmeApp implements SonyApp {
    private static final SuiteListing[] SUITES = {
        new SuiteListing("FaceWarp", "facewarp", "FaceWarp.png"),
        new SuiteListing("Photo Mate", "photomate", "PhotoMate.png"),
        new SuiteListing("FotoQuestFishing", "fotoquest", "icon.png"),
        new SuiteListing("Solitaire 4 Pack", "solitaire", "icon.png")
    };
    // The Sony Ericsson web link is a non-interactive header in the offline shell.
    // securityRows draws the globe, keys, focus, divider and softkeys. Suite names
    // are inset further to leave room for their original 16 px MIDlet icons.
    private static final String[] APPS = {"Sony Ericsson", "", "", "Android apps"};
    private static final String[] GAMES = {"Sony Ericsson", "", ""};
    private static final int[] ICONS = {58934, 59910, 59910, 60885};
    private static final List<String> MORE = Arrays.asList("Information", "Permissions");
    private static final List<String> PIN_MORE = Arrays.asList("Remove shortcut", "App info");
    private static final int LIST = 0, OPTIONS = 1, DETAIL = 2;

    private final SonyUi ui;
    private final AppMenuPins pins;
    private final NativeAndroidBridge bridge;
    private List<String> components = Collections.emptyList();
    private final Map<String, NativeAndroidBridge.App> apps = new HashMap<>();
    private LruCache<String, Drawable> appIcons;
    private String[] rows = GAMES;
    private int[] rowIcons = ICONS;
    private final Bitmap[] icons = new Bitmap[SUITES.length];
    private final String[] information = new String[SUITES.length];
    private boolean loadingStarted;
    private String entry = "Games";
    private int selected, page, option;
    private long focusTime = -1;
    private Paint measure;

    public SonyJmeApp(SonyUi ui) { this(ui, null, null); }

    public SonyJmeApp(SonyUi ui, AppMenuPins pins, NativeAndroidBridge bridge) {
        this.ui = ui;
        this.pins = pins;
        this.bridge = bridge;
    }
    public String appId() { return "jme"; }

    public boolean open(String id, Bundle args) {
        if (!"Games".equals(id) && !"Applications".equals(id)) return false;
        entry = id;
        selected = !games() && args != null && args.getBoolean("android-return") ? 2 : 0;
        page = LIST;
        option = 0;
        focusTime = -1;
        loadRows();
        return true;
    }

    private boolean games() { return "Games".equals(entry); }
    private int builtIns() { return games() ? 2 : 3; }
    private int count() { return builtIns() + components.size(); }
    private int suite(int row) { return games() ? row + 2 : row; }
    private String component() {
        return selected < builtIns() ? null : components.get(selected - builtIns());
    }
    private List<String> options() { return component() == null ? MORE : PIN_MORE; }

    private void loadRows() {
        components = pins == null ? Collections.emptyList() : pins.components(games());
        rows = Arrays.copyOf(games() ? GAMES : APPS, count() + 1);
        Arrays.fill(rows, builtIns() + 1, rows.length, "");
        rowIcons = Arrays.copyOf(ICONS, count() + 1);
        // The Android apps icon at index 3 belongs only to Applications.
        Arrays.fill(rowIcons, builtIns() + 1, rowIcons.length, 0);
    }

    // The host calls resume after opening or restoring, and on return from Android.
    // Keep unavailable components in place so they can be removed or reinstalled.
    @Override public void resume() { refresh(); }

    private void refresh() {
        if (pins == null) return;
        String id = component();
        loadRows();
        if (id != null) {
            int index = components.indexOf(id);
            if (index >= 0) selected = builtIns() + index;
            else {
                selected = builtIns() - 1;
                page = LIST;
                option = 0;
            }
        }
        apps.clear();
        appIcons = null;
        if (!components.isEmpty()) {
            for (NativeAndroidBridge.App app : bridge.apps()) apps.put(app.componentId, app);
        }
        focusTime = -1;
        ui.invalidate();
    }

    private void loadListings() {
        if (loadingStarted) return;
        loadingStarted = true;
        AssetManager assets = ui.activity.getAssets();
        new Thread(() -> {
            for (int i = 0; i < SUITES.length; i++) {
                final int index = i;
                SuiteListing item = SUITES[i];
                try {
                    String info = item.read(assets.open("jme/" + item.id + "/suite.jar"), png -> {
                        Bitmap icon = BitmapFactory.decodeStream(png);
                        if (icon != null && icon.getWidth() == 16 && icon.getHeight() == 16) {
                            icon.setDensity(Bitmap.DENSITY_NONE);
                            ui.activity.runOnUiThread(() -> icons[index] = icon);
                        }
                    });
                    ui.activity.runOnUiThread(() -> information[index] = info);
                } catch (IOException missing) {
                    ui.activity.runOnUiThread(() -> information[index] =
                            item.name + "\nSuite details unavailable");
                }
                ui.invalidate();
            }
        }, "JME menu resources").start();
    }

    public void draw(Canvas c) throws IOException {
        loadListings();
        if (page == DETAIL) {
            ui.message(c, MORE.get(option), details(), 0, "OK", "Back");
            return;
        }
        ui.securityRows(c, entry, rows, rowIcons, selected + 1, "Select", "More");
        long now = ui.motionTime();
        if (focusTime < 0 || now < focusTime) focusTime = now;
        // Match securityRows' seven visible lines, including the offline header.
        int first = Math.max(0, selected + 1 - 6);
        for (int row = Math.max(0, first - 1); row < Math.min(count(), first + 6); row++) {
            int y = 95 + (row - first) * 31;
            String name;
            if (row < 2) {
                int index = suite(row);
                if (icons[index] != null) c.drawBitmap(icons[index], 31, y + 8, null);
                name = SUITES[index].name;
            } else if (row >= builtIns()) {
                String id = components.get(row - builtIns());
                NativeAndroidBridge.App app = apps.get(id);
                name = app == null ? "Unavailable: " + id : app.label;
                if (app != null) drawAppIcon(c, app, y);
            } else continue; // Android apps is drawn by securityRows.
            int save = c.save();
            c.clipRect(49, y, 223, y + 32);
            int offset = row == selected && page == LIST ? pan(name, now - focusTime) : 0;
            ui.text(c, name, 49 - offset, y + 24, 25,
                    ui.artwork.color(row == selected ? "Highlight_text" : "Text"));
            c.restoreToCount(save);
        }
        if (page == OPTIONS) {
            c.drawColor(0x60ffffff);
            ui.messageMore(c, options(), option, "Select", "Back");
        }
    }

    private void drawAppIcon(Canvas c, NativeAndroidBridge.App app, int y) {
        if (appIcons == null) appIcons = new LruCache<>(16);
        int save = c.save();
        try {
            Drawable icon = appIcons.get(app.componentId);
            if (icon == null) {
                icon = app.icon();
                if (icon == null) return;
                appIcons.put(app.componentId, icon);
            }
            c.clipRect(22, y + 4, 46, y + 28);
            icon.setBounds(22, y + 4, 46, y + 28);
            icon.draw(c);
        } catch (RuntimeException invalid) {
            appIcons.remove(app.componentId);
        } finally {
            c.restoreToCount(save);
        }
    }

    // Frame 009 shows only the final "g" of FotoQuestFishing. The time between
    // that frame and the full name is unknown. Use the shell's 20 ms per pixel.
    private int pan(String name, long elapsed) {
        if (elapsed <= 1000) return 0;
        if (measure == null) {
            measure = new Paint();
            measure.setTypeface(ui.artwork.regular);
            measure.setTextSize(25);
            measure.setFontFeatureSettings("kern=0,liga=0");
        }
        int width = (int)Math.ceil(measure.measureText(name));
        if (width <= 174) return 0;
        long phase = elapsed % (1000 + width * 20L);
        return (int)Math.max(0, (phase - 1000) / 20);
    }

    private String details() {
        if (selected == 2) {
            return option == 0 ? "Android apps\nBrowse installed apps. Select an app in the list to open it."
                    : "Android manages access for each app. Review its permissions in Android settings.";
        }
        int index = suite(selected);
        if (option == 1) return SUITES[index].name
                + "\nPrivate storage only. Camera, network, SMS and MMS access are blocked.";
        return information[index] == null ? SUITES[index].name + "\nLoading..." : information[index];
    }

    private void activatePin() {
        String id = component();
        boolean remove = page == OPTIONS && option == 0;
        boolean info = page == OPTIONS && option == 1;
        page = LIST;
        option = 0;
        if (remove) {
            if (pins.contains(games(), id) && !pins.toggle(games(), id))
                Toast.makeText(ui.activity, "Cannot remove shortcut", Toast.LENGTH_SHORT).show();
            refresh();
            return;
        }
        // Resolve the original component again even if package state changed
        // while the list was visible. Never dispatch by row, label or package.
        refresh();
        NativeAndroidBridge.App app = id.equals(component()) ? apps.get(id) : null;
        if (app == null) {
            Toast.makeText(ui.activity, "App unavailable", Toast.LENGTH_SHORT).show();
        } else if (info) {
            try {
                ui.activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", app.packageName, null)));
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                Toast.makeText(ui.activity, "App info unavailable", Toast.LENGTH_SHORT).show();
            }
        } else if (!app.launch()) refresh();
    }

    public boolean key(int key, int unicode, int repeat) {
        switch (key) {
            case UP: case DOWN:
                int step = key == UP ? -1 : 1;
                if (page == LIST) {
                    selected = (selected + step + count()) % count();
                    focusTime = -1;
                } else if (page == OPTIONS) {
                    int size = options().size();
                    option = (option + step + size) % size;
                }
                break;
            case END:
                ui.exit();
                return true;
            case BACK: case RSK: case MENU:
                if (repeat != 0) return true;
                if (page == DETAIL) page = OPTIONS;
                else if (page == OPTIONS) {
                    page = LIST;
                    option = 0;
                    focusTime = -1;
                } else if (key == BACK) {
                    ui.exit();
                    return true;
                } else {
                    option = 0;
                    page = OPTIONS;
                }
                break;
            case SELECT: case LSK:
                if (repeat != 0) return true;
                if (component() != null) {
                    activatePin();
                    return true;
                } else if (page != LIST) {
                    page = page == OPTIONS ? DETAIL : OPTIONS;
                } else if (selected == 2) {
                    ui.open("AndroidAppsFromApplications", new Bundle());
                    return true;
                } else {
                    String id = SUITES[suite(selected)].id;
                    ui.activity.startActivity(new Intent(ui.activity, JmeActivity.class).putExtra("suite", id));
                    return true;
                }
                break;
            default: return false;
        }
        ui.invalidate();
        return true;
    }

    public Bundle save() {
        Bundle state = new Bundle();
        state.putString("entry", entry);
        state.putInt("selected", selected);
        if (component() != null) state.putString("component", component());
        state.putInt("page", page);
        state.putInt("option", option);
        return state;
    }

    public void restore(Bundle state) {
        if (state == null || !open(state.getString("entry"), null)) return;
        int row = state.getInt("selected");
        String id = state.getString("component");
        if (id != null) {
            int index = components.indexOf(id);
            if (index < 0) return;
            selected = builtIns() + index;
        } else {
            if (row < 0 || row >= builtIns()) return;
            selected = row;
        }
        int savedPage = state.getInt("page"), savedOption = state.getInt("option");
        if (savedPage >= LIST && savedPage <= (id == null ? DETAIL : OPTIONS)
                && savedOption >= 0 && savedOption < options().size()) {
            page = savedPage;
            option = savedOption;
        }
    }
}
