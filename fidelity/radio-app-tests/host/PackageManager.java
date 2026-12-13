package android.content.pm;

import android.content.ComponentName;
import android.content.Intent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PackageManager {
    public static class NameNotFoundException extends Exception {}
    public final Map<String, PackageInfo> installs = new HashMap<>();
    public final List<ResolveInfo> rows = new ArrayList<>();
    public int catalogs, targeted, snapshots, lookups;
    public boolean cancel, denied, failSnapshot, removed, disabledAtStart;

    public ResolveInfo add(String pkg, String name, String label) {
        PackageInfo info = installs.computeIfAbsent(pkg, k -> {
            PackageInfo p = new PackageInfo();
            p.packageName = k;
            p.applicationInfo.uid = 10000 + installs.size();
            return p;
        });
        ResolveInfo row = new ResolveInfo();
        row.activityInfo.packageName = pkg;
        row.activityInfo.name = name;
        row.activityInfo.applicationInfo = info.applicationInfo;
        row.label = label;
        rows.add(row);
        return row;
    }

    public List<ResolveInfo> queryIntentActivities(Intent intent, int flags) {
        assert intent.launcher() && intent.component == null && flags == 0;
        if (intent.pkg == null) catalogs++;
        else targeted++;
        if (denied) throw new IllegalStateException();
        if (cancel) Thread.currentThread().interrupt();
        List<ResolveInfo> matches = new ArrayList<>();
        for (ResolveInfo row : rows) {
            ActivityInfo info = row.activityInfo;
            if (row.launcher && info.enabled && info.applicationInfo.enabled
                    && (intent.pkg == null || intent.pkg.equals(info.packageName))) matches.add(row);
        }
        return matches;
    }

    public List<PackageInfo> getInstalledPackages(int flags) {
        assert flags == 0;
        snapshots++;
        if (failSnapshot) throw new SecurityException();
        return new ArrayList<>(installs.values());
    }

    public PackageInfo getPackageInfo(String pkg, int flags) throws NameNotFoundException {
        lookups++;
        if (removed || !installs.containsKey(pkg)) throw new NameNotFoundException();
        return installs.get(pkg);
    }

    public ActivityInfo getActivityInfo(ComponentName component, int flags) throws NameNotFoundException {
        for (ResolveInfo row : rows) {
            ActivityInfo info = row.activityInfo;
            if (component.flattenToString().equals(info.packageName + "/" + info.name)) {
                if (disabledAtStart) info.enabled = false;
                return info;
            }
        }
        throw new NameNotFoundException();
    }

    public int getApplicationEnabledSetting(String pkg) { return 0; }
    public int getComponentEnabledSetting(ComponentName name) { return 0; }
    public int checkPermission(String permission, String pkg) { return -1; }
}
