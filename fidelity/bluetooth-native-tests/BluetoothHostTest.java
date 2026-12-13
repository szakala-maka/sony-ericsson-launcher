package dev.k770.nativeui.bluetooth;

import android.app.Activity;
import android.bluetooth.*;
import android.os.*;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.bluetooth.BluetoothBackend.*;
import java.nio.file.Paths;
import java.util.*;
import static android.bluetooth.BluetoothProfile.*;
import static dev.k770.nativeui.SonyApp.*;

public final class BluetoothHostTest {
    private static final String PREFIX = "MenuItem_Bt_";

    private static final class Fake implements BluetoothBackend {
        int starts, stops, settings;
        Listener listener;
        State state = State.ON;
        List<Device> devices = Arrays.asList(
            new Device("HBH", true, true, true, true),
            new Device("Car", true, true, false, false),
            new Device("Printer", true, false, false, false),
            new Device("Speaker", false, false, false, true),
            new Device(null, false, false, true, false));

        @Override public void start(Listener callback) {
            starts++;
            listener = callback;
            callback.onState(state, devices);
        }
        @Override public void stop() { stops++; }
        @Override public boolean openSettings() { settings++; return settings == 1; }
    }

    private static void press(SonyBluetoothApp app, int... keys) throws Exception {
        for (int key : keys) {
            assert app.key(key, 0, 0);
            app.draw(null);
        }
    }

    private static void open(SonyBluetoothApp app, String id) throws Exception {
        assert app.open(PREFIX + id, null);
        app.resume();
        app.draw(null);
    }

    private static void controller(SonyUi ui) throws Exception {
        Fake fake = new Fake();
        SonyBluetoothApp app = new SonyBluetoothApp(ui, fake);
        assert app.appId().equals("bluetooth");
        for (String id : Arrays.asList(null, "BlueTooth_Settings", PREFIX + "HandsFree", PREFIX + "Activation",
                PREFIX + "Internet", PREFIX + "Multilink", PREFIX + "PhoneName", PREFIX + "MyDevices2"))
            assert !app.open(id, null);
        open(app, "MyDevices");
        app.resume();
        assert fake.starts == 1 && fake.settings == 0;
        assert ui.title.equals("My devices") && ui.rows.equals(Arrays.asList("HBH", "Car", "Printer"));
        press(app, UP, DOWN, RSK);
        assert ui.rows.equals(Arrays.asList("Details", "New device", "Refresh"));
        press(app, SELECT);
        assert ui.body.contains("Headset: Connected") && ui.body.contains("A2DP: Connected");
        press(app, BACK, DOWN, LSK);
        assert ui.body.startsWith("Car") && ui.body.contains("Handsfree");
        Bundle saved = app.save();
        assert saved.fields.size() == 5 && saved.getInt("selected") == 1;
        assert saved.getString("entry").equals(PREFIX + "MyDevices") && saved.getString("page").equals("detail");
        assert !saved.fields.toString().contains("Car");
        app.restore(saved);
        app.resume();
        app.draw(null);
        assert ui.body.startsWith("Car");
        press(app, RSK, RSK, DOWN, SELECT);
        assert fake.settings == 1;
        app.key(SELECT, 0, 1);
        assert fake.settings == 1 && app.save().getString("page").equals("list");
        int before = fake.starts;
        Listener stale = fake.listener;
        press(app, MENU, DOWN, DOWN, LSK);
        assert fake.starts == before + 1;
        open(app, "Connected");
        stale.onState(State.DENIED, Collections.emptyList());
        app.draw(null);
        assert ui.title.equals("Connected devices") && ui.rows.equals(Arrays.asList("HBH", "Speaker", "Unknown"));
        open(app, "Handsfree");
        assert ui.title.equals("Handsfree") && ui.rows.equals(Arrays.asList("HBH", "Car", "Unknown"));
        fake.listener.onState(State.LIMITED, fake.devices);
        press(app, SELECT);
        assert ui.body.contains("incomplete");
        fake.listener.onState(State.DENIED, fake.devices);
        app.draw(null);
        assert ui.rows.isEmpty() && ui.body.contains("access") && app.save().getString("page").equals("list");
        open(app, "Visibility");
        assert ui.title.equals("Visibility") && ui.body.contains("unknown") && fake.settings == 1;
        press(app, SELECT);
        assert fake.settings == 2 && ui.body.contains("unavailable");
        press(app, BACK, END);
        assert ui.exits == 1;
        fake.devices = Collections.emptyList();
        for (String id : Arrays.asList("MyDevices", "Handsfree", "Connected")) {
            for (State state : State.values()) {
                fake.state = state;
                open(app, id);
                assert !ui.body.isEmpty();
                press(app, RSK, BACK);
            }
        }
        app.destroy();
        assert fake.starts == fake.stops && fake.settings == 2;
    }

    private static final class Result implements Listener {
        int count;
        State state;
        List<Device> rows;
        @Override public void onState(State state, List<Device> devices) {
            count++;
            this.state = state;
            rows = devices;
        }
    }

    private static void platform() {
        Activity activity = new Activity();
        BluetoothAdapter adapter = activity.manager.adapter;
        AndroidBluetoothBackend backend = new AndroidBluetoothBackend(activity);
        Result result = new Result();
        activity.grant = -1;
        backend.start(result);
        assert result.state == State.DENIED && activity.checked.equals("connect") && adapter.requests == 0;
        activity.grant = 0;
        adapter.on = false;
        backend.start(result);
        assert result.state == State.OFF && adapter.requests == 0;
        adapter.on = true;
        backend.startVisibility(result);
        assert backend.visibility() == Visibility.UNKNOWN && adapter.scans == 0;
        Build.VERSION.SDK_INT = 30;
        backend.startVisibility(result);
        assert backend.visibility() == Visibility.VISIBLE && activity.checked.equals("legacy") && adapter.requests == 0;
        Build.VERSION.SDK_INT = 35;
        BluetoothDevice car = new BluetoothDevice("Car"), headset = new BluetoothDevice("HBH"),
                speaker = new BluetoothDevice("Speaker"), duplicate = new BluetoothDevice("Speaker");
        car.type = new BluetoothClass();
        headset.services = new ParcelUuid[]{new ParcelUuid()};
        adapter.bonded.addAll(Arrays.asList(speaker, headset, car, duplicate));
        backend.start(result);
        assert adapter.requests == 2 && Handler.pending != null;
        adapter.callback.onServiceConnected(A2DP, () -> Arrays.asList(car, speaker));
        adapter.callback.onServiceConnected(HEADSET, () -> Collections.singletonList(car));
        assert result.state == State.ON && result.rows.size() == 4 && Handler.pending == null && adapter.closed == 2;
        assert result.rows.get(0).a2dpConnected && result.rows.get(0).headsetConnected;
        assert result.rows.get(1).handsfreeCapable && !result.rows.get(2).handsfreeCapable;
        backend.start(result);
        adapter.callback.onServiceConnected(HEADSET, Collections::emptyList);
        Handler.pending.run();
        assert result.state == State.LIMITED && result.rows.get(0).handsfreeCapable;
        int count = result.count;
        adapter.callback.onServiceConnected(A2DP, () -> {throw new AssertionError("late read");});
        assert result.count == count && adapter.closed == 4;
        backend.start(result);
        backend.stop();
        assert Handler.pending == null;
        adapter.callback.onServiceConnected(HEADSET, () -> {throw new AssertionError("cancelled read");});
        assert result.count == count && adapter.closed == 5;
        backend.start(result);
        adapter.callback.onServiceConnected(HEADSET, () -> {throw new SecurityException();});
        assert result.state == State.DENIED && result.rows.isEmpty() && adapter.closed == 6;
        backend.start(result);
        adapter.callback.onServiceDisconnected(HEADSET);
        activity.grant = -1;
        adapter.callback.onServiceConnected(A2DP, () -> Collections.singletonList(car));
        assert result.state == State.DENIED && result.rows.isEmpty() && adapter.closed == 7;
        activity.grant = 0;
        adapter.accepted = false;
        backend.start(result);
        assert result.state == State.LIMITED && result.rows.size() == 4 && Handler.pending == null;
        activity.manager.adapter = null;
        backend.start(result);
        assert result.state == State.UNAVAILABLE && activity.action == null;
        assert backend.openSettings() && "bt".equals(activity.action);
    }

    public static void main(String[] args) throws Exception {
        controller(new SonyUi(Paths.get(args[0])));
        platform();
        System.out.println("Bluetooth controller, original English labels and platform doubles PASS");
    }
}
