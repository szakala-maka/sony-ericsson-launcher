package android.content;
import android.media.AudioManager;
import android.net.ConnectivityManager;
public final class Context {
    public AudioManager audio = new AudioManager();
    public ConnectivityManager network = new ConnectivityManager();
    public Intent battery = new Intent();
    public boolean denied;
    public <T> T getSystemService(Class<T> type) {
        if (denied) throw new SecurityException();
        if (type == AudioManager.class) return type.cast(audio);
        if (type == ConnectivityManager.class) return type.cast(network);
        throw new AssertionError(type);
    }
    public Intent registerReceiver(Object receiver, IntentFilter filter) {
        if (receiver != null) throw new AssertionError("Unexpected receiver");
        if (denied) throw new SecurityException();
        return battery;
    }
}
