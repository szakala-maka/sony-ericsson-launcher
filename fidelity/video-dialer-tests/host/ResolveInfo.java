package android.content.pm;

public class ResolveInfo {
    public ActivityInfo activityInfo = new ActivityInfo();
    public ResolveInfo(String pkg, String name) {
        activityInfo.packageName = activityInfo.applicationInfo.packageName = pkg;
        activityInfo.name = name;
    }
}
