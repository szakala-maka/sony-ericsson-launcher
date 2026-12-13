package dev.k770.nativeui.activity;

import android.content.Context;
import android.content.SharedPreferences;

/** Isolate the settings contract from the shell renderer. */
final class SonyEventsApp {
    static SharedPreferences prefs(Context context){
        return context.getSharedPreferences("sony-activity-v1",0);
    }
}
