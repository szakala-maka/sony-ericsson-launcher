package dev.k770.nativeui.counters;

import android.os.CancellationSignal;

interface CounterSource {
    boolean granted(boolean calls);
    void request(boolean calls, int requestCode);
    CounterTotals read(boolean calls, CancellationSignal signal);
    void reset(CounterTotals.Reset target, long now);
}
