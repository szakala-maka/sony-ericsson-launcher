package dev.k770.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;

/** A permission-light snapshot; call again on resume or when refreshing the home screen. */
public final class DeviceStatus {
    private DeviceStatus() {
    }

    public static String label(Context context) {
        return battery(context) + " \u00b7 " + network(context);
    }

    private static String battery(Context context) {
        try {
            Intent state = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (state != null) {
                int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int status = state.getIntExtra(BatteryManager.EXTRA_STATUS,
                        BatteryManager.BATTERY_STATUS_UNKNOWN);
                String charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        ? " charging" : status == BatteryManager.BATTERY_STATUS_FULL ? " full" : "";
                if (level >= 0 && scale > 0) {
                    int percentage = (int) Math.round(100.0 * level / scale);
                    return Math.max(0, Math.min(100, percentage)) + "%" + charging;
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Missing battery reporting should not prevent the launcher from rendering.
        }
        return "Battery unavailable";
    }

    private static String network(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) {
                return "Network status unavailable";
            }
            Network active = manager.getActiveNetwork();
            NetworkCapabilities capabilities = active == null ? null
                    : manager.getNetworkCapabilities(active);
            if (capabilities == null) {
                return "Offline";
            }
            String transport;
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                transport = "VPN";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                transport = "Wi-Fi";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                transport = "Mobile";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                transport = "Ethernet";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) {
                transport = "Bluetooth";
            } else {
                transport = "Connected";
            }
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
                return transport + " sign-in needed";
            }
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return transport + " local only";
            }
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                return transport + " limited";
            }
            return transport;
        } catch (SecurityException ignored) {
            // ACCESS_NETWORK_STATE is normal (not dangerous), but may be omitted by a host.
            return "Network status unavailable";
        }
    }
}
