package android.content.pm;

public class ActivityInfo {
    public String name, packageName, permission;
    public boolean enabled = true, exported = true;
    public ApplicationInfo applicationInfo = new ApplicationInfo();
}
