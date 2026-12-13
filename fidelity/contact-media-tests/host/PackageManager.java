package android.content.pm;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
public final class PackageManager {
    public final List<ResolveInfo> matches=new ArrayList<>();
    public List<ResolveInfo> queryIntentActivities(Intent intent,int flags){
        assert flags==(0x00010000|0x00100000); // MATCH_DEFAULT_ONLY | MATCH_SYSTEM_ONLY
        assert "android.intent.action.EDIT".equals(intent.action);
        assert "vnd.android.cursor.item/contact".equals(intent.type);
        return matches;
    }
}
