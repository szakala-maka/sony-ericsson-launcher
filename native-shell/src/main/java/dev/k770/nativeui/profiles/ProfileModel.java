package dev.k770.nativeui.profiles;

import java.util.Arrays;

/** Local Sony profile identities with explicitly Android-adapted sound values. */
public final class ProfileModel {
    public static final int COUNT = 7, UNKNOWN = -1, MAX_NAME = 40;
    private static final String[] NAMES = {"Normal", "Meeting", "In car", "Outdoors", "Handsfree", "Home", "Office"};
    // Exact English LNG slots; list ordering comes from the original observed profile list.
    public static final int[] NAME_SLOTS = {39, 3475, 2811, 5469, 3587, 2308, 5377};
    private ProfileModel() {}
    public static String originalName(int id) { checkId(id); return NAMES[id]; }
    public static void checkId(int id) { if (id < 0 || id >= COUNT) throw new IllegalArgumentException("Unknown profile"); }
    public static String name(int id, String input) {
        checkId(id);
        if (input == null || input.trim().isEmpty() || input.length() > MAX_NAME)
            throw new IllegalArgumentException("Use a profile name of 1 to 40 characters.");
        String value = input.trim();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || Character.isSurrogate(c) &&
                (!Character.isHighSurrogate(c) || i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(++i))))
                throw new IllegalArgumentException("Use a single-line profile name.");
        }
        if (id == 0 && !NAMES[0].equals(value)) throw new IllegalArgumentException("The Normal profile name cannot be changed.");
        return value;
    }
    public static final class Values {
        public final int mode, volume, vibration;
        public Values(int mode, int volume, int vibration) {
            if (mode < 0 || mode > 2 || volume < 0 || volume > 10000 || vibration < UNKNOWN || vibration > 1)
                throw new IllegalArgumentException("Invalid Android profile values");
            this.mode = mode; this.volume = volume; this.vibration = vibration;
        }
        public Values mode(int value) { return new Values(value, volume, vibration); }
        public Values volume(int value) { return new Values(mode, value, vibration); }
        public Values vibration(int value) { return new Values(mode, volume, value); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Values)) return false;
            Values v = (Values) other; return mode == v.mode && volume == v.volume && vibration == v.vibration;
        }
        @Override public int hashCode() { return (mode * 10001 + volume) * 3 + vibration; }
        public boolean matches(Values observed) {
            return mode == observed.mode && volume == observed.volume && (vibration == UNKNOWN || vibration == observed.vibration);
        }
    }
    public static final class Profile {
        public final int id;
        public final String name;
        public final Values values;
        public Profile(int id, String name, Values values) {
            this.id = id; this.name = ProfileModel.name(id, name);
            if (values == null) throw new IllegalArgumentException("Missing profile values");
            this.values = values;
        }
        public Profile rename(String value) { return new Profile(id, value, values); }
        public Profile values(Values value) { return new Profile(id, name, value); }
    }
    public static final class Catalog {
        public final Values baseline;
        public final long baselineTime;
        public final int lastApplied;
        private final Profile[] profiles;
        public Catalog(Values baseline, long baselineTime, Profile[] profiles, int lastApplied) {
            if (baseline == null || baselineTime < 0 || profiles == null || profiles.length != COUNT || lastApplied < -1 || lastApplied >= COUNT)
                throw new IllegalArgumentException("Invalid profile catalog");
            this.baseline = baseline; this.baselineTime = baselineTime; this.lastApplied = lastApplied;
            this.profiles = profiles.clone();
            for (int i = 0; i < COUNT; i++) if (this.profiles[i] == null || this.profiles[i].id != i)
                throw new IllegalArgumentException("Invalid profile ordering");
        }
        public static Catalog initial(Values baseline, long capturedAt) {
            Profile[] profiles = new Profile[COUNT];
            for (int i = 0; i < COUNT; i++) profiles[i] = new Profile(i, originalName(i), baseline);
            return new Catalog(baseline, capturedAt, profiles, -1);
        }
        public Profile profile(int id) { checkId(id); return profiles[id]; }
        public Catalog replace(Profile value) {
            Profile[] next = profiles.clone(); next[value.id] = value;
            return new Catalog(baseline, baselineTime, next, value.id == lastApplied ? -1 : lastApplied);
        }
        public Catalog applied(int id) { checkId(id); return new Catalog(baseline, baselineTime, profiles, id); }
        public Catalog reset() { return initial(baseline, baselineTime); }
        public Catalog clearApplied() { return new Catalog(baseline, baselineTime, profiles, -1); }
        public java.util.List<Profile> profiles() { return java.util.Collections.unmodifiableList(Arrays.asList(profiles.clone())); }
    }
    public static String modeName(int mode) { return mode == 2 ? "Sound" : mode == 1 ? "Vibrate" : "Silent"; }
    public static String describe(Values values) {
        return "Ringer: " + modeName(values.mode) + "\nRing volume: " + values.volume +
            " (Android steps)\nCall vibration: " + (values.vibration < 0 ? "Not reported; leave unchanged" : values.vibration == 1 ? "On" : "Off");
    }
}
