package dev.k770.nativeui.remote;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/** One foreground, user-confirmed attempt. The screen closes it on focus loss or timeout. */
final class AndroidRemoteLink implements RemoteLink {
    private final Context context;
    private Session session;

    AndroidRemoteLink(Context context) { this.context = context.getApplicationContext(); }

    @Override public void connect(String address, Listener listener) {
        close();
        if (Build.VERSION.SDK_INT < 28) {
            listener.failed("Bluetooth remote control requires Android 9 or later.");
            return;
        }
        session = new Session(context, listener);
        session.start(address);
    }

    @Override public boolean send(int id, byte[] report) {
        return session != null && session.send(id, report);
    }

    @Override public void close() {
        if (session != null) session.close();
        session = null;
    }

    // Only loaded on API 28+. Each request has its own proxy listener and HID callbacks.
    // Clearing listener invalidates even callbacks already queued on the main looper.
    @android.annotation.TargetApi(28)
    @android.annotation.SuppressLint("MissingPermission")
    private static final class Session extends BluetoothHidDevice.Callback
            implements BluetoothProfile.ServiceListener {
        private static final String UNAVAILABLE = "Bluetooth remote control unavailable.";
        private static final String BUSY = "Bluetooth remote control already in use.";
        private static final String LOST = "Computer disconnected.";
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Context context;
        private Listener listener;
        private BluetoothAdapter adapter;
        private BluetoothDevice host;
        private BluetoothHidDevice hid;
        private boolean registrationRequested, connectionRequested, connected;

        Session(Context context, Listener listener) {
            this.context = context;
            this.listener = listener;
        }

        private boolean permitted() {
            String permission = Build.VERSION.SDK_INT >= 31
                    ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH;
            return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }

        void start(String address) {
            try {
                BluetoothManager manager = context.getSystemService(BluetoothManager.class);
                adapter = manager == null ? null : manager.getAdapter();
                if (adapter != null && permitted() && adapter.isEnabled()) {
                    for (BluetoothDevice device : adapter.getBondedDevices()) {
                        if (device.getAddress().equals(address)) {
                            host = device;
                            break;
                        }
                    }
                    if (host != null && host.getBondState() == BluetoothDevice.BOND_BONDED
                            && adapter.getProfileProxy(context, this, BluetoothProfile.HID_DEVICE)) return;
                }
            } catch (RuntimeException unavailable) {
                // Includes permission revocation and an unavailable Bluetooth service.
            }
            fail(UNAVAILABLE);
        }

        private boolean authorized() {
            return permitted() && adapter.isEnabled() && host.getBondState() == BluetoothDevice.BOND_BONDED;
        }

        @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
            main.post(() -> attach(profile, proxy));
        }

        @Override public void onServiceDisconnected(int profile) {
            if (profile == BluetoothProfile.HID_DEVICE) main.post(() -> fail(UNAVAILABLE));
        }

        private boolean busy() {
            return hid.getConnectionState(host) != BluetoothProfile.STATE_DISCONNECTED
                    || !hid.getDevicesMatchingConnectionStates(new int[] {
                            BluetoothProfile.STATE_CONNECTING, BluetoothProfile.STATE_CONNECTED,
                            BluetoothProfile.STATE_DISCONNECTING }).isEmpty();
        }

        private void attach(int profile, BluetoothProfile proxy) {
            if (profile != BluetoothProfile.HID_DEVICE) return;
            if (proxy == null) {
                fail(UNAVAILABLE);
                return;
            }
            if (proxy == hid) return;
            if (listener == null || hid != null || !(proxy instanceof BluetoothHidDevice)) {
                release(proxy);
                if (hid == null) fail(UNAVAILABLE);
                return;
            }
            hid = (BluetoothHidDevice) proxy;
            String reason = UNAVAILABLE;
            try {
                if (authorized()) {
                    if (busy()) reason = BUSY;
                    else {
                        BluetoothHidDeviceAppSdpSettings settings = new BluetoothHidDeviceAppSdpSettings(
                                "K770 Remote", "Keyboard and mouse", "K770",
                                BluetoothHidDevice.SUBCLASS1_COMBO, RemoteReports.descriptor());
                        registrationRequested = hid.registerApp(settings, null, null, main::post, this);
                        if (registrationRequested) return;
                    }
                }
            } catch (RuntimeException unavailable) {
                // A failed request does not give us ownership of another app's registration.
            }
            fail(reason);
        }

        @Override public void onAppStatusChanged(BluetoothDevice plugged, boolean registered) {
            if (listener == null) return;
            if (!registered) {
                registrationRequested = connectionRequested = false;
                fail(UNAVAILABLE);
                return;
            }
            if (plugged != null && !host.equals(plugged)) {
                fail(BUSY);
                return;
            }
            if (connectionRequested) return;
            String reason = UNAVAILABLE;
            try {
                if (authorized()) {
                    if (busy()) reason = BUSY;
                    else {
                        connectionRequested = hid.connect(host);
                        if (connectionRequested) return;
                    }
                }
            } catch (RuntimeException unavailable) {
                // No retry. Only a new user confirmation can start another connection.
            }
            fail(reason);
        }

        @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (listener == null) return;
            if (!host.equals(device) || !connectionRequested) {
                if (state == BluetoothProfile.STATE_CONNECTING || state == BluetoothProfile.STATE_CONNECTED)
                    fail(BUSY);
                return;
            }
            if (state == BluetoothProfile.STATE_DISCONNECTED || state == BluetoothProfile.STATE_DISCONNECTING
                    || (connected && state == BluetoothProfile.STATE_CONNECTING)) {
                // A new connection after link loss needs a fresh foreground confirmation.
                connectionRequested = false;
                fail(LOST);
            } else if (state == BluetoothProfile.STATE_CONNECTED && !connected && ready()) {
                connected = true;
                listener.connected();
            }
        }

        @Override public void onVirtualCableUnplug(BluetoothDevice device) {
            if (listener != null && host.equals(device)) {
                connectionRequested = false;
                fail(LOST);
            }
        }

        private boolean ready() {
            try {
                if (authorized() && hid.getConnectionState(host) == BluetoothProfile.STATE_CONNECTED)
                    return true;
            } catch (RuntimeException unavailable) {
                // Recheck the live bond, permission and connection before every report.
            }
            fail(LOST);
            return false;
        }

        private static int size(int id) {
            return id == RemoteReports.KEYBOARD ? 8 : id == RemoteReports.MOUSE ? 3 : 0;
        }

        boolean send(int id, byte[] report) {
            int length = size(id);
            if (!connected || report == null || length == 0 || report.length != length || !ready())
                return false;
            try {
                if (hid.sendReport(host, id, report)) return true;
            } catch (RuntimeException unavailable) {
                // Treat a rejected report as loss of the link, never replay it.
            }
            fail(LOST);
            return false;
        }

        @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
            if (!connected || !host.equals(device) || !ready()) return;
            int length = size(id);
            if (type != BluetoothHidDevice.REPORT_TYPE_INPUT)
                reject(BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
            else if (length == 0) reject(BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
            else if (bufferSize != 0 && bufferSize < length)
                reject(BluetoothHidDevice.ERROR_RSP_INVALID_PARAM);
            else {
                try {
                    if (hid.replyReport(host, type, id, new byte[length])) return;
                } catch (RuntimeException unavailable) { /* Link lost. */ }
                fail(LOST);
            }
        }

        @Override public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
            if (connected && host.equals(device) && ready())
                reject(BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
        }

        private void reject(byte error) {
            try {
                if (hid.reportError(host, error)) return;
            } catch (RuntimeException unavailable) { /* Link lost. */ }
            fail(LOST);
        }

        @Override public void onSetProtocol(BluetoothDevice device, byte protocol) {
            if (listener != null && host.equals(device) && protocol != BluetoothHidDevice.PROTOCOL_REPORT_MODE)
                fail("Computer requires an unsupported Bluetooth protocol.");
        }

        private void fail(String reason) {
            Listener target = listener;
            close();
            if (target != null) target.failed(reason);
        }

        private void release(BluetoothProfile proxy) {
            try { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy); }
            catch (RuntimeException detached) { /* Service already gone. */ }
        }

        void close() {
            if (listener == null) return;
            listener = null;
            connected = false;
            if (hid == null) return;
            if (connectionRequested) {
                try { hid.disconnect(host); }
                catch (RuntimeException detached) { /* Still unregister and release the proxy. */ }
            }
            if (registrationRequested) {
                try { hid.unregisterApp(); }
                catch (RuntimeException detached) { /* Still release the proxy. */ }
            }
            release(hid);
        }
    }
}
