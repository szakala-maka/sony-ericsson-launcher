package dev.k770.nativeui.activity;

import android.content.Context;

public final class RecentApps {
    public static String last;
    public static void record(Context context, String component) { last = component; }
}
