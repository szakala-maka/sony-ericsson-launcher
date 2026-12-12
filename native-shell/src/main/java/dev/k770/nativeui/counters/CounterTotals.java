package dev.k770.nativeui.counters;

import java.util.Locale;

/** Aggregates newest-first history without retaining provider rows. All cutoffs are exclusive. */
final class CounterTotals {
    static final int LIMIT = 5000;
    enum Reset { TOTAL, OUTGOING, MESSAGES }

    private final long totalSince, outgoingSince;
    private int calls;
    long last, total, outgoing;
    int sms, mms;
    boolean limited;

    CounterTotals(long totalSince, long outgoingSince) {
        this.totalSince = totalSince;
        this.outgoingSince = outgoingSince;
    }

    // The extra row only establishes truncation. Never clear Last call on a timer reset.
    boolean call(long date, boolean dialled, long seconds) {
        if (calls == LIMIT) {
            limited = true;
            return false;
        }
        seconds = Math.max(0, seconds);
        if (calls++ == 0) last = seconds;
        if (date > totalSince) total = Math.addExact(total, seconds);
        if (dialled && date > outgoingSince) outgoing = Math.addExact(outgoing, seconds);
        return true;
    }

    boolean message(boolean multimedia) {
        if ((multimedia ? mms : sms) == LIMIT) {
            limited = true;
            return false;
        }
        if (multimedia) mms++;
        else sms++;
        return true;
    }

    static String duration(long seconds) {
        return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
