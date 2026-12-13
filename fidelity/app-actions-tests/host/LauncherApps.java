package android.content.pm;

import android.content.ComponentName;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.List;

public class LauncherApps {
    public static class ShortcutQuery {
        public String pkg;
        public ComponentName activity;
        public int flags;
        public List<String> ids;

        public ShortcutQuery setPackage(String value) { pkg = value; return this; }
        public ShortcutQuery setActivity(ComponentName value) { activity = value; return this; }
        public ShortcutQuery setQueryFlags(int value) { flags = value; return this; }
        public ShortcutQuery setShortcutIds(List<String> value) { ids = value; return this; }
    }

    public boolean host = true, packageEnabled = true, activityEnabled = true, revokeAfterRead;
    public String checkedPackage;
    public ComponentName checkedActivity;
    public ShortcutQuery query;
    public List<ShortcutInfo> rows = new ArrayList<>();
    public RuntimeException queryFailure, launchFailure;
    public ShortcutInfo launched;
    public int attempts;

    public boolean hasShortcutHostPermission() { return host; }

    public boolean isPackageEnabled(String pkg, UserHandle user) {
        assert Process.myUserHandle().equals(user);
        checkedPackage = pkg;
        return packageEnabled;
    }

    public boolean isActivityEnabled(ComponentName activity, UserHandle user) {
        assert Process.myUserHandle().equals(user);
        checkedActivity = activity;
        return activityEnabled;
    }

    public List<ShortcutInfo> getShortcuts(ShortcutQuery value, UserHandle user) {
        assert Process.myUserHandle().equals(user);
        query = value;
        if (queryFailure != null) throw queryFailure;
        if (revokeAfterRead) host = false;
        // Deliberately ignore filters so the client must verify every row.
        return rows;
    }

    public void startShortcut(ShortcutInfo info, Rect bounds, Bundle options) {
        attempts++;
        assert bounds == null && options == null;
        if (launchFailure != null) throw launchFailure;
        launched = info;
    }
}
