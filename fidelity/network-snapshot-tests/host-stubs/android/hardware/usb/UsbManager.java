package android.hardware.usb;

import java.util.HashMap;

public final class UsbManager {
    public final HashMap<String, UsbDevice> devices = new HashMap<>();
    public boolean denied;
    public HashMap<String, UsbDevice> getDeviceList() {
        if (denied) throw new SecurityException("private USB error");
        return devices;
    }
}
