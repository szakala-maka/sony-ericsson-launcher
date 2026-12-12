package dev.k770.nativeui.settings;

public final class SonyClock {
    public static String date(Object context, long millis) { return "date" + millis; }
    public static String time(Object context, long millis, boolean suffix) { return "time" + millis; }
}
