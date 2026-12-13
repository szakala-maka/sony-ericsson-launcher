package android.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

public class Activity extends Context {
    public final PackageManager pm = new PackageManager();
    public Intent last;
    public boolean failStart;
    public int starts;

    public String getPackageName() { return "shell"; }
    public PackageManager getPackageManager() { return pm; }
    public void startActivity(Intent intent) {
        if (failStart) throw new IllegalStateException();
        starts++;
        last = intent;
    }
}
