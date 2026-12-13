package android.media;

public final class AudioAttributes {
    public static final int USAGE_NOTIFICATION_RINGTONE = 6, CONTENT_TYPE_SPEECH = 1;
    public static final class Builder {
        public Builder setUsage(int usage) { assert usage == USAGE_NOTIFICATION_RINGTONE; return this; }
        public Builder setContentType(int type) { assert type == CONTENT_TYPE_SPEECH; return this; }
        public AudioAttributes build() { return new AudioAttributes(); }
    }
}
