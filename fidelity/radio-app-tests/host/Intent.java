package android.content;

public class Intent {
    public final String action;
    public String category, pkg;
    public ComponentName component;
    public Intent(String action) { this.action = action; }
    public Intent addCategory(String value) { category = value; return this; }
    public Intent setPackage(String value) { pkg = value; return this; }
    public Intent setComponent(ComponentName value) { component = value; return this; }
    public Intent addFlags(int flags) { return this; }
    public boolean launcher() {
        return "android.intent.action.MAIN".equals(action)
                && "android.intent.category.LAUNCHER".equals(category);
    }
}
