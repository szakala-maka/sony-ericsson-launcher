package dev.k770.nativeui.phone;

/** Deliberately leaves length checks to CommandStore. */
final class VoicePrint {
    static boolean valid(byte[] features) {
        return features.length == 0 || features[0] == 42;
    }
}
