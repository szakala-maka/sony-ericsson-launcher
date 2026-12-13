package dev.k770.nativeui.messages;

import android.content.Context;
import android.content.SharedPreferences;

/** Private app preferences. This class never reads or changes a SIM/carrier SMSC. */
final class MessageSettings {
    private final SharedPreferences preferences;
    MessageSettings(Context context) { this(context.getSharedPreferences("sony_messages",Context.MODE_PRIVATE)); }
    MessageSettings(SharedPreferences preferences) { this.preferences=preferences; }
    boolean reports() { return preferences.getBoolean("settings.delivery_reports",true); }
    boolean alerts() { return preferences.getBoolean("settings.incoming_alerts",true); }
    int tone() { return MessageTones.lookup(preferences.getString("settings.message_tone","")); }
    int choice() { return alerts()?tone():MessageTones.OFF; }
    void choice(int row) {
        if(row==MessageTones.OFF){alerts(false);return;}
        store(preferences.edit().putString("settings.message_tone",MessageTones.name(row))
                .putBoolean("settings.incoming_alerts",true));
    }
    String serviceCentre() { return preferences.getString("settings.service_centre",""); }
    String voicemail() { return preferences.getString("settings.voicemail",""); }
    MessageDispatchPolicy dispatchPolicy() { return new MessageDispatchPolicy(reports(),serviceCentre()); }
    void reports(boolean value) { store(preferences.edit().putBoolean("settings.delivery_reports",value)); }
    void alerts(boolean value) { store(preferences.edit().putBoolean("settings.incoming_alerts",value)); }
    void serviceCentre(String value) { String number=MessageSettingsPolicy.serviceCentre(value); store(preferences.edit().putString("settings.service_centre",number==null?"":number)); }
    void voicemail(String value) { String number=MessageSettingsPolicy.voicemail(value); store(preferences.edit().putString("settings.voicemail",number==null?"":number)); }
    private static void store(SharedPreferences.Editor editor) {
        if(!editor.commit())throw new IllegalStateException("Could not save the setting. Check device storage.");
    }
}
