package dev.k770.nativeui.media;

/** Synthetic prints let storage tests exercise every length independently of the audio codec. */
final class SongPrint {
    static boolean valid(byte[] print) {
        return print.length > 0 && print[0] == 42;
    }
}
