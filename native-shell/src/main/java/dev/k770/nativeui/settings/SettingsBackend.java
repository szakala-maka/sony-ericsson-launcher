package dev.k770.nativeui.settings;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.app.LocaleManager;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.os.SystemClock;
import android.provider.Settings;
import android.provider.Telephony;
import android.telephony.TelephonyManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** All methods except permission enrollment run on the app's single backend worker. */
final class SettingsBackend {
    static final int ENROLL = 7721, BLUETOOTH_PERMISSION = 7720, PHONE_PERMISSION = 7723;
    static final class Choice {
        final String label, value;
        Choice(String label, String value) { this.label = label; this.value = value; }
    }
    final Activity activity;
    final ShizukuSettings privileged;
    private final AudioManager audio;
    SettingsBackend(Activity activity, ShizukuSettings privileged) {
        this.activity = activity; this.privileged = privileged;
        audio = activity.getSystemService(AudioManager.class);
    }
    String read(String name) {
        try {
            String ns = SettingsPolicy.namespace(name), value;
            if ("system".equals(ns)) value = Settings.System.getString(activity.getContentResolver(), name);
            else if ("secure".equals(ns)) value = Settings.Secure.getString(activity.getContentResolver(), name);
            else value = Settings.Global.getString(activity.getContentResolver(), name);
            return value == null ? "Not set" : value;
        } catch (RuntimeException e) { return "Unavailable"; }
    }
    String write(String name, String value) throws Exception {
        int checked = SettingsPolicy.value(name, value);
        String ns = SettingsPolicy.namespace(name);
        if ("system".equals(ns) && Settings.System.canWrite(activity)) {
            if (!Settings.System.putInt(activity.getContentResolver(), name, checked)) throw new IllegalStateException("Android rejected this setting");
            String observed = read(name);
            if (!Integer.toString(checked).equals(observed)) throw new IllegalStateException("Read back differs: " + observed);
            return "Read back: " + observed;
        }
        Bundle result = privileged.requireService().writeSetting(name, Integer.toString(checked));
        return checked(result);
    }
    static String checked(Bundle result) {
        if (result == null || !result.getBoolean("ok")) throw new IllegalStateException(result == null ? "No reply from Android" : result.getString("error", "Android rejected the operation"));
        return "Read back: " + result.getString("observed", "Unavailable");
    }
    int volume() { return audio.getStreamVolume(AudioManager.STREAM_RING); }
    int minimumVolume() { return Build.VERSION.SDK_INT >= 28 ? audio.getStreamMinVolume(AudioManager.STREAM_RING) : 0; }
    int maximumVolume() { return audio.getStreamMaxVolume(AudioManager.STREAM_RING); }
    String volume(int volume) {
        if (volume < minimumVolume() || volume > maximumVolume()) throw new IllegalArgumentException("Volume is outside the device range");
        audio.setStreamVolume(AudioManager.STREAM_RING, volume, 0);
        int observed = volume();
        if (observed != volume) throw new IllegalStateException("Android kept ring volume at " + observed + " (check DND, fixed volume or device policy)");
        return "Ring volume: " + observed + "/" + maximumVolume();
    }
    String ringer() {
        int mode = audio.getRingerMode();
        return mode == AudioManager.RINGER_MODE_NORMAL ? "Sound" : mode == AudioManager.RINGER_MODE_VIBRATE ? "Vibrate" : "Silent";
    }
    String ringer(int mode) {
        if (mode < 0 || mode > 2) throw new IllegalArgumentException("Unsupported ringer mode");
        audio.setRingerMode(mode);
        if (audio.getRingerMode() != mode) throw new IllegalStateException("Android did not change ringer mode");
        return "Ringer mode: " + ringer();
    }
    List<Choice> ringtones(int type) {
        List<Choice> choices = new ArrayList<>(); choices.add(new Choice("Silent", ""));
        RingtoneManager manager = new RingtoneManager(activity); manager.setType(type);
        try (Cursor cursor = manager.getCursor()) {
            for (int i = 0; cursor != null && i < cursor.getCount(); i++) {
                cursor.moveToPosition(i);
                choices.add(new Choice(cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX), manager.getRingtoneUri(i).toString()));
            }
        }
        return choices;
    }
    String ringtone(int type) {
        Uri uri = RingtoneManager.getActualDefaultRingtoneUri(activity, type);
        return uri == null ? "Silent" : uri.toString();
    }
    String ringtone(int type, String value) {
        if (!Settings.System.canWrite(activity)) throw new IllegalStateException("Allow Modify system settings in Access first. Ringtone writes use the normal Android API.");
        Uri uri = value.isEmpty() ? null : Uri.parse(value);
        if (uri != null && !"content".equals(uri.getScheme())) throw new IllegalArgumentException("Only Android ringtone content is supported");
        RingtoneManager.setActualDefaultRingtoneUri(activity, type, uri);
        String observed = ringtone(type);
        if (!(uri == null ? "Silent" : uri.toString()).equals(observed)) throw new IllegalStateException("Ringtone was not retained: " + observed);
        return "Ringtone read back: " + observed;
    }
    private BluetoothAdapter bluetooth() {
        BluetoothManager manager = activity.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null) throw new IllegalStateException("No Bluetooth adapter");
        if (Build.VERSION.SDK_INT >= 31 && activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            throw new SecurityException("Allow Nearby devices in Access to read Bluetooth state");
        return adapter;
    }
    String radio(String radio) {
        try {
            if ("wifi".equals(radio)) {
                WifiManager wifi = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wifi == null) return "No Wi-Fi adapter";
                int state = wifi.getWifiState();
                return state == WifiManager.WIFI_STATE_ENABLED ? "On" : state == WifiManager.WIFI_STATE_DISABLED ? "Off" : "Changing / unavailable (" + state + ")";
            }
            if ("bluetooth".equals(radio)) {
                int state = bluetooth().getState();
                return state == BluetoothAdapter.STATE_ON ? "On" : state == BluetoothAdapter.STATE_OFF ? "Off" : "Changing (" + state + ")";
            }
            if ("airplane".equals(radio)) return Settings.Global.getInt(activity.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1 ? "On" : "Off";
            if ("data".equals(radio)) {
                TelephonyManager telephony = activity.getSystemService(TelephonyManager.class);
                if (telephony == null || !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return "No mobile radio";
                return (telephony.isDataEnabled() ? "Enabled" : "Disabled") + "; state " + telephony.getDataState();
            }
            throw new IllegalArgumentException("Unknown radio");
        } catch (SecurityException e) { return "Android permission denied: " + (e.getMessage()==null?"allow access in System access":e.getMessage()); }
        catch (RuntimeException e) { return e.getMessage() == null ? "Unavailable" : e.getMessage(); }
    }
    @SuppressWarnings("deprecation") String radio(String radio, boolean enabled) throws Exception {
        SettingsPolicy.radio(radio);
        boolean normal = false;
        if ("wifi".equals(radio) && Build.VERSION.SDK_INT < 29) {
            WifiManager wifi = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            normal = wifi != null && wifi.setWifiEnabled(enabled);
        } else if ("bluetooth".equals(radio) && Build.VERSION.SDK_INT < 33) {
            try{BluetoothAdapter adapter = bluetooth(); normal = enabled ? adapter.enable() : adapter.disable();}
            catch(SecurityException denied){normal=false;}
        }
        String provider = "";
        if (!normal) provider = "\n" + checked(privileged.requireService().setRadio(radio, enabled));
        return "Request sent. Adapter/modem changes may take a moment.\nObserved: " + radio(radio) + provider;
    }
    String bluetoothInfo() {
        try{BluetoothAdapter adapter = bluetooth();
            String scan="managed by Android; discovery access is not requested";
            return "Name: " + adapter.getName() + "\nState: " + radio("bluetooth") + "\nPaired devices: " + adapter.getBondedDevices().size()
                + "\nDiscoverability: " + scan + "\nPairing/discovery is not implemented. No fake devices are shown.";
        }catch(SecurityException denied){throw new SecurityException("Allow Nearby devices in System access",denied);}
    }
    String bluetoothName() {try{String name = bluetooth().getName(); return name == null ? "" : name;}catch(SecurityException denied){throw new SecurityException("Allow Nearby devices in System access",denied);}}
    String bluetoothName(String name) {
        if (name == null || name.trim().isEmpty() || name.length() > 64 || name.matches("(?s).*[\\p{Cntrl}].*"))
            throw new IllegalArgumentException("Enter a Bluetooth name of 1-64 characters without control characters");
        try{BluetoothAdapter adapter = bluetooth();
            if (!adapter.setName(name)) throw new IllegalStateException("Android rejected the Bluetooth name (the adapter may need to be on)");
            return "Name request accepted.\nObserved name: " + adapter.getName() + "\nRefresh after the adapter finishes updating.";
        }catch(SecurityException denied){throw new SecurityException("Allow Nearby devices in System access",denied);}
    }
    String networkInfo() {
        StringBuilder text = new StringBuilder();
        ConnectivityManager manager = activity.getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        text.append("Active network: ").append(caps == null ? "None" : caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobile" : "Other");
        text.append("\nWi-Fi: ").append(radio("wifi")).append("\nMobile data: ").append(radio("data")).append("\nAirplane: ").append(radio("airplane"));
        TelephonyManager tm = activity.getSystemService(TelephonyManager.class);
        if (tm != null) try { text.append("\nOperator: ").append(tm.getNetworkOperatorName()).append("\nSIM state: ").append(tm.getSimState()); } catch (RuntimeException ignored) {}
        return text.toString();
    }
    String apnInfo() {
        // APNs are carrier-owned. Modern Android normally denies this query to third-party apps.
        try (Cursor cursor = activity.getContentResolver().query(Telephony.Carriers.CONTENT_URI, new String[]{"_id"}, null, null, null)) {
            return cursor == null ? "APN provider returned no cursor" : "Accessible APN records: " + cursor.getCount() + "\nCarrier settings are read only.";
        } catch (RuntimeException e) {
            if (privileged.connected()) try {
                Bundle result = privileged.requireService().apnCount();
                if (result != null && result.getBoolean("ok"))
                    return "Accessible APN records: " + result.getString("observed") + "\nRead through Shizuku. APNs were not changed.";
                return "APN count unavailable: " + (result == null ? "No reply" : result.getString("error", "Android denied access")) + "\nAPNs were not changed.";
            } catch (Exception unavailable) { /* fall through to the normal restriction explanation */ }
            return "APN count unavailable: Android restricts APN access to the carrier/system. Shizuku root may allow a read-only count; shell access varies. No APNs were changed.";
        }
    }
    String battery() {
        Intent status = activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (status == null) return "Battery information unavailable";
        int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int state = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1), plug = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        String stateLabel = state == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" : state == BatteryManager.BATTERY_STATUS_DISCHARGING ? "Discharging" :
            state == BatteryManager.BATTERY_STATUS_FULL ? "Full" : state == BatteryManager.BATTERY_STATUS_NOT_CHARGING ? "Not charging" : "Unknown";
        String plugLabel = plug == 0 ? "Battery" : plug == BatteryManager.BATTERY_PLUGGED_USB ? "USB" : plug == BatteryManager.BATTERY_PLUGGED_AC ? "AC" :
            plug == BatteryManager.BATTERY_PLUGGED_WIRELESS ? "Wireless" : "Other (" + plug + ")";
        return "Charge: " + (level < 0 || scale <= 0 ? "Unknown" : (level * 100 / scale) + "%")
            + "\nStatus: " + stateLabel + "\nPower: " + plugLabel
            + "\nTemperature: " + (status.hasExtra(BatteryManager.EXTRA_TEMPERATURE) ? status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f + " C" : "Not reported")
            + "\nVoltage: " + (status.hasExtra(BatteryManager.EXTRA_VOLTAGE) ? status.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) + " mV" : "Not reported");
    }
    String systemInfo() {
        return Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
            + "\nSecurity patch: " + Build.VERSION.SECURITY_PATCH + "\nUptime: " + SystemClock.elapsedRealtime() / 60000 + " min"
            + "\nAndroid app locale: " + activity.getResources().getConfiguration().getLocales().toLanguageTags()
            + "\nTime zone: " + TimeZone.getDefault().getID() + "\n" + battery();
    }
    String clock(String value, boolean date) throws Exception {
        SimpleDateFormat parser = new SimpleDateFormat(date ? "yyyyMMdd" : "HHmm", Locale.ROOT); parser.setLenient(false);
        if (!value.matches(date ? "[0-9]{8}" : "[0-9]{4}")) throw new IllegalArgumentException(date ? "Enter YYYYMMDD" : "Enter HHMM (24 hour)");
        Date parsed = parser.parse(value);
        Calendar now = Calendar.getInstance(), edit = Calendar.getInstance(); edit.setTime(parsed); now.setLenient(false);
        if (date) { now.set(Calendar.YEAR, edit.get(Calendar.YEAR)); now.set(Calendar.MONTH, edit.get(Calendar.MONTH)); now.set(Calendar.DAY_OF_MONTH, edit.get(Calendar.DAY_OF_MONTH)); }
        else { now.set(Calendar.HOUR_OF_DAY, edit.get(Calendar.HOUR_OF_DAY)); now.set(Calendar.MINUTE, edit.get(Calendar.MINUTE)); now.set(Calendar.SECOND, 0); now.set(Calendar.MILLISECOND, 0); }
        return checked(privileged.requireService().setClock(SettingsPolicy.clock(now.getTimeInMillis())));
    }
    String zone(String zone) throws Exception { return checked(privileged.requireService().setTimeZone(SettingsPolicy.zone(zone))); }
    String appLanguage() {
        if (Build.VERSION.SDK_INT < 33) return "Android app language requires Android 13. System: " + Locale.getDefault().toLanguageTag();
        LocaleManager manager = activity.getSystemService(LocaleManager.class);
        String tags = manager.getApplicationLocales().toLanguageTags();
        return (tags.isEmpty() ? "System default" : tags) + "\nChanges Android app locale only. Original firmware text remains in the bundled language.";
    }
    String appLanguage(String tag) {
        if (Build.VERSION.SDK_INT < 33) throw new IllegalStateException("Per-app language requires Android 13. Global system language needs system/OEM privileges and is not changed here.");
        if (!tag.isEmpty() && !tag.matches("[a-z]{2,3}(-[A-Z]{2})?")) throw new IllegalArgumentException("Unsupported language tag");
        LocaleManager manager = activity.getSystemService(LocaleManager.class);
        manager.setApplicationLocales(LocaleList.forLanguageTags(tag));
        if (!tag.equals(manager.getApplicationLocales().toLanguageTags())) throw new IllegalStateException("Android did not retain the app locale");
        return appLanguage();
    }
    String keylock() {
        KeyguardManager keyguard = activity.getSystemService(KeyguardManager.class);
        return "Secure lock: " + (keyguard != null && keyguard.isDeviceSecure() ? "Configured" : "Not configured")
            + "\nLocked: " + (keyguard != null && keyguard.isKeyguardLocked() ? "Yes" : "No")
            + "\nLock delay: " + read("lock_screen_lock_after_timeout") + " ms\nDelay applies after screen off. Android/device policy may override it. This does not disable your secure lock.";
    }
    String accessInfo() {
        NotificationManager notifications = activity.getSystemService(NotificationManager.class);
        return "Modify system settings: " + (Settings.System.canWrite(activity) ? "Allowed" : "Not allowed")
            + "\nDo Not Disturb access: " + (notifications != null && notifications.isNotificationPolicyAccessGranted() ? "Allowed" : "Not allowed")
            + "\nPhone state access: " + (activity.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED ? "Allowed" : "Not allowed")
            + "\nEnroll only the access needed. Android consent panels open when explicitly selected. Ordinary controls stay in this Sony interface.";
    }
    void enroll(String type) {
        if ("write".equals(type)) activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + activity.getPackageName())), ENROLL);
        else if ("dnd".equals(type)) activity.startActivityForResult(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), ENROLL);
        else if ("bluetooth".equals(type) && Build.VERSION.SDK_INT >= 31)
            activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, BLUETOOTH_PERMISSION);
        else if ("phone".equals(type)) activity.requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, PHONE_PERMISSION);
    }
}
