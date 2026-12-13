package dev.k770.nativeui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Android service boundary for the original-resource shell, Java 8 / API 26+.
 * Exact menu.ml leaf IDs select deliberate Android adaptations; this does not
 * resolve Sony firmware hooks, menu visibility, replacement, labels, or icons.
 * Call action methods on the Activity's main thread and discard with its host.
 */
public final class NativeAndroidBridge {
    /** Host must forward onActivityResult to handleActivityResult. */
    public static final int REQUEST_OPEN_DOCUMENT = 0x7701;

    private final Activity activity;
    private final PackageManager packages;

    public NativeAndroidBridge(Activity activity) {
        if (activity == null) throw new IllegalArgumentException("Activity required");
        this.activity = activity;
        this.packages = activity.getPackageManager();
    }

    /** Current user's visible enabled launcher components; no work-profile access. */
    public List<App> apps() {
        List<App> result = new ArrayList<App>();
        List<ResolveInfo> matches;
        try {
            matches = packages.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER), 0);
        } catch (SecurityException ex) {
            unavailable("Android app list is unavailable");
            return Collections.emptyList();
        }
        Set<String> seen = new HashSet<String>();
        for (ResolveInfo match : matches) {
            ActivityInfo info = match.activityInfo;
            if (info == null || info.packageName == null || info.name == null
                    || activity.getPackageName().equals(info.packageName)) continue;
            ComponentName component = new ComponentName(info.packageName, info.name);
            try {
                if (!available(info, component) || !seen.add(component.flattenToString())) continue;
            } catch (SecurityException | IllegalArgumentException ex) {
                continue; // Package state may change during enumeration.
            }
            String label = info.packageName;
            try {
                CharSequence loaded = match.loadLabel(packages);
                if (loaded != null && !loaded.toString().trim().isEmpty())
                    label = loaded.toString().trim().replaceAll("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]", " ").trim();
                if (label.isEmpty()) label = info.packageName;
                if (label.length() > 256)
                    label = label.substring(0, Character.isHighSurrogate(label.charAt(255)) ? 255 : 256);
            } catch (RuntimeException ignored) {
                // Keep a stable component even when its label resource disappeared.
            }
            result.add(new App(label, component));
        }
        final Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(result, new Comparator<App>() {
            @Override public int compare(App left, App right) {
                int labels = collator.compare(left.label, right.label);
                return labels != 0 ? labels : left.componentId.compareTo(right.componentId);
            }
        });
        return Collections.unmodifiableList(result);
    }

    public final class App {
        public final String label;
        public final String packageName;
        /** Flattened ComponentName; stable across label changes and sorting. */
        public final String componentId;
        private final ComponentName component;

        private AppSearch search;
        int rank(String query) {
            if (query.isEmpty()) return 0;
            if (search == null) search = new AppSearch(label, packageName);
            return search.rank(query);
        }

        private App(String label, ComponentName component) {
            this.label = label;
            this.packageName = component.getPackageName();
            this.componentId = component.flattenToString();
            this.component = component;
        }

        /** Android app icon, only for the Android app catalog, never Sony menu art. */
        public Drawable icon() {
            try {
                return packages.getActivityIcon(component);
            } catch (PackageManager.NameNotFoundException | RuntimeException ex) {
                return packages.getDefaultActivityIcon();
            }
        }

        public boolean launch() {
            try {
                if (available(packages.getActivityInfo(component, 0), component)
                        && start(new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))) {
                    dev.k770.nativeui.activity.RecentApps.record(activity, componentId);
                    return true;
                }
            } catch (PackageManager.NameNotFoundException | SecurityException
                    | IllegalArgumentException ignored) {
                // Recheck because an app may be disabled or removed after apps().
            }
            return unavailable(label + " is no longer available");
        }
    }

    /**
     * Accepts original element IDs only, never friendly aliases or prefix matches.
     * This menu declares empty internal links: null/empty or "internal" is accepted
     * as the second argument. A future named hook must be researched explicitly.
     * true means an Android activity accepted the handoff, not action completion.
     * Applications/Games catalog navigation belongs to the shell (use apps()).
     */
    public boolean open(String originalEntryId, String originalInternalHook) {
        if (originalEntryId == null || (originalInternalHook != null
                && !originalInternalHook.trim().isEmpty()
                && !"internal".equals(originalInternalHook)))
            return unavailable("Original action is not available on Android");

        boolean opened;
        switch (originalEntryId) {
            case "Calls":
                opened = start(new Intent(Intent.ACTION_VIEW).setDataAndType(
                        CallLog.Calls.CONTENT_URI, CallLog.Calls.CONTENT_TYPE))
                        || start(new Intent(Intent.ACTION_DIAL));
                break;
            case "Phonebook":
                opened = start(new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
                        || category(Intent.CATEGORY_APP_CONTACTS);
                break;
            case "Msg_WriteNew":
                return compose("", "");
            case "Msg_Inbox":
                opened = messages();
                break;
            case "Msg_Email_WriteNew":
                opened = start(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")));
                break;
            case "Msg_Email_Inbox":
                opened = category(Intent.CATEGORY_APP_EMAIL);
                break;
            case "Camera":
                opened = start(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                        || start(new Intent(MediaStore.ACTION_IMAGE_CAPTURE));
                break;
            case "InternetServices":
                opened = category(Intent.CATEGORY_APP_BROWSER);
                break;
            case "MediaPlayer":
                opened = category(Intent.CATEGORY_APP_MUSIC)
                        || start(new Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER))
                        || pick("audio/*");
                break;
            case "MediaPlayer_Video":
                opened = start(new Intent(Intent.ACTION_VIEW).setDataAndType(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "vnd.android.cursor.dir/video"))
                        || pick("video/*");
                break;
            case "SoundRecorder":
                opened = start(new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION));
                break;
            case "FileManager":
                opened = localActivity("dev.k770.launcher.FilesActivity", null)
                        || start(new Intent(Intent.ACTION_VIEW).setType("resource/folder"));
                if (!opened) {
                    opened = pick("*/*");
                    if (opened) notice("Android file picker: select a file to open");
                }
                break;
            case "Menu_CalendarMain":
                opened = category(Intent.CATEGORY_APP_CALENDAR)
                        || start(new Intent(Intent.ACTION_VIEW,
                        CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                                .appendPath(Long.toString(System.currentTimeMillis())).build()));
                break;
            case "MenuItem_SetTemporaryAlarm":
                opened = start(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                break;
            case "Menu_Timer":
                opened = start(new Intent(AlarmClock.ACTION_SHOW_TIMERS))
                        || start(new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false));
                break;
            case "Application_Calculator_Id":
                opened = localActivity("dev.k770.launcher.ToolsActivity", "calculator")
                        || category(Intent.CATEGORY_APP_CALCULATOR);
                break;
            case "Menu_ViewNotes":
                opened = localActivity("dev.k770.launcher.ToolsActivity", "notes");
                break;
            case "Menu_StopWatch":
                opened = localActivity("dev.k770.launcher.ToolsActivity", "stopwatch");
                break;
            case "MenuItem_Clock_SetTime":
            case "MenuItem_Clock_SetDate":
            case "MenuItem_Clock_SetTimeZone":
            case "MenuItem_Clock_SetDST":
            case "MenuItem_Clock_Nitz":
                opened = settings(Settings.ACTION_DATE_SETTINGS);
                break;
            case "Settings_SetLanguage_Id":
                opened = settings(Settings.ACTION_LOCALE_SETTINGS);
                break;
            case "Settings_InputLanguage_Id":
                opened = settings(Settings.ACTION_INPUT_METHOD_SETTINGS);
                break;
            case "Settings_Sounds_RingVolume_Id":
            case "Settings_Sounds_SetRingSignal_Id":
            case "Sound_SetSilentMode_Id":
            case "Settings_Vibrator_Id":
            case "Settings_Sounds_SetMessageAlert_Id":
            case "Settings_KeySound_Id":
                opened = settings(Settings.ACTION_SOUND_SETTINGS);
                break;
            case "Settings_Brightness_Id":
            case "Settings_ClockSize_Id":
                opened = settings(Settings.ACTION_DISPLAY_SETTINGS);
                break;
            case "Settings_Background_Id":
                opened = start(new Intent(Intent.ACTION_SET_WALLPAPER));
                break;
            case "Settings_ScreenSaver_Id":
                opened = settings(Settings.ACTION_DREAM_SETTINGS);
                break;
            case "Settings_AutoKeylock_Id":
            case "UIPhonelock_Id":
            case "UISecurity_Certificates_Id":
                opened = settings(Settings.ACTION_SECURITY_SETTINGS);
                break;
            case "FlightMode_Id":
                opened = settings(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
                break;
            case "MenuItem_Bt_Activation":
            case "MenuItem_Bt_Visibility":
            case "MenuItem_Bt_MyDevices":
            case "MenuItem_Bt_Connected":
            case "MenuItem_Bt_Handsfree":
            case "MenuItem_Bt_PhoneName":
                opened = settings(Settings.ACTION_BLUETOOTH_SETTINGS);
                break;
            case "UINW_NET_NEW_SEARCH":
            case "UINW_NET_SELECT_NET":
            case "UINW_NET_SEARCH_MODE":
            case "UINW_NET_PREFERRED_LIST":
                opened = settings(Settings.ACTION_NETWORK_OPERATOR_SETTINGS);
                break;
            case "UINW_NET_SYSTEM_MODE_SWITCH":
                opened = settings(Settings.ACTION_DATA_ROAMING_SETTINGS);
                break;
            case "InternetAccount":
                opened = settings(Settings.ACTION_APN_SETTINGS);
                break;
            case "UINW_PS_DATA_COUNTERS":
                opened = settings(Settings.ACTION_DATA_USAGE_SETTINGS);
                break;
            case "Settings_Synchronisation":
                opened = settings(Settings.ACTION_SYNC_SETTINGS);
                break;
            case "USB_Mass_Storage":
                opened = settings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
                break;
            case "Settings_Battery_Id":
                opened = settings(Settings.ACTION_BATTERY_SAVER_SETTINGS);
                break;
            case "Settings_Status_Id":
                opened = settings(Settings.ACTION_DEVICE_INFO_SETTINGS);
                break;
            case "Fota_Discovery_Id":
                // Android exposes no portable public system-update activity action.
                opened = settings(Settings.ACTION_DEVICE_INFO_SETTINGS);
                break;
            default:
                return unavailable("This original feature is not available on Android");
        }
        return opened || unavailable("No available Android app can open this feature");
    }

    /** Opens the dialer for user confirmation. Never uses ACTION_CALL. */
    public boolean dial(String number) {
        String value = number == null ? "" : number.trim();
        return start(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", value, null)))
                || unavailable("No available Android dialer");
    }

    /** Opens the SMS composer. Never reads or sends SMS itself. */
    public boolean compose(String recipient, String body) {
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto",
                recipient == null ? "" : recipient.trim(), null));
        if (body != null && !body.isEmpty()) intent.putExtra("sms_body", body);
        String smsPackage = defaultSmsPackage();
        return (smsPackage != null && start(new Intent(intent).setPackage(smsPackage)))
                || start(intent) || unavailable("No available Android messaging app");
    }

    /**
     * Returns true if this bridge owns the result, including picker cancellation.
     * File URI grants are transient and read-only; no storage permission needed.
     */
    public boolean handleActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_OPEN_DOCUMENT) return false;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) {
            unavailable("The selected file did not provide a content URI");
            return true;
        }
        try {
            String type = activity.getContentResolver().getType(uri);
            Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri,
                    type == null ? "application/octet-stream" : type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(ClipData.newRawUri("Selected file", uri));
            if (!start(view)) unavailable("No available Android app can open the selected file");
        } catch (SecurityException | IllegalArgumentException ex) {
            unavailable("The selected file is no longer accessible");
        }
        return true;
    }

    /** -1 means unavailable; no invented battery or radio bars. */
    public int batteryPercent() {
        Intent state = battery();
        if (state == null) return -1;
        int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) return -1;
        return Math.max(0, Math.min(100, (int) Math.round(100.0 * level / scale)));
    }

    public boolean isCharging() {
        Intent state = battery();
        int status = state == null ? BatteryManager.BATTERY_STATUS_UNKNOWN
                : state.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        return status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
    }

    /** Requires optional normal ACCESS_NETWORK_STATE permission, otherwise unknown. */
    public String networkLabel() {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    activity.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return "Network status unavailable";
            Network network = manager.getActiveNetwork();
            NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
            if (caps == null) return "Offline";
            String transport = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "VPN"
                    : caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                    : caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobile"
                    : caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet" : "Connected";
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
                return transport + " sign-in needed";
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                return transport + " local only";
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                return transport + " limited";
            return transport;
        } catch (SecurityException ex) {
            return "Network status unavailable";
        }
    }

    private boolean messages() {
        String smsPackage = defaultSmsPackage();
        if (smsPackage != null) {
            try {
                Intent launch = packages.getLaunchIntentForPackage(smsPackage);
                if (launch != null && start(launch)) return true;
            } catch (SecurityException ignored) {
                // Implicit intents still work under package visibility filtering.
            }
            if (start(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
                    .setPackage(smsPackage))) return true;
        }
        // Do not substitute a new-message composer for the inbox entry.
        return category(Intent.CATEGORY_APP_MESSAGING);
    }

    private String defaultSmsPackage() {
        try {
            return Telephony.Sms.getDefaultSmsPackage(activity);
        } catch (SecurityException ex) {
            return null;
        }
    }

    private boolean available(ActivityInfo info, ComponentName component) {
        ApplicationInfo app = info.applicationInfo;
        return app != null && info.exported
                && (app.flags & ApplicationInfo.FLAG_SUSPENDED) == 0
                && enabled(app.enabled, packages.getApplicationEnabledSetting(info.packageName))
                && enabled(info.enabled, packages.getComponentEnabledSetting(component))
                && (info.permission == null || packages.checkPermission(info.permission,
                        activity.getPackageName()) == PackageManager.PERMISSION_GRANTED);
    }

    private static boolean enabled(boolean manifestValue, int override) {
        return override == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || (override == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && manifestValue);
    }

    /** Optional reuse only when the class and activity declaration are in this APK. */
    private boolean localActivity(String className, String tool) {
        try {
            if (!Activity.class.isAssignableFrom(activity.getClassLoader().loadClass(className))) return false;
            ComponentName component = new ComponentName(activity.getPackageName(), className);
            ActivityInfo info = packages.getActivityInfo(component, 0);
            if (!enabled(info.enabled, packages.getComponentEnabledSetting(component))) return false;
            Intent intent = new Intent().setComponent(component);
            if (tool != null) intent.putExtra("tool", tool);
            return start(intent);
        } catch (ClassNotFoundException | PackageManager.NameNotFoundException
                | SecurityException | IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean category(String category) {
        return start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category));
    }

    private boolean settings(String action) {
        return start(new Intent(action)) || start(new Intent(Settings.ACTION_SETTINGS));
    }

    private boolean pick(String mime) {
        try {
            activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .setType(mime).addCategory(Intent.CATEGORY_OPENABLE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), REQUEST_OPEN_DOCUMENT);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException ex) {
            return false;
        }
    }

    private Intent battery() {
        try {
            return activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (SecurityException | IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean start(Intent intent) {
        try {
            // Avoid resolveActivity false negatives from Android package visibility.
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean unavailable(String message) {
        notice(message);
        return false;
    }

    private void notice(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
