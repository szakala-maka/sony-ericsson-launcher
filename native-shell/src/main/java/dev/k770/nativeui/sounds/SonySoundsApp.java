package dev.k770.nativeui.sounds;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class SonySoundsApp implements SonyApp {
    private static final String BYPASS = "dev.k770.nativeui.sounds.android-settings";
    private static final int STORAGE_REQUEST = 7073;
    private enum Page { LIST, CONFIRM, APPLYING, NOTICE }

    private final SonyUi ui;
    private final SharedPreferences choices, mappings;
    private final SoundPlayback sound;
    private final List<String> rows = new ArrayList<>();
    private SoundCatalog menu;
    private List<String> files;
    private int selected, generation;
    private boolean active, destroyed;
    private String notice;
    private Page page;

    public SonySoundsApp(SonyUi ui) {
        this.ui = ui;
        choices = ui.activity.getSharedPreferences("sony-sounds", Context.MODE_PRIVATE);
        mappings = ui.activity.getSharedPreferences("native-launcher", Context.MODE_PRIVATE);
        sound = new SoundPlayback(ui.activity, message -> {
            if (destroyed || !active) return;
            if (!message.isEmpty()) show(message);
            else ui.invalidate();
        }, () -> {
            choices.edit().remove(SoundCatalog.KEYS.entry).apply();
            if (menu == SoundCatalog.KEYS) {
                rebuildRows();
                if (active) show("Could not load the key sound. Key sound is off.");
            }
        });
        sound.setKey(choices.getString(SoundCatalog.KEYS.entry, ""));
    }

    @Override public String appId() { return "sounds"; }

    @Override public boolean open(String entry, Bundle args) {
        SoundCatalog next = SoundCatalog.route(entry);
        if (destroyed || next == null || (args != null && args.getBoolean(BYPASS))) return false;
        generation++;
        sound.stop();
        menu = next;
        String[] assets = null;
        try { assets = ui.activity.getAssets().list("sony/sounds"); }
        catch (IOException ignored) { /* Primary entries and the Android link remain available. */ }
        files = menu.files(assets == null ? new String[0] : assets);
        String saved = choices.getString(menu.entry, menu.favorites.get(0));
        selected = 1 + Math.max(0, files.indexOf(saved));
        rebuildRows();
        page = Page.LIST;
        return true;
    }

    private void rebuildRows() {
        rows.clear();
        rows.add("Android settings");
        String current = choices.getString(SoundCatalog.KEYS.entry, "");
        for (String file : files) {
            String prefix = menu == SoundCatalog.KEYS && current.equals(file) ? "* " : "";
            rows.add(prefix + SoundCatalog.label(file));
        }
    }

    private String file() { return selected == 0 ? "" : files.get(selected - 1); }

    @Override public void draw(Canvas canvas) throws IOException {
        String title = ui.label(menu.title);
        switch (page) {
            case LIST:
                String right = file().isEmpty() ? "Back" : sound.playing() ? "Stop" : "Play";
                ui.list(canvas, title, rows, selected, "Select", right);
                break;
            case CONFIRM:
                String kind = menu == SoundCatalog.RING ? "ringtone" : "notification sound";
                String body = "Copy " + SoundCatalog.label(file()) + " to shared storage and set it as the Android "
                        + kind + "?" + (menu == SoundCatalog.ALERT ? " Apps can override this default." : "");
                ui.message(canvas, title, body, 0, "Yes", "No");
                break;
            case APPLYING:
                ui.message(canvas, title, "Saving sound...", 0, "", "");
                break;
            case NOTICE:
                ui.message(canvas, title, notice, 0, "OK", "Back");
                break;
        }
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (key == END) return false;
        if (repeat != 0 && key != UP && key != DOWN) return true;
        boolean choose = key == SELECT || key == LSK;
        if (page == Page.APPLYING) return true;
        if (page != Page.LIST) {
            if (choose && page == Page.CONFIRM) apply();
            else if (choose || key == BACK || key == RSK) page = Page.LIST;
        } else if (key == UP || key == DOWN) {
            sound.stop();
            selected = (selected + rows.size() + (key == UP ? -1 : 1)) % rows.size();
        } else if (key == BACK || (key == RSK && file().isEmpty())) {
            sound.stop();
            ui.exit();
        } else if (key == RSK) {
            if (sound.playing()) sound.stop();
            else sound.play(menu, file());
        } else if (choose) {
            sound.stop();
            if (selected == 0) {
                Bundle bypass = new Bundle();
                bypass.putBoolean(BYPASS, true);
                if(menu==SoundCatalog.ALERT)bypass.putBoolean("phone-wide",true);
                ui.open(menu.entry, bypass);
            } else if (menu == SoundCatalog.KEYS) {
                choices.edit().putString(menu.entry, file()).apply();
                rebuildRows();
                sound.setKey(file());
            } else page = Page.CONFIRM;
        }
        ui.invalidate();
        return true;
    }

    private void show(String message) {
        notice = message == null ? "Could not save this sound." : message;
        page = Page.NOTICE;
        ui.invalidate();
    }

    private void apply() {
        try {
            if (!Settings.System.canWrite(ui.activity)) {
                ui.activity.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + ui.activity.getPackageName())));
                return;
            }
            if (Build.VERSION.SDK_INT <= 28 && ui.activity.checkSelfPermission(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                ui.activity.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_REQUEST);
                return;
            }
        } catch (RuntimeException denied) {
            show("Android access unavailable. Try Android settings.");
            return;
        }
        page = Page.APPLYING;
        final SoundCatalog target = menu;
        final String name = file();
        final int request = generation;
        Context context = ui.activity.getApplicationContext();
        new Thread(() -> {
            String message;
            try {
                AndroidTones.apply(context, target, name);
                choices.edit().putString(target.entry, name).apply();
                message = "Android default set to " + SoundCatalog.label(name) + ".";
            } catch (IOException failure) {
                message = failure.getMessage();
            } catch (RuntimeException denied) {
                message = "Android could not set this sound. Check storage and settings access.";
            }
            final String result = message;
            ui.activity.runOnUiThread(() -> {
                if (!destroyed && generation == request) show(result);
            });
        }, "sony-set-tone").start();
    }

    @Override public void permissionResult(int request, String[] permissions, int[] grants) {
        if (request == STORAGE_REQUEST && !destroyed && page == Page.CONFIRM &&
                (grants.length == 0 || grants[0] != PackageManager.PERMISSION_GRANTED))
            show("Storage access is needed to copy the selected tone.");
    }

    /** Called once by the host after startup key queuing, before the BACK and MENU branches. */
    public void onKeyEvent(KeyEvent event) {
        if (destroyed || !sound.keyReady() || event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0
                || event.isCanceled() || !ui.activity.hasWindowFocus()) return;
        int code = event.getKeyCode();
        // Keep Play, Stop and selection free from a second sound.
        if (active && code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN) return;
        if (feedbackKey(code, event.isPrintingKey(), mappings.getInt("left-key", KeyEvent.KEYCODE_F1),
                mappings.getInt("right-key", KeyEvent.KEYCODE_F2))) sound.click();
    }

    static boolean feedbackKey(int code, boolean printing, int left, int right) {
        switch (code) {
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE: case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_HOME: case KeyEvent.KEYCODE_UNKNOWN:
                return false;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_MENU: case KeyEvent.KEYCODE_CALL: case KeyEvent.KEYCODE_ENDCALL:
            case KeyEvent.KEYCODE_SOFT_LEFT: case KeyEvent.KEYCODE_SOFT_RIGHT:
            case KeyEvent.KEYCODE_CLEAR: case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_STAR: case KeyEvent.KEYCODE_POUND:
                return true;
            default:
                return printing || code == left || code == right ||
                        (code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_CENTER)
                        || (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9);
        }
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putString("entry", menu.entry);
        state.putInt("selected", selected);
        return state;
    }

    @Override public void restore(Bundle state) {
        if (state == null || !open(state.getString("entry"), null)) open(SoundCatalog.KEYS.entry, null);
        else selected = Math.max(0, Math.min(state.getInt("selected"), rows.size() - 1));
    }

    @Override public void resume() { active = true; }
    @Override public void pause() { active = false; sound.stop(); }
    public void onHostPause() { sound.stop(); }
    @Override public void destroy() { destroyed = true; active = false; sound.destroy(); }
}
