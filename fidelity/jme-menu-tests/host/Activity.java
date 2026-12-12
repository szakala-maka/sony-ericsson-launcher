package android.app;
import android.content.Intent;
public class Activity extends android.content.Context {
    public int launches;
    public Intent last;
    public void startActivity(Intent intent) { launches++; last = intent; }
}
