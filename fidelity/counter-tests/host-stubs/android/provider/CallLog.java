package android.provider;
import android.net.Uri;
public final class CallLog {
    public static final class Calls {
        public static final Uri CONTENT_URI = new Uri("calls");
        public static final String DATE = "date", TYPE = "type", DURATION = "duration", LIMIT_PARAM_KEY = "limit";
        public static final int INCOMING_TYPE = 1, OUTGOING_TYPE = 2;
    }
}
