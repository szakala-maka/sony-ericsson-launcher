package dev.k770.nativeui.organizer;

import android.media.AudioManager;

/** Android persists channel sounds. Keep this set bounded and its IDs stable across edits. */
enum AlarmTone {
    DEFAULT("", "", "Organizer alarms"),
    WONDERFUL("Wonderful alarm.m4a", "alarm_wonderful", "Wonderful alarm"),
    SONY("Sony Ericsson.mid", "alarm_sony_ericsson", "Sony Ericsson"),
    MUSIC_DJ("MusicDJ demo.mid", "alarm_musicdj_demo", "MusicDJ demo"),
    REMINDER("reminder.3gp", "alarm_reminder", "Reminder"),
    TIMER("timer.3gp", "alarm_timer", "Timer"),
    CLIMB_MESSAGE("Climb message.m4a", "alarm_climb_message", "Climb message"),
    DROPS_MESSAGE("Drops message.m4a", "alarm_drops_message", "Drops message"),
    BLESS_YOU("Bless you.amr", "alarm_bless_you", "Bless you"),
    GOAL("Goal.amr", "alarm_goal", "Goal"),
    HEY_BEAUTIFUL("Hey beautiful.amr", "alarm_hey_beautiful", "Hey beautiful"),
    JACKPOT("Jackpot.amr", "alarm_jackpot", "Jackpot"),
    STOP("Stop.amr", "alarm_stop", "Stop"),
    VIBRATE("", "vibrate", "Vibrate only"),
    SILENT("", "silent", "Silent");

    static final String BASE_CHANNEL = "sony-organizer-alarms-v1";
    final String filename;
    final String channelName;
    private final String key;

    AlarmTone(String filename, String key, String name) {
        this.filename = filename;
        this.key = key;
        this.channelName = key.isEmpty() ? name : "Alarm · " + name;
    }

    static AlarmTone forSignal(String signal) {
        for (AlarmTone tone : values()) {
            if (!tone.filename.isEmpty() && tone.filename.equals(signal)) return tone;
        }
        return DEFAULT;
    }

    AlarmTone inMode(boolean soundInSilent, int ringerMode) {
        if (soundInSilent || ringerMode == AudioManager.RINGER_MODE_NORMAL) return this;
        return ringerMode == AudioManager.RINGER_MODE_VIBRATE ? VIBRATE : SILENT;
    }

    String channelId() {
        return this == DEFAULT ? BASE_CHANNEL : BASE_CHANNEL + "-" + key;
    }

    boolean muted() {
        return this == SILENT || this == VIBRATE;
    }

    // Use resource names, since integer IDs can change when a new APK is installed.
    String resourceUri(String packageName) {
        return filename.isEmpty() ? null : "android.resource://" + packageName + "/raw/" + key;
    }
}
