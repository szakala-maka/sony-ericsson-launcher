package dev.k770.nativeui.settings;

/** Host-only security boundary tests; never connect to Android or change workstation/device state. */
public final class SettingsPolicyTest {
    private static int assertions;
    private static void equal(Object expected, Object actual) {
        assertions++;
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    private static void rejected(Runnable action) {
        assertions++;
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Untrusted input was accepted");
    }
    public static void main(String[] args) {
        equal("system", SettingsPolicy.namespace("screen_brightness"));
        equal("secure", SettingsPolicy.namespace("lock_screen_lock_after_timeout"));
        equal("global", SettingsPolicy.namespace("auto_time_zone"));
        equal(1, SettingsPolicy.value("screen_brightness", "1"));
        equal(255, SettingsPolicy.value("screen_brightness", "255"));
        equal(15000, SettingsPolicy.value("screen_off_timeout", "15000"));
        equal(1800000, SettingsPolicy.value("screen_off_timeout", "1800000"));
        equal(0, SettingsPolicy.value("lock_screen_lock_after_timeout", "0"));
        equal(3, SettingsPolicy.value("user_rotation", "3"));
        for (String key : SettingsPolicy.KEYS) {
            equal(key.equals("auto_time") || key.equals("auto_time_zone") ? "global" : key.equals("lock_screen_lock_after_timeout") ? "secure" : "system", SettingsPolicy.namespace(key));
            for (String malicious : new String[]{null, "", "-1", "+1", "1.0", "NaN", "2147483648", "99999999999999999999999999", "1;reboot", "$(id)", "1\n0", " 1", "1 ", "\u00001", "\u0661"})
                rejected(() -> SettingsPolicy.value(key, malicious));
        }
        rejected(() -> SettingsPolicy.value("screen_brightness", "0"));
        rejected(() -> SettingsPolicy.value("screen_brightness", "256"));
        rejected(() -> SettingsPolicy.value("screen_off_timeout", "14999"));
        rejected(() -> SettingsPolicy.value("screen_off_timeout", "1800001"));
        rejected(() -> SettingsPolicy.value("auto_time", "2"));
        rejected(() -> SettingsPolicy.value("user_rotation", "4"));
        for (String bad : new String[]{null, "", "wifi_on", "adb_enabled", "install_non_market_apps", "enabled_accessibility_services", "screen_brightness;reboot", "screen_brightness\n", "../screen_brightness", "SCREEN_BRIGHTNESS"})
            rejected(() -> SettingsPolicy.namespace(bad));
        for (int i = 0; i < 2048; i++) {
            final String key = "unknown.setting." + i;
            rejected(() -> SettingsPolicy.namespace(key));
        }
        for (String radio : new String[]{"wifi", "bluetooth", "data", "airplane"}) equal(radio, SettingsPolicy.radio(radio));
        for (String bad : new String[]{null, "", "WiFi", "wifi enable", "wifi;reboot", "--user", "/system/bin/sh", "data\n"}) rejected(() -> SettingsPolicy.radio(bad));
        equal("Europe/Bucharest", SettingsPolicy.zone("Europe/Bucharest"));
        equal("UTC", SettingsPolicy.zone("UTC"));
        for (String bad : new String[]{null, "", "Unknown/Zone", "UTC;reboot", "--user", "../UTC", "UTC\n"}) rejected(() -> SettingsPolicy.zone(bad));
        equal(946684800000L, SettingsPolicy.clock(946684800000L));
        equal(4102444799999L, SettingsPolicy.clock(4102444799999L));
        rejected(() -> SettingsPolicy.clock(Long.MIN_VALUE));
        rejected(() -> SettingsPolicy.clock(946684799999L));
        rejected(() -> SettingsPolicy.clock(4102444800000L));
        rejected(() -> SettingsPolicy.clock(Long.MAX_VALUE));
        System.out.println("PASS " + assertions + " settings privilege-boundary assertions; no device operations");
    }
}
