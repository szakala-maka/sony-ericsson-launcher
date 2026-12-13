package dev.k770.nativeui.connections;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.telephony.ServiceState;
import android.telephony.TelephonyManager;

import java.util.Locale;
import java.util.function.Supplier;

/** One worker-thread sample. Retain only the text shown by the four information views. */
final class NetworkSnapshot {
    private static final String UNKNOWN = "Unknown";
    final String mobile, data, usb, wifi;

    NetworkSnapshot(String mobile, String data, String usb, String wifi) {
        this.mobile = mobile;
        this.data = data;
        this.usb = usb;
        this.wifi = wifi;
    }

    static NetworkSnapshot read(Context context) {
        ConnectivityManager manager = sample(() -> context.getSystemService(ConnectivityManager.class));
        String transport = UNKNOWN;
        NetworkCapabilities caps = null;
        if (manager != null) {
            try {
                Network active = manager.getActiveNetwork();
                if (active == null) transport = "None";
                else {
                    caps = manager.getNetworkCapabilities(active);
                    if (caps != null) transport = transport(caps);
                }
            } catch (RuntimeException unavailable) { /* Access denied or network changed. */ }
        }
        String metered = UNKNOWN, validated = UNKNOWN, internet = UNKNOWN, wifi = UNKNOWN;
        if (caps != null) {
            boolean free = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    || (Build.VERSION.SDK_INT >= 30 && caps.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED));
            boolean valid = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            metered = yesNo(!free);
            validated = yesNo(valid);
            internet = valid ? "Validated" : caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    ? "Unvalidated" : "Not advertised";
            wifi = yesNo(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
        }

        TelephonyManager phone = sample(() -> context.getSystemService(TelephonyManager.class));
        String operator = UNKNOWN, country = UNKNOWN, sim = UNKNOWN, service = UNKNOWN;
        String roaming = UNKNOWN, radio = UNKNOWN, dataState = UNKNOWN;
        if (phone != null) {
            operator = operator(sample(phone::getNetworkOperatorName));
            String iso = sample(phone::getNetworkCountryIso);
            if (iso != null && iso.matches("[a-zA-Z]{2}")) country = iso.toUpperCase(Locale.ROOT);
            sim = value(() -> sim(phone.getSimState()));
            dataState = value(() -> dataState(phone.getDataState()));
            Integer state = null;
            if (Boolean.TRUE.equals(sample(() -> context.checkSelfPermission(
                    Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED))) {
                ServiceState info = status(phone);
                if (info != null) state = sample(info::getState);
                if (state != null) service = service(state);
                radio = value(() -> radio(phone.getDataNetworkType()));
            }
            // A false roaming flag alone does not establish that the phone has service.
            if (state != null ? state == ServiceState.STATE_IN_SERVICE : !UNKNOWN.equals(operator)) {
                roaming = value(() -> yesNo(phone.isNetworkRoaming()));
            }
        }

        UsbManager usb = sample(() -> context.getSystemService(UsbManager.class));
        String devices = usb == null ? UNKNOWN : value(() -> Integer.toString(usb.getDeviceList().size()));
        String connection = "Default: " + transport;
        return new NetworkSnapshot(
                "Operator: " + operator + "\nCountry: " + country + "\nSIM: " + sim
                        + "\nService: " + service + "\nRoaming: " + roaming
                        + "\nRadio: " + radio + "\n" + connection,
                connection + "\nMetered: " + metered + "\nValidated: " + validated
                        + "\nMobile roaming: " + roaming + "\nMobile data: " + dataState,
                "USB charging: " + value(() -> usbCharging(context)) + "\nHost devices: " + devices,
                connection + "\nWi-Fi transport: " + wifi + "\nDefault internet: " + internet);
    }

    // Caller checks READ_PHONE_STATE. Ask for no location on API 33+ and read only
    // service availability. On devices requiring location too, sample returns unknown.
    @android.annotation.SuppressLint("MissingPermission")
    private static ServiceState status(TelephonyManager phone) {
        return sample(() -> Build.VERSION.SDK_INT >= 33
                ? phone.getServiceState(TelephonyManager.INCLUDE_LOCATION_DATA_NONE)
                : phone.getServiceState());
    }

    // Keep permission revocation and unsupported telephony features local to each read.
    private static <T> T sample(Supplier<T> read) {
        try { return read.get(); }
        catch (RuntimeException unavailable) { return null; }
    }

    private static String value(Supplier<String> read) {
        String result = sample(read);
        return result == null ? UNKNOWN : result;
    }

    private static String yesNo(boolean flag) { return flag ? "Yes" : "No"; }

    private static String usbCharging(Context context) {
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) return UNKNOWN;
        int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        if (plugged < 0) return UNKNOWN;
        if ((plugged & BatteryManager.BATTERY_PLUGGED_USB) == 0) return "No";
        switch (battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "Yes";
            case BatteryManager.BATTERY_STATUS_FULL: return "Full";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "No";
            default: return UNKNOWN;
        }
    }

    private static String transport(NetworkCapabilities caps) {
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) return "Bluetooth";
        if (Build.VERSION.SDK_INT >= 31 && caps.hasTransport(NetworkCapabilities.TRANSPORT_USB)) return "USB";
        if (Build.VERSION.SDK_INT >= 35 && caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE)) return "Satellite";
        return "Other";
    }

    private static String operator(String name) {
        if (name == null || name.length() > 128) return UNKNOWN;
        String text = name.replaceAll("[\\p{C}\\p{Z}]+", " ").trim();
        if (!text.matches("[\\p{L}\\p{M}\\p{Nd} &'()+._/-]+")
                || text.replaceAll("[^\\p{Nd}]", "").length() >= 5
                || !(text.matches(".*\\p{L}.*") || text.matches("[0-9]{1,3}"))) return UNKNOWN;
        return text.codePointCount(0, text.length()) <= 20 ? text
                : text.substring(0, text.offsetByCodePoints(0, 17)) + "...";
    }

    private static String sim(int state) {
        switch (state) {
            case TelephonyManager.SIM_STATE_ABSENT: return "Absent";
            case TelephonyManager.SIM_STATE_READY: return "Ready";
            case TelephonyManager.SIM_STATE_PIN_REQUIRED: return "PIN required";
            case TelephonyManager.SIM_STATE_PUK_REQUIRED: return "PUK required";
            case TelephonyManager.SIM_STATE_NETWORK_LOCKED: return "Network locked";
            case TelephonyManager.SIM_STATE_NOT_READY: return "Not ready";
            case TelephonyManager.SIM_STATE_PERM_DISABLED: return "Disabled";
            case TelephonyManager.SIM_STATE_CARD_IO_ERROR: return "Card error";
            case TelephonyManager.SIM_STATE_CARD_RESTRICTED: return "Restricted";
            default: return UNKNOWN;
        }
    }

    private static String service(int state) {
        switch (state) {
            case ServiceState.STATE_IN_SERVICE: return "In service";
            case ServiceState.STATE_OUT_OF_SERVICE: return "No service";
            case ServiceState.STATE_EMERGENCY_ONLY: return "Emergency only";
            case ServiceState.STATE_POWER_OFF: return "Radio off";
            default: return UNKNOWN;
        }
    }

    private static String dataState(int state) {
        switch (state) {
            case TelephonyManager.DATA_CONNECTED: return "Connected";
            case TelephonyManager.DATA_CONNECTING: return "Connecting";
            case TelephonyManager.DATA_DISCONNECTED: return "Disconnected";
            case TelephonyManager.DATA_DISCONNECTING: return "Disconnecting";
            case TelephonyManager.DATA_SUSPENDED: return "Suspended";
            case TelephonyManager.DATA_HANDOVER_IN_PROGRESS: return "Handover";
            default: return UNKNOWN;
        }
    }

    @SuppressWarnings("deprecation") // Older devices can still report iDEN.
    private static String radio(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_GSM: return "GSM";
            case TelephonyManager.NETWORK_TYPE_GPRS: return "GPRS";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "EDGE";
            case TelephonyManager.NETWORK_TYPE_UMTS: return "UMTS";
            case TelephonyManager.NETWORK_TYPE_HSDPA: return "HSDPA";
            case TelephonyManager.NETWORK_TYPE_HSUPA: return "HSUPA";
            case TelephonyManager.NETWORK_TYPE_HSPA: return "HSPA";
            case TelephonyManager.NETWORK_TYPE_HSPAP: return "HSPA+";
            case TelephonyManager.NETWORK_TYPE_LTE: return "LTE";
            case TelephonyManager.NETWORK_TYPE_NR: return "5G NR";
            case TelephonyManager.NETWORK_TYPE_IWLAN: return "IWLAN";
            case TelephonyManager.NETWORK_TYPE_TD_SCDMA: return "TD-SCDMA";
            case TelephonyManager.NETWORK_TYPE_CDMA: return "CDMA";
            case TelephonyManager.NETWORK_TYPE_1xRTT: return "1xRTT";
            case TelephonyManager.NETWORK_TYPE_EVDO_0:
            case TelephonyManager.NETWORK_TYPE_EVDO_A:
            case TelephonyManager.NETWORK_TYPE_EVDO_B: return "EV-DO";
            case TelephonyManager.NETWORK_TYPE_EHRPD: return "eHRPD";
            case TelephonyManager.NETWORK_TYPE_IDEN: return "iDEN";
            default: return UNKNOWN;
        }
    }
}
