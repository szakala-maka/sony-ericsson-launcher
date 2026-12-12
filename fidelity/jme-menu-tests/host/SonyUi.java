package dev.k770.nativeui;
import android.app.Activity;
import android.os.Bundle;
public final class SonyUi {
    public final Activity activity = new Activity();
    public int exits, drawers;
    public void invalidate() {}
    public void exit() { exits++; }
    public void open(String id, Bundle args) {
        if (!"AndroidAppsFromApplications".equals(id) || !args.isEmpty()) throw new AssertionError(id);
        drawers++;
    }
}
