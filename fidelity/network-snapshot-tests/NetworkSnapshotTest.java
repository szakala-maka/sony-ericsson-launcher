package dev.k770.nativeui.connections;

import android.content.Context;
import android.net.NetworkCapabilities;
import android.os.Build;

public final class NetworkSnapshotTest {
    private static void equal(String actual, String expected) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void line(String text, String expected) {
        if (!("\n" + text + "\n").contains("\n" + expected + "\n")) {
            throw new AssertionError("Missing " + expected + " in " + text);
        }
    }

    private static void connected() {
        Context c = new Context();
        NetworkCapabilities caps = c.network.caps;
        caps.transports.add(1); // Wi-Fi
        caps.flags.add(11); // NOT_METERED
        caps.flags.add(12); // INTERNET
        caps.flags.add(16); // VALIDATED
        c.usb.devices.put("private device name", null);
        NetworkSnapshot s = NetworkSnapshot.read(c);
        if (c.network.reads != 1) throw new AssertionError("Expected one default network sample");
        equal(s.mobile, "Operator: Test Mobile\nCountry: RO\nSIM: Ready\nService: In service"
                + "\nRoaming: Yes\nRadio: LTE\nDefault: Wi-Fi");
        equal(s.data, "Default: Wi-Fi\nMetered: No\nValidated: Yes\nMobile roaming: Yes\nMobile data: Connected");
        equal(s.usb, "USB charging: Yes\nHost devices: 1");
        equal(s.wifi, "Default: Wi-Fi\nWi-Fi transport: Yes\nDefault internet: Validated");

        caps.transports.add(4); // VPN sharing Wi-Fi
        caps.flags.remove(16);
        caps.flags.remove(11);
        s = NetworkSnapshot.read(c);
        equal(s.wifi, "Default: VPN\nWi-Fi transport: Yes\nDefault internet: Unvalidated");
        line(s.data, "Validated: No");
        line(s.data, "Metered: Yes");

        caps.transports.clear();
        caps.transports.add(0); // cellular
        caps.flags.clear();
        caps.flags.add(25); // TEMPORARILY_NOT_METERED
        c.phone.type = 20;
        s = NetworkSnapshot.read(c);
        equal(s.wifi, "Default: Mobile\nWi-Fi transport: No\nDefault internet: Not advertised");
        line(s.mobile, "Radio: 5G NR");
        line(s.data, "Metered: No");
    }

    private static void unavailable() {
        Context c = new Context();
        c.network.active = null;
        NetworkSnapshot s = NetworkSnapshot.read(c);
        line(s.data, "Default: None");
        line(s.data, "Metered: Unknown");
        line(s.data, "Validated: Unknown");
        line(s.wifi, "Default internet: Unknown");

        c = new Context();
        c.network.caps = null; // network vanished between calls
        line(NetworkSnapshot.read(c).wifi, "Default: Unknown");
        c = new Context();
        c.network.denied = true;
        c.phonePermission = false;
        s = NetworkSnapshot.read(c);
        line(s.data, "Default: Unknown");
        line(s.mobile, "SIM: Ready");
        line(s.mobile, "Service: Unknown");
        line(s.mobile, "Radio: Unknown");
        if (c.phone.protectedReads != 0) throw new AssertionError("Read despite missing permission");

        c.denied = true;
        s = NetworkSnapshot.read(c);
        for (String view : new String[]{s.mobile, s.data, s.usb, s.wifi}) {
            for (String row : view.split("\n")) {
                if (!row.endsWith(": Unknown")) throw new AssertionError(row);
            }
        }
        c.denied = false;
        c.phone = null;
        c.usb = null;
        c.network = null;
        c.battery = null;
        NetworkSnapshot absent = NetworkSnapshot.read(c);
        equal(absent.mobile, s.mobile);
        equal(absent.usb, s.usb);
        equal(absent.data, s.data);
        equal(absent.wifi, s.wifi);
    }

    private static void telephony() {
        Context c = new Context();
        c.phone.serviceDenied = true;
        c.phone.unsupported = true;
        NetworkSnapshot s = NetworkSnapshot.read(c);
        line(s.mobile, "Service: Unknown");
        line(s.mobile, "Radio: LTE");
        line(s.data, "Mobile data: Unknown");
        c.phone.serviceDenied = false;
        c.phone.radioDenied = true;
        c.phone.sim = 1;
        c.phone.service.state = 1;
        c.phone.name = "";
        c.phone.country = "invalid";
        s = NetworkSnapshot.read(c);
        line(s.mobile, "SIM: Absent");
        line(s.mobile, "Country: Unknown");
        line(s.mobile, "Operator: Unknown");
        line(s.mobile, "Service: No service");
        line(s.mobile, "Radio: Unknown");
        line(s.data, "Mobile roaming: Unknown");

        Build.VERSION.SDK_INT = 26;
        c = new Context();
        c.phone.roaming = false;
        c.phone.data = 3;
        c.network.caps.flags.add(25);
        s = NetworkSnapshot.read(c);
        line(s.mobile, "Service: In service");
        line(s.data, "Mobile data: Suspended");
        line(s.data, "Mobile roaming: No");
        line(s.data, "Metered: Yes");
        Build.VERSION.SDK_INT = 35;
    }

    private static void operator() {
        Context c = new Context();
        c.phone.name = "  Long\n\u202eCarrier\tName Extra Long   ";
        NetworkSnapshot s = NetworkSnapshot.read(c);
        line(s.mobile, "Operator: Long Carrier Name...");
        if (s.mobile.split("\n").length != 7) throw new AssertionError(s.mobile);
        for (String name : new String[]{null, "123456", "A +123 456 789", "AA:BB:CC:DD:EE:FF",
                "192.0.2.1", "demo@example.org", new String(new char[129]).replace('\0', 'a')}) {
            c.phone.name = name;
            line(NetworkSnapshot.read(c).mobile, "Operator: Unknown");
        }
    }

    private static void charging() {
        Context c = new Context();
        c.battery.status = 4;
        equal(NetworkSnapshot.read(c).usb, "USB charging: No\nHost devices: 0");
        c.battery.status = 5;
        line(NetworkSnapshot.read(c).usb, "USB charging: Full");
        c.battery.status = 1;
        line(NetworkSnapshot.read(c).usb, "USB charging: Unknown");
        c.battery.status = 2;
        c.battery.plugged = 1; // AC
        c.usb.denied = true;
        equal(NetworkSnapshot.read(c).usb, "USB charging: No\nHost devices: Unknown");
        c.battery.plugged = -1;
        line(NetworkSnapshot.read(c).usb, "USB charging: Unknown");
    }

    public static void main(String[] args) {
        connected();
        unavailable();
        telephony();
        operator();
        charging();
        System.out.println("PASS network, telephony, permission, operator privacy and USB checks");
    }
}
