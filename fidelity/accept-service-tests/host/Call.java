package android.telecom;

import android.net.Uri;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public final class Call {
    public static final class Details {
        public final AtomicInteger replies = new AtomicInteger();
        public final CountDownLatch replied = new CountDownLatch(1);
        public boolean quiet, disconnected;
        public int direction, properties, presentation = 1;
        public final Uri handle;

        public Details(String raw) { handle = raw == null ? null : new Uri(raw); }
        public int getCallDirection() { return direction; }
        public int getCallProperties() { return properties; }
        public int getHandlePresentation() { return presentation; }
        public Uri getHandle() { return handle; }
    }
}
