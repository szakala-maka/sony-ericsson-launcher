package android.content.pm;

public class ResolveInfo {
    public final ActivityInfo activityInfo = new ActivityInfo();
    public String label;
    public boolean launcher = true;
    public CharSequence loadLabel(PackageManager pm) { return label; }
}
