package android.content;

import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.telephony.TelephonyManager;

public final class Context {
    public ConnectivityManager network = new ConnectivityManager();
    public TelephonyManager phone = new TelephonyManager();
    public UsbManager usb = new UsbManager();
    public Intent battery = new Intent();
    public boolean denied, phonePermission = true;

    public <T> T getSystemService(Class<T> type) {
        if (denied) throw new SecurityException("private error");
        if (type == ConnectivityManager.class) return type.cast(network);
        if (type == TelephonyManager.class) return type.cast(phone);
        if (type == UsbManager.class) return type.cast(usb);
        throw new AssertionError(type);
    }

    public int checkSelfPermission(String name) {
        if (!"android.permission.READ_PHONE_STATE".equals(name)) throw new AssertionError(name);
        return phonePermission ? 0 : -1;
    }

    public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter) {
        if (receiver != null) throw new AssertionError("Unexpected receiver registration");
        if (denied) throw new SecurityException("private error");
        return battery;
    }
}
