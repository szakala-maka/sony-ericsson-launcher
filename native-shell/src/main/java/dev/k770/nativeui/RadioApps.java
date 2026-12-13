package dev.k770.nativeui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Activity-scoped picker for an explicitly chosen current-user launcher component. */
public final class RadioApps {
    private static final String CHOICE = "radio.app.choice.v1";
    private static final Pattern FM = Pattern.compile("(^|[^a-z0-9])fm($|[^a-z0-9])");
    private final Activity activity;

    public RadioApps(Activity activity) {
        this.activity = activity;
    }

    public static final class Entry {
        public final String label, packageName, componentId;
        private final Activity host;
        private final NativeAndroidBridge.App app;
        private final long installed;
        private final int uid;

        private Entry(Activity host, NativeAndroidBridge.App app, PackageInfo info) {
            this.host = host;
            this.app = app;
            label = app.label;
            packageName = app.packageName;
            componentId = app.componentId;
            installed = info.firstInstallTime;
            uid = info.applicationInfo.uid;
        }

        public int rank(String query) {
            return app.rank(query == null ? "" : query);
        }

        private boolean likelyRadio() {
            String text = (label + " " + packageName).toLowerCase(Locale.ROOT);
            return text.contains("radio") || FM.matcher(text).find();
        }

        // One preference prevents a partial or mixed selection. Compare as an opaque value.
        private String identity() {
            return uid + "\n" + installed + "\n" + componentId + "\n" + label;
        }
    }

    /** Worker only. Keep the bridge order within each group and discard partial results. */
    public List<Entry> list() {
        Thread worker = Thread.currentThread();
        if (worker.isInterrupted()) return Collections.emptyList();
        try {
            List<NativeAndroidBridge.App> apps = new NativeAndroidBridge(activity).apps();
            if (worker.isInterrupted() || apps.isEmpty()) return Collections.emptyList();

            // One current-user snapshot, with no optional metadata, for all launcher aliases.
            Map<String, PackageInfo> installs = new HashMap<>();
            for (PackageInfo info : activity.getPackageManager().getInstalledPackages(0)) {
                if (worker.isInterrupted()) return Collections.emptyList();
                if (identified(info)) installs.put(info.packageName, info);
            }
            List<Entry> likely = new ArrayList<>(), others = new ArrayList<>();
            for (NativeAndroidBridge.App app : apps) {
                if (worker.isInterrupted()) return Collections.emptyList();
                if (activity.getPackageName().equals(app.packageName)) continue;
                PackageInfo info = installs.get(app.packageName);
                if (info == null) continue;
                Entry entry = new Entry(activity, app, info);
                (entry.likelyRadio() ? likely : others).add(entry);
            }
            likely.addAll(others);
            return worker.isInterrupted() ? Collections.emptyList() : Collections.unmodifiableList(likely);
        } catch (RuntimeException unavailable) {
            return Collections.emptyList();
        }
    }

    private static boolean identified(PackageInfo info) {
        return info != null && info.applicationInfo != null && info.applicationInfo.uid >= 0
                && info.firstInstallTime > 0;
    }

    public boolean save(SharedPreferences prefs, Entry choice) {
        try {
            if (!current(choice)) return false;
            prefs.edit().putString(CHOICE, choice.identity()).apply();
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public void clear(SharedPreferences prefs) {
        try {
            prefs.edit().remove(CHOICE).apply();
        } catch (RuntimeException unavailable) {
            // Leave all other settings alone.
        }
    }

    private static String saved(SharedPreferences prefs) {
        try {
            return prefs.getString(CHOICE, "");
        } catch (RuntimeException unavailable) {
            return "";
        }
    }

    /** A stale choice stays configured until explicitly replaced or cleared. */
    public boolean configured(SharedPreferences prefs) {
        String value = saved(prefs);
        return value != null && !value.isEmpty();
    }

    public Entry selected(SharedPreferences prefs, List<Entry> fresh) {
        String value = saved(prefs);
        if (value == null || value.isEmpty() || fresh == null) return null;
        for (Entry entry : fresh) {
            if (entry != null && entry.host == activity && entry.identity().equals(value)) return entry;
        }
        return null;
    }

    /** No deferred starts. App.launch also repeats the bridge's availability checks. */
    public boolean launch(Entry reviewed) {
        try {
            return Looper.myLooper() == Looper.getMainLooper() && current(reviewed)
                    && reviewed.app.launch();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private boolean current(Entry entry) {
        if (entry == null || entry.host != activity || activity.getPackageName().equals(entry.packageName))
            return false;
        PackageManager pm = activity.getPackageManager();
        // An explicit component query alone would also resolve a former launcher activity.
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(entry.packageName);
        try {
            for (ResolveInfo match : pm.queryIntentActivities(launcher, 0)) {
                ActivityInfo info = match.activityInfo;
                if (info == null || !entry.packageName.equals(info.packageName)
                        || !entry.componentId.equals(info.packageName + "/" + info.name)) continue;
                ApplicationInfo app = info.applicationInfo;
                if (!info.exported || app == null || app.uid != entry.uid
                        || (app.flags & ApplicationInfo.FLAG_SUSPENDED) != 0
                        || !entry.label.equals(label(match, pm))) return false;
                PackageInfo installed = pm.getPackageInfo(entry.packageName, 0);
                return identified(installed) && entry.packageName.equals(installed.packageName)
                        && installed.applicationInfo.uid == entry.uid
                        && installed.firstInstallTime == entry.installed;
            }
        } catch (PackageManager.NameNotFoundException removed) {
            return false;
        }
        return false;
    }

    /** Mirror NativeAndroidBridge.apps() for the single reviewed ResolveInfo. */
    private static String label(ResolveInfo match, PackageManager pm) {
        CharSequence loaded = match.loadLabel(pm);
        String text = loaded == null ? "" : loaded.toString().trim()
                .replaceAll("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]", " ").trim();
        if (text.isEmpty()) text = match.activityInfo.packageName;
        if (text.length() <= 256) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(255)) ? 255 : 256);
    }
}
