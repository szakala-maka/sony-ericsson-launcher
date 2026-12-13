package android.provider;

import android.net.Uri;

public final class SimPhonebookContract {
    public static final class ElementaryFiles {
        public static final Uri CONTENT_URI = new Uri(-1, -1);
    }
    public static final class SimRecords {
        public static Uri getContentUri(int subscription, int type) {
            return new Uri(subscription, type);
        }
    }
}
