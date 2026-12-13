package dev.k770.nativeui.remote;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import java.util.Arrays;

import static android.bluetooth.BluetoothProfile.*;

/** Offline fixture. drain() advances posted service callbacks and the HID executor. */
public final class RemoteLinkHostTest implements RemoteLink.Listener {
    private final Context context = new Context();
    private final BluetoothAdapter adapter = context.manager.adapter;
    private final BluetoothDevice host = new BluetoothDevice("chosen");
    private final BluetoothDevice other = new BluetoothDevice("other");
    private final BluetoothHidDevice hid = new BluetoothHidDevice();
    private final RemoteLink link = new AndroidRemoteLink(context);
    private int connected, failures;

    private RemoteLinkHostTest() {
        adapter.bonds.add(host);
        adapter.bonds.add(other);
        hid.expected = host;
    }

    @Override public void connected() { connected++; }
    @Override public void failed(String reason) { assert !reason.isEmpty(); failures++; }

    private void start() { link.connect("chosen", this); }

    private void attach() {
        start();
        adapter.service.onServiceConnected(HID_DEVICE, hid);
        assert hid.registrations == 0;
        Handler.drain();
    }

    private void register() {
        attach();
        assert hid.registrations == 1 && Arrays.equals(hid.descriptor, RemoteReports.descriptor());
        hid.executor.execute(() -> hid.callback.onAppStatusChanged(null, true));
        assert hid.connects == 0;
        Handler.drain();
    }

    private void state(BluetoothDevice device, int state) {
        if (device == host) hid.state = state;
        hid.executor.execute(() -> hid.callback.onConnectionStateChanged(device, state));
        Handler.drain();
    }

    private void open() {
        register();
        assert hid.connects == 1 && connected == 0;
        state(host, STATE_CONNECTING);
        assert !link.send(1, new byte[8]);
        state(host, STATE_CONNECTED);
        assert connected == 1 && failures == 0 && hid.sends == 0;
    }

    private void stopped(int disconnects, int unregisters) {
        link.close();
        link.close();
        assert hid.disconnects == disconnects && hid.unregisters == unregisters && hid.closed == 1;
        assert !link.send(1, new byte[8]);
    }

    private void reports() {
        assert !link.send(1, new byte[8]);
        open();
        hid.callback.onAppStatusChanged(host, true);
        state(host, STATE_CONNECTED);
        assert hid.connects == 1 && connected == 1;
        assert !link.send(1, null) && !link.send(1, new byte[3]) && !link.send(2, new byte[8]);
        assert !link.send(3, new byte[0]) && hid.sends == 0;
        assert RemoteReports.tap(link, RemoteProfile.DESKTOP, '2');
        assert hid.sends == 2 && hid.lastId == 1 && Arrays.equals(hid.last, new byte[8]);
        assert RemoteReports.pointer(link, 0, 4, -5);
        assert hid.sends == 3 && hid.lastId == 2 && Arrays.equals(hid.last, new byte[]{0, 4, -5});
        BluetoothHidDevice.Callback callback = hid.callback;
        callback.onGetReport(other, (byte)1, (byte)1, 0);
        callback.onSetReport(other, (byte)2, (byte)1, new byte[8]);
        assert hid.replies == 0 && hid.errors == 0;
        callback.onGetReport(host, (byte)1, (byte)1, 0);
        assert hid.replies == 1 && hid.lastId == 1 && Arrays.equals(hid.last, new byte[8]);
        callback.onGetReport(host, (byte)1, (byte)2, 3);
        assert hid.replies == 2 && hid.lastId == 2 && Arrays.equals(hid.last, new byte[3]);
        callback.onGetReport(host, (byte)1, (byte)3, 0);
        assert hid.error == BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID;
        callback.onGetReport(host, (byte)1, (byte)1, 2);
        assert hid.error == BluetoothHidDevice.ERROR_RSP_INVALID_PARAM;
        callback.onGetReport(host, (byte)2, (byte)1, 0);
        callback.onSetReport(host, (byte)2, (byte)1, new byte[8]);
        assert hid.errors == 4 && hid.replies == 2 && hid.sends == 3;
        stopped(1, 1);
        callback.onGetReport(host, (byte)1, (byte)2, 0);
        callback.onAppStatusChanged(null, true);
        state(host, STATE_CONNECTED);
        assert hid.replies == 2 && hid.connects == 1 && connected == 1 && failures == 0;
    }

    private static void prerequisites() {
        Build.VERSION.SDK_INT = 27;
        RemoteLinkHostTest f = new RemoteLinkHostTest();
        f.start();
        assert f.failures == 1 && f.adapter.requests == 0;
        Build.VERSION.SDK_INT = 28;
        f.context.allowed = false;
        f.start();
        assert "legacy".equals(f.context.checked);
        Build.VERSION.SDK_INT = 35;
        f.start();
        assert "connect".equals(f.context.checked);
        f.context.allowed = true;
        f.link.connect("unknown", f);
        f.adapter.enabled = false;
        f.start();
        f.adapter.enabled = true;
        f.host.bonded = false;
        f.start();
        assert f.failures == 6 && f.adapter.requests == 0;
        f.host.bonded = true;
        f.adapter.accept = false;
        f.start();
        assert f.failures == 7 && f.adapter.requests == 1;
    }

    private static void ownership() {
        RemoteLinkHostTest f = new RemoteLinkHostTest();
        f.hid.busy.add(f.other);
        f.attach();
        assert f.failures == 1 && f.hid.registrations == 0;
        f.stopped(0, 0);

        f = new RemoteLinkHostTest();
        f.hid.state = STATE_CONNECTED;
        f.attach();
        assert f.failures == 1 && f.hid.registrations == 0;
        f.stopped(0, 0);

        f = new RemoteLinkHostTest();
        f.attach();
        f.hid.busy.add(f.other);
        f.hid.callback.onAppStatusChanged(null, true);
        assert f.failures == 1 && f.hid.connects == 0;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.attach();
        f.context.allowed = false;
        f.hid.callback.onAppStatusChanged(null, true);
        assert f.failures == 1 && f.hid.connects == 0;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.hid.register = false;
        f.attach();
        assert f.failures == 1;
        f.stopped(0, 0);

        f = new RemoteLinkHostTest();
        f.attach();
        f.hid.callback.onAppStatusChanged(f.other, true);
        assert f.failures == 1 && f.hid.connects == 0;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.attach();
        f.state(f.host, STATE_CONNECTED);
        assert f.failures == 1 && f.connected == 0;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.hid.connect = false;
        f.register();
        assert f.failures == 1;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.register();
        f.state(f.other, STATE_CONNECTED);
        assert f.failures == 1 && f.connected == 0;
        f.stopped(1, 1);
    }

    private static void cancellation() {
        RemoteLinkHostTest f = new RemoteLinkHostTest();
        f.start();
        BluetoothProfile.ServiceListener old = f.adapter.service;
        f.open();
        BluetoothHidDevice late = new BluetoothHidDevice();
        old.onServiceConnected(HID_DEVICE, late);
        old.onServiceDisconnected(HID_DEVICE);
        Handler.drain();
        assert late.closed == 1 && late.registrations == 0 && f.failures == 0;
        assert f.link.send(2, new byte[3]);
        f.stopped(1, 1);

        RemoteLinkHostTest queued = new RemoteLinkHostTest();
        queued.attach();
        queued.hid.executor.execute(() -> queued.hid.callback.onAppStatusChanged(null, true));
        queued.stopped(0, 1);
        Handler.drain();
        assert queued.hid.connects == 0 && queued.failures == 0;

        f = new RemoteLinkHostTest();
        f.register();
        f.stopped(1, 1);
        f.state(f.host, STATE_CONNECTED);
        assert f.connected == 0 && f.failures == 0;
    }

    private static void losses() {
        RemoteLinkHostTest f = new RemoteLinkHostTest();
        f.open();
        f.state(f.host, STATE_DISCONNECTED);
        f.state(f.host, STATE_CONNECTED);
        assert f.failures == 1 && f.connected == 1 && f.hid.connects == 1;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.state(f.host, STATE_CONNECTING);
        f.state(f.host, STATE_CONNECTED);
        assert f.failures == 1 && f.connected == 1 && f.hid.connects == 1;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.hid.callback.onSetProtocol(f.host, (byte)0);
        assert f.failures == 1;
        f.stopped(1, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.hid.callback.onAppStatusChanged(null, false);
        assert f.failures == 1;
        f.stopped(0, 0);

        f = new RemoteLinkHostTest();
        f.open();
        f.hid.callback.onVirtualCableUnplug(f.host);
        assert f.failures == 1;
        f.stopped(0, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.adapter.service.onServiceDisconnected(HID_DEVICE);
        assert f.failures == 0;
        Handler.drain();
        assert f.failures == 1;
        f.stopped(1, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.context.allowed = false;
        f.hid.throwOnClose = true;
        assert !f.link.send(1, new byte[8]) && f.hid.sends == 0 && f.failures == 1;
        f.stopped(1, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.host.bonded = false;
        assert !f.link.send(2, new byte[3]) && f.hid.sends == 0 && f.failures == 1;
        f.stopped(1, 1);

        f = new RemoteLinkHostTest();
        f.open();
        f.hid.send = false;
        assert !f.link.send(1, new byte[8]) && f.failures == 1 && f.hid.sends == 1;
        f.stopped(1, 1);
    }

    /** Parse the fixed HID short items as a host would, checking report IDs and bit widths. */
    private static void descriptor() {
        byte[] bytes = RemoteReports.descriptor();
        int id = 0, size = 0, count = 0, depth = 0;
        int[] bits = new int[3];
        int[] inputs = new int[3];
        int[] flags = {2, 1, 0, 2, 1, 6};
        int field = 0;
        for (int i = 0; i < bytes.length;) {
            int prefix = bytes[i++] & 255;
            assert prefix != 254;
            int width = prefix & 3;
            assert width <= 1;
            int value = width == 0 ? 0 : bytes[i++] & 255;
            switch (prefix & 252) {
                case 0xa0: depth++; break;
                case 0xc0: assert --depth >= 0; break;
                case 0x84: id = value; assert id == 1 || id == 2; break;
                case 0x74: size = value; break;
                case 0x94: count = value; break;
                case 0x80:
                    assert depth > 0 && id != 0 && size != 0 && count != 0;
                    assert value == flags[field++];
                    bits[id] += size * count;
                    inputs[id]++;
                    break;
                case 0x90: case 0xb0: throw new AssertionError("Unexpected output or feature");
                default: break;
            }
        }
        assert field == 6 && depth == 0 && inputs[1] == 3 && inputs[2] == 3;
        assert bits[1] == 64 && bits[2] == 24;
    }

    public static void main(String[] args) {
        descriptor();
        prerequisites();
        ownership();
        cancellation();
        losses();
        new RemoteLinkHostTest().reports();
        System.out.println("Remote link host lifecycle PASS");
    }
}
