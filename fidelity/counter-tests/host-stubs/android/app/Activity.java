package android.app;
import android.content.*;
import java.util.concurrent.*;
public final class Activity extends Context {
    public final SharedPreferences prefs = new SharedPreferences();
    public final ContentResolver resolver = new ContentResolver();
    public final BlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    public String requested, allowed;
    public int code;
    public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
    public ContentResolver getContentResolver() { return resolver; }
    public int checkSelfPermission(String value) { return value.equals(allowed) ? 0 : -1; }
    public void requestPermissions(String[] names, int request) {
        assert names.length == 1;
        requested = names[0];
        code = request;
    }
    public void runOnUiThread(Runnable task) { main.add(task); }
}
