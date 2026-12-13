package android.content;
public final class Intent {
    public final Class<?> target;
    public String suite;
    public String action, data;
    public Intent(String action, android.net.Uri data) {
        target = null;
        this.action = action;
        this.data = data.toString();
    }
    public Intent(Context context, Class<?> target) { this.target = target; }
    public Intent putExtra(String key, String value) {
        if (!key.equals("suite")) throw new AssertionError(key);
        suite = value;
        return this;
    }
}
