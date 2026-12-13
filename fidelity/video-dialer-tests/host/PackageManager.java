package android.content.pm;

import android.content.Intent;
import java.util.ArrayList;
import java.util.List;

public class PackageManager {
    public final List<ResolveInfo> matches = new ArrayList<>();
    public boolean denied;
    public String lastNumber;

    public List<ResolveInfo> queryIntentActivities(Intent intent, int flags) {
        assert flags == (0x10000 | 0x100000);
        assert "android.intent.action.DIAL".equals(intent.action);
        assert "tel".equals(intent.data.scheme);
        assert intent.component == null;
        lastNumber = intent.data.part;
        if (denied) throw new SecurityException();
        // Return even unrelated entries to exercise the helper's independent checks.
        return matches;
    }
}
