package dev.k770.nativeui.bluetooth;

import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.bluetooth.BluetoothBackend.Device;
import dev.k770.nativeui.bluetooth.BluetoothBackend.State;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Connectivity > Bluetooth, plus the same Handsfree entry under Calls. */
public final class SonyBluetoothApp implements SonyApp {
    private static final String PAIRED = "MenuItem_Bt_MyDevices", CONNECTED = "MenuItem_Bt_Connected",
            HANDSFREE = "MenuItem_Bt_Handsfree", VISIBILITY = "MenuItem_Bt_Visibility";
    private static final String LIST = "list", MORE = "more", DETAIL = "detail";
    private final SonyUi ui;
    private final BluetoothBackend backend;
    private final List<Device> devices = new ArrayList<>();
    private String entry = PAIRED, page = LIST;
    private State state = State.LOADING;
    private int selected, option, scroll, limit, generation;
    private boolean active, settingsFailed;

    public SonyBluetoothApp(SonyUi ui) { this(ui, new AndroidBluetoothBackend(ui.activity)); }

    public SonyBluetoothApp(SonyUi ui, BluetoothBackend backend) {
        this.ui = ui;
        this.backend = backend;
    }

    @Override public String appId() { return "bluetooth"; }

    public static boolean supports(String id) {
        return PAIRED.equals(id) || CONNECTED.equals(id) || HANDSFREE.equals(id) || VISIBILITY.equals(id);
    }

    @Override public boolean open(String id, Bundle arguments) {
        if (!supports(id)) return false;
        pause();
        entry = id;
        page = LIST;
        selected = option = scroll = limit = 0;
        settingsFailed = false;
        return true;
    }

    @Override public void resume() {
        if (active) return;
        active = true;
        int token = ++generation;
        BluetoothBackend.Listener listener = (snapshot, rows) -> {
            if (!active || token != generation) return;
            state = snapshot;
            devices.clear();
            if (state == State.ON || state == State.LIMITED) {
                for (Device device : rows) {
                    if ((PAIRED.equals(entry) && device.paired)
                            || (CONNECTED.equals(entry) && device.connected())
                            || (HANDSFREE.equals(entry) && (device.headsetConnected
                                || (device.paired && device.handsfreeCapable)))) devices.add(device);
                }
            }
            if (state != State.LOADING) {
                selected = Math.min(selected, Math.max(0, devices.size() - 1));
                if (devices.isEmpty() && DETAIL.equals(page)) page = LIST;
                option = Math.min(option, optionCount() - 1);
            }
            ui.invalidate();
        };
        if (VISIBILITY.equals(entry)) backend.startVisibility(listener);
        else backend.start(listener);
        ui.invalidate();
    }

    @Override public void pause() {
        ++generation;
        if (active) backend.stop();
        active = false;
        devices.clear();
        state = State.LOADING;
    }

    @Override public void destroy() { pause(); }

    private String title() throws IOException {
        switch (entry) {
            case CONNECTED: return ui.label("BT_LIST_OF_CON_DEVICES_TXT");
            case HANDSFREE: return ui.label("BT_HANDSFREE_TXT");
            case VISIBILITY: return ui.label("BT_VISIBILITY_TXT");
            default: return ui.label("BT_MY_DEVICES_TXT");
        }
    }

    private String action() throws IOException {
        if (state == State.ON || state == State.LIMITED) {
            if (PAIRED.equals(entry)) return ui.text("New device");
            if (HANDSFREE.equals(entry)) return ui.text("New handsfree");
        }
        return ui.text("Settings");
    }

    private String status() throws IOException {
        switch (state) {
            case LOADING: return "Reading Bluetooth status...";
            case DENIED: return "Nearby devices access is required. Allow it in Access to read Bluetooth devices.";
            case OFF: return ui.text("Bluetooth currently off.");
            case UNAVAILABLE: return "Bluetooth unavailable.";
            default: break;
        }
        switch (entry) {
            case VISIBILITY:
                String hint = "Android controls visibility in Bluetooth settings.";
                switch (backend.visibility()) {
                    case VISIBLE: return ui.text("Show phone") + "\n" + hint;
                    case HIDDEN: return ui.text("Hide phone") + "\n" + hint;
                    default: return "Visibility unknown.\n" + hint;
                }
            case CONNECTED:
                return state == State.LIMITED ? "Could not read all Bluetooth audio connections."
                        : "No headset or A2DP connections.";
            case HANDSFREE:
                return state == State.LIMITED ? "Could not read all headset connections."
                        : ui.text("No handsfree\nfound");
            default: return ui.text("No paired\ndevices added");
        }
    }

    private String name(Device device) throws IOException {
        return device.name.isEmpty() ? ui.text("Unknown") : device.name;
    }

    private String detail(Device device) throws IOException {
        String body = name(device) + "\n" + (device.paired ? "Paired" : "Not paired");
        if (device.handsfreeCapable) body += "\n" + ui.text("Handsfree");
        if (device.headsetConnected) body += "\n" + ui.text("Headset") + ": " + ui.text("Connected");
        if (device.a2dpConnected) body += "\nA2DP: " + ui.text("Connected");
        if (state == State.LIMITED) body += "\nAudio status incomplete.";
        else if (!device.connected()) body += "\nNo headset or A2DP connection.";
        return body;
    }

    private void message(Canvas canvas, String title, String body, String left, String right) throws IOException {
        limit = Math.max(0, ui.wrap(body, 20, 230).size() - 9);
        scroll = Math.min(scroll, limit);
        ui.message(canvas, title, body, scroll, left, right);
    }

    @Override public void draw(Canvas canvas) throws IOException {
        if (settingsFailed) {
            message(canvas, title(), "Android Bluetooth settings unavailable.", ui.text("OK"), "");
            return;
        }
        if (state == State.LOADING) {
            ui.message(canvas, title(), status(), 0, "", ui.text("Back"));
            return;
        }
        if (!devices.isEmpty() && DETAIL.equals(page)) {
            message(canvas, ui.text("Details"), detail(devices.get(selected)), ui.text("Settings"), ui.text("Back"));
            return;
        }
        if (devices.isEmpty()) {
            message(canvas, title(), status(), action(), ui.text("More"));
        } else {
            List<String> rows = new ArrayList<>();
            for (Device device : devices) rows.add(name(device));
            ui.list(canvas, title(), rows, selected, ui.text("Details"), ui.text("More"));
        }
        if (MORE.equals(page)) {
            List<String> options = devices.isEmpty()
                    ? Arrays.asList(action(), ui.text("Refresh"))
                    : Arrays.asList(ui.text("Details"), action(), ui.text("Refresh"));
            ui.messageMore(canvas, options, option, ui.text("Select"), ui.text("Back"));
        }
    }

    private int optionCount() { return devices.isEmpty() ? 2 : 3; }

    private void settings() {
        page = LIST;
        scroll = 0;
        settingsFailed = !backend.openSettings();
    }

    private void exit() {
        pause();
        ui.exit();
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (repeat != 0 && key != UP && key != DOWN) return true;
        boolean ok = key == SELECT || key == LSK;
        int step = key == UP ? -1 : key == DOWN ? 1 : 0;
        if (key == END) exit();
        else if (settingsFailed) {
            if (ok || key == BACK || key == RSK) settingsFailed = false;
        } else if (state == State.LOADING) {
            if (key == BACK || key == RSK) exit();
        } else if (MORE.equals(page)) {
            int count = optionCount();
            if (step != 0) option = (option + step + count) % count;
            else if (key == BACK || key == RSK) page = LIST;
            else if (ok) {
                page = LIST;
                scroll = 0;
                if (option == count - 1) {
                    pause();
                    resume();
                } else if (option == count - 2) settings();
                else page = DETAIL;
            }
        } else if (DETAIL.equals(page)) {
            if (key == BACK || key == RSK) {
                page = LIST;
                scroll = 0;
            } else if (ok) settings();
            else scroll = Math.max(0, Math.min(scroll + step, limit));
        } else if (key == BACK) exit();
        else if (key == RSK || key == MENU) {
            option = 0;
            page = MORE;
        } else if (ok) {
            if (devices.isEmpty()) settings();
            else {
                scroll = 0;
                page = DETAIL;
            }
        } else if (step != 0) {
            if (devices.isEmpty()) scroll = Math.max(0, Math.min(scroll + step, limit));
            else selected = (selected + step + devices.size()) % devices.size();
        }
        ui.invalidate();
        return true;
    }

    @Override public Bundle save() {
        Bundle saved = new Bundle();
        saved.putString("entry", entry);
        saved.putString("page", page);
        saved.putInt("selected", selected);
        saved.putInt("option", option);
        saved.putInt("scroll", scroll);
        return saved;
    }

    @Override public void restore(Bundle saved) {
        if (saved == null || !open(saved.getString("entry"), null)) {
            open(PAIRED, null);
            return;
        }
        String previous = saved.getString("page");
        if (DETAIL.equals(previous) || MORE.equals(previous)) page = previous;
        selected = Math.max(0, saved.getInt("selected"));
        option = Math.max(0, Math.min(2, saved.getInt("option")));
        scroll = Math.max(0, saved.getInt("scroll"));
    }
}
