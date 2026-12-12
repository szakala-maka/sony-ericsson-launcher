package android.provider;
import android.net.Uri;
public final class Telephony {
    public static class Sms {
        public static final String DATE = "date";
        public static class Sent { public static final Uri CONTENT_URI = new Uri("sms/sent"); }
    }
    public static class Mms {
        public static final String DATE = "date", MESSAGE_TYPE = "m_type";
        public static class Sent { public static final Uri CONTENT_URI = new Uri("mms/sent"); }
    }
}
