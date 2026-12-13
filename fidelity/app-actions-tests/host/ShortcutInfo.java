package android.content.pm;

import android.content.ComponentName;
import android.os.Process;
import android.os.UserHandle;

public final class ShortcutInfo {
    public String id, pkg;
    public CharSequence label, detail;
    public int rank;
    public boolean dynamic, manifest, pinned, enabled = true;
    public ComponentName activity;
    public UserHandle user = Process.myUserHandle();

    public ShortcutInfo(ComponentName activity, String id, String label, int rank) {
        this.activity = activity;
        this.pkg = activity.getPackageName();
        this.id = id;
        this.label = label;
        this.rank = rank;
    }

    public String getId() { return id; }
    public String getPackage() { return pkg; }
    public ComponentName getActivity() { return activity; }
    public UserHandle getUserHandle() { return user; }
    public CharSequence getShortLabel() { return label; }
    public CharSequence getLongLabel() { return detail; }
    public int getRank() { return rank; }
    public boolean isDynamic() { return dynamic; }
    public boolean isDeclaredInManifest() { return manifest; }
    public boolean isPinned() { return pinned; }
    public boolean isEnabled() { return enabled; }
}
