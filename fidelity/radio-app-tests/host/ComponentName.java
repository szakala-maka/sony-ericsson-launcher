package android.content;

public class ComponentName {
    private final String pkg, name;
    public ComponentName(String pkg, String name) { this.pkg = pkg; this.name = name; }
    public String getPackageName() { return pkg; }
    public String flattenToString() { return pkg + "/" + name; }
}
