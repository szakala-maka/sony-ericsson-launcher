package dev.k770.nativeui.media;

import android.content.SharedPreferences;

/**
 * Local station notes only. The combined 76.00–108.00 MHz range accommodates
 * Japanese and international FM stations without assuming a tuner or channel step.
 * All frequencies are integer hundredths of a MHz.
 */
final class RadioChannels {
    static final int SIZE = 20;
    private static final String PREFIX = "radio.channels.v1.";
    private static final Object LOCK = new Object();
    private final SharedPreferences prefs;

    RadioChannels(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    private static boolean inBand(int frequency) {
        return frequency >= 7600 && frequency <= 10800;
    }

    static int parse(String text) {
        if (text == null || text.length() < 3 || text.length() > 6 || text.charAt(0) == '0') {
            return -1;
        }
        int value = 0, separator = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                value = value * 10 + c - '0';
            } else if ((c == '.' || c == ',') && separator == -1 && (i == 2 || i == 3)) {
                separator = i;
            } else {
                return -1;
            }
        }
        if (separator >= 0) {
            int decimals = text.length() - separator - 1;
            if (decimals < 1 || decimals > 2) return -1;
            if (decimals == 1) value *= 10;
        } else if (value <= 1080) {
            // Compact tenths (760..1080) never overlap hundredths (7600..10800).
            value *= 10;
        }
        return inBand(value) ? value : -1;
    }

    static String format(int frequency) {
        if (!inBand(frequency)) return "";
        String tenths = frequency / 100 + "." + frequency / 10 % 10;
        return frequency % 10 == 0 ? tenths : tenths + frequency % 10;
    }

    static String digits(int frequency) {
        if (!inBand(frequency)) return "";
        return Integer.toString(frequency % 10 == 0 ? frequency / 10 : frequency);
    }

    private static boolean validName(String name) {
        if (name == null || name.length() > 32) return false;
        for (int i = 0; i < name.length();) {
            int code = name.codePointAt(i);
            if (Character.isISOControl(code) || Character.getType(code) == Character.SURROGATE) {
                return false;
            }
            i += Character.charCount(code);
        }
        return true;
    }

    int frequency(int index) {
        if (index < 0 || index >= SIZE) return 0;
        try {
            int value = prefs.getInt(PREFIX + index, 0);
            return inBand(value) ? value : 0;
        } catch (ClassCastException malformed) {
            return 0;
        }
    }

    String name(int index) {
        if (frequency(index) == 0) return "";
        try {
            String value = prefs.getString(PREFIX + index + ".name", "");
            return validName(value) ? value : "";
        } catch (ClassCastException malformed) {
            return "";
        }
    }

    int find(int frequency) {
        if (!inBand(frequency)) return -1;
        for (int i = 0; i < SIZE; i++) {
            if (frequency(i) == frequency) return i;
        }
        return -1;
    }

    int count() {
        int count = 0;
        for (int i = 0; i < SIZE; i++) {
            if (frequency(i) != 0) count++;
        }
        return count;
    }

    // Compare the actual fields, so a malformed preference never matches a read fallback.
    private boolean matches(int index, int expectedFrequency, String expectedName) {
        if (index < 0 || index >= SIZE || !validName(expectedName)) return false;
        if (expectedFrequency == 0 ? !expectedName.isEmpty() : !inBand(expectedFrequency)) return false;
        try {
            return prefs.getInt(PREFIX + index, 0) == expectedFrequency
                    && expectedName.equals(prefs.getString(PREFIX + index + ".name", ""));
        } catch (ClassCastException malformed) {
            return false;
        }
    }

    boolean put(int index, int expectedFrequency, String expectedName, int frequency, String name) {
        if (!inBand(frequency) || !validName(name)) return false;
        // Serialize the comparison, duplicate check and publication across notebook instances.
        synchronized (LOCK) {
            if (!matches(index, expectedFrequency, expectedName)) return false;
            int existing = find(frequency);
            if (existing != -1 && existing != index) return false;
            prefs.edit().putInt(PREFIX + index, frequency)
                    .putString(PREFIX + index + ".name", name).apply();
            return true;
        }
    }

    boolean delete(int index, int expectedFrequency, String expectedName) {
        synchronized (LOCK) {
            if (expectedFrequency == 0 || !matches(index, expectedFrequency, expectedName)) return false;
            prefs.edit().remove(PREFIX + index).remove(PREFIX + index + ".name").apply();
            return true;
        }
    }
}
