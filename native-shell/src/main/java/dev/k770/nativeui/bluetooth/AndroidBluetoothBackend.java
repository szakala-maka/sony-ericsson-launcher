package dev.k770.nativeui.bluetooth;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Reads cached bonds and two public classic audio profiles. No discovery, SDP or radio writes. */
final class AndroidBluetoothBackend implements BluetoothBackend {
    private final Activity activity;
    private Read read;
    private Visibility visibility = Visibility.UNKNOWN;

    AndroidBluetoothBackend(Activity activity) { this.activity = activity; }

    @Override public boolean openSettings() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    @Override public Visibility visibility() { return visibility; }
    @Override public void startVisibility(Listener listener) { start(listener, true); }
    @Override public void start(Listener listener) { start(listener, false); }

    // Only called on Android 8-11, where the normal BLUETOOTH permission covers this read.
    @android.annotation.SuppressLint("MissingPermission")
    private static int legacyMode(BluetoothAdapter adapter) {
        return adapter.getScanMode();
    }

    private void start(Listener listener, boolean visibilityOnly) {
        stop();
        visibility = Visibility.UNKNOWN;
        Context context = activity.getApplicationContext();
        State state;
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) state = State.UNAVAILABLE;
            else if (!permitted(context)) state = State.DENIED;
            else if (!adapter.isEnabled()) state = State.OFF;
            else if (visibilityOnly) {
                // S+ needs BLUETOOTH_SCAN for getScanMode. The shell only requests CONNECT.
                if (Build.VERSION.SDK_INT < 31) {
                    int mode = legacyMode(adapter);
                    if (mode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE)
                        visibility = Visibility.VISIBLE;
                    else if (mode == BluetoothAdapter.SCAN_MODE_CONNECTABLE || mode == BluetoothAdapter.SCAN_MODE_NONE)
                        visibility = Visibility.HIDDEN;
                }
                state = State.ON;
            } else {
                read = new Read(context, adapter, listener);
                read.begin();
                return;
            }
        } catch (SecurityException denied) {
            stop();
            state = State.DENIED;
        } catch (RuntimeException unavailable) {
            stop();
            state = State.UNAVAILABLE;
        }
        listener.onState(state, Collections.emptyList());
    }

    private static boolean permitted(Context context) {
        String permission = Build.VERSION.SDK_INT >= 31
                ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH;
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void stop() {
        if (read != null) read.cancel();
        read = null;
    }

    // Android may deliver a proxy after stop or timeout. This listener holds only application
    // context once cancelled, and closes even a late proxy without touching the old screen.
    private static final class Read implements BluetoothProfile.ServiceListener, Runnable {
        private static final long TIMEOUT_MS = 3000;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Context context;
        private final BluetoothAdapter adapter;
        private final Set<BluetoothDevice> headset = new HashSet<>(), stereo = new HashSet<>();
        private Listener listener;
        private boolean waitingHeadset = true, waitingStereo = true, limited;

        Read(Context context, BluetoothAdapter adapter, Listener listener) {
            this.context = context;
            this.adapter = adapter;
            this.listener = listener;
        }

        void begin() {
            main.postDelayed(this, TIMEOUT_MS);
            request(BluetoothProfile.HEADSET);
            if (listener != null) request(BluetoothProfile.A2DP);
        }

        private void request(int profile) {
            boolean accepted;
            try {
                accepted = adapter.getProfileProxy(context, this, profile);
            } catch (SecurityException denied) {
                finish(State.DENIED, Collections.emptyList());
                return;
            } catch (RuntimeException unsupported) {
                accepted = false;
            }
            if (!accepted) onServiceDisconnected(profile);
        }

        private boolean pending(int profile) {
            return listener != null && ((profile == BluetoothProfile.HEADSET && waitingHeadset)
                    || (profile == BluetoothProfile.A2DP && waitingStereo));
        }

        @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
            try {
                if (!pending(profile)) return;
                List<BluetoothDevice> connected = proxy.getConnectedDevices();
                (profile == BluetoothProfile.HEADSET ? headset : stereo).addAll(connected);
            } catch (SecurityException denied) {
                finish(State.DENIED, Collections.emptyList());
                return;
            } catch (RuntimeException unavailable) {
                limited = true;
            } finally {
                try { adapter.closeProfileProxy(profile, proxy); }
                catch (RuntimeException disconnected) { /* Already detached or permission revoked. */ }
            }
            complete(profile);
        }

        @Override public void onServiceDisconnected(int profile) {
            if (!pending(profile)) return;
            limited = true;
            complete(profile);
        }

        private void complete(int profile) {
            if (profile == BluetoothProfile.HEADSET) waitingHeadset = false;
            else waitingStereo = false;
            if (!waitingHeadset && !waitingStereo) run();
        }

        @Override public void run() {
            if (listener == null) return;
            State state;
            List<Device> rows = new ArrayList<>();
            try {
                if (!permitted(context)) state = State.DENIED;
                else if (!adapter.isEnabled()) state = State.OFF;
                else {
                    Set<BluetoothDevice> bonds = adapter.getBondedDevices();
                    Set<BluetoothDevice> all = new HashSet<>(bonds);
                    all.addAll(headset);
                    all.addAll(stereo);
                    for (BluetoothDevice device : all) {
                        rows.add(new Device(device.getName(), bonds.contains(device), handsfree(device),
                                headset.contains(device), stereo.contains(device)));
                    }
                    rows.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
                    state = limited || waitingHeadset || waitingStereo ? State.LIMITED : State.ON;
                }
            } catch (SecurityException denied) {
                state = State.DENIED;
                rows.clear();
            } catch (RuntimeException unavailable) {
                state = State.UNAVAILABLE;
                rows.clear();
            }
            finish(state, rows);
        }

        private void finish(State state, List<Device> devices) {
            Listener target = listener;
            cancel();
            if (target != null) target.onState(state, devices);
        }

        void cancel() {
            main.removeCallbacks(this);
            listener = null;
            headset.clear();
            stereo.clear();
        }
    }

    // Remote headset / hands-free roles only. Audio gateways and A2DP sinks alone don't qualify.
    private static final UUID HSP = UUID.fromString("00001108-0000-1000-8000-00805f9b34fb");
    private static final UUID HFP = UUID.fromString("0000111e-0000-1000-8000-00805f9b34fb");
    private static final UUID HSP_HS = UUID.fromString("00001131-0000-1000-8000-00805f9b34fb");

    private static boolean handsfree(BluetoothDevice device) throws SecurityException {
        BluetoothClass type = device.getBluetoothClass();
        if (type != null) {
            switch (type.getDeviceClass()) {
                case BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE:
                case BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET:
                case BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO:
                    return true;
            }
        }
        ParcelUuid[] cached = device.getUuids();
        if (cached != null) for (ParcelUuid service : cached) {
            UUID uuid = service.getUuid();
            if (HSP.equals(uuid) || HFP.equals(uuid) || HSP_HS.equals(uuid)) return true;
        }
        return false;
    }
}
