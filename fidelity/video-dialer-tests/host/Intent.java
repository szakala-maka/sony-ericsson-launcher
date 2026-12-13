package android.content;

import android.net.Uri;
import java.util.HashMap;
import java.util.Map;

public class Intent {
    public final String action;
    public final Uri data;
    public String pkg;
    public ComponentName component;
    public final Map<String, Integer> extras = new HashMap<>();

    public Intent(String action, Uri data) { this.action = action; this.data = data; }
    public Intent setPackage(String value) { pkg = value; return this; }
    public Intent setComponent(ComponentName value) { component = value; return this; }
    public Intent putExtra(String key, int value) { extras.put(key, value); return this; }
}
