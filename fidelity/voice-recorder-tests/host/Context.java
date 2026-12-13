package android.content;

import android.os.Looper;
import java.io.File;

public class Context {
    public File cache;
    public Context getApplicationContext() { return this; }
    public File getCacheDir() {
        Looper.requireWorker();
        return cache;
    }
}
