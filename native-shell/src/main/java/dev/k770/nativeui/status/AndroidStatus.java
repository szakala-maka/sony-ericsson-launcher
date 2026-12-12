package dev.k770.nativeui.status;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

/** One read-only sample. An unavailable service leaves only its own field unknown. */
final class AndroidStatus {
    final String model, profile, network;
    final long freeBytes;
    final int percent;

    AndroidStatus(String model, String profile, long freeBytes, int percent, String network) {
        this.model = model;
        this.profile = profile;
        this.freeBytes = freeBytes;
        this.percent = percent;
        this.network = network;
    }

    static AndroidStatus read(Context context) {
        return new AndroidStatus(Build.MODEL, ringer(context), storage(), battery(context), transport(context));
    }

    private static String ringer(Context context) {
        try {
            AudioManager audio = context.getSystemService(AudioManager.class);
            if (audio == null) return null;
            switch (audio.getRingerMode()) {
                case AudioManager.RINGER_MODE_NORMAL: return "Normal";
                case AudioManager.RINGER_MODE_VIBRATE: return "Vibrate";
                case AudioManager.RINGER_MODE_SILENT: return "Silent";
                default: return null;
            }
        } catch (RuntimeException unavailable) { return null; }
    }

    private static long storage() {
        try {
            return new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes();
        } catch (RuntimeException unavailable) { return -1; }
    }

    private static int battery(Context context) {
        try {
            Intent state = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (state == null || !state.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) return -1;
            int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level < 0 || scale <= 0 || level > scale) return -1;
            return (int) Math.round(100.0 * level / scale);
        } catch (RuntimeException unavailable) { return -1; }
    }

    private static String transport(Context context) {
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            if (manager == null) return null;
            Network active = manager.getActiveNetwork();
            if (active == null) return "Offline";
            NetworkCapabilities caps = manager.getNetworkCapabilities(active);
            if (caps == null) return null;
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile data";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) return "Bluetooth";
            return "Other";
        } catch (RuntimeException unavailable) { return null; }
    }
}
