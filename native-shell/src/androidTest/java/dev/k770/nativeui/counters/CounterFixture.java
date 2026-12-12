package dev.k770.nativeui.counters;
import android.os.CancellationSignal;
import java.util.ArrayList;
import java.util.List;

/** Isolated fixture. Populate before resume. Never requests Android access or writes preferences. */
public final class CounterFixture implements CounterSource {
    public SonyCountersApp create(dev.k770.nativeui.SonyUi ui){return new SonyCountersApp(ui,this);}
    public boolean granted = true, fail;
    public int requests, lastRequest;
    private long totalSince, outgoingSince, messagesSince;
    private final List<long[]> calls = new ArrayList<>(), messages = new ArrayList<>();

    public void addCall(long millis, boolean outgoing, long seconds) {
        calls.add(new long[]{millis, outgoing ? 1 : 0, seconds});
    }

    public void addMessage(long millis, boolean mms) {
        messages.add(new long[]{millis, mms ? 1 : 0});
    }

    @Override public boolean granted(boolean calls) { return granted; }
    @Override public void request(boolean calls, int requestCode) {
        requests++;
        lastRequest = requestCode;
    }

    @Override public CounterTotals read(boolean readCalls, CancellationSignal signal) {
        if (fail) throw new IllegalStateException();
        CounterTotals result = new CounterTotals(totalSince, outgoingSince);
        if (readCalls) {
            calls.sort((a, b) -> Long.compare(b[0], a[0]));
            for (long[] row : calls) {
                signal.throwIfCanceled();
                if (!result.call(row[0], row[1] == 1, row[2])) break;
            }
        } else {
            for (long[] row : messages) {
                signal.throwIfCanceled();
                boolean mms = row[1] == 1;
                if (mms ? row[0] / 1000 > messagesSince / 1000 : row[0] > messagesSince)
                    result.message(mms);
            }
        }
        return result;
    }

    @Override public void reset(CounterTotals.Reset target, long now) {
        switch (target) {
            case TOTAL: totalSince = now; break;
            case OUTGOING: outgoingSince = now; break;
            case MESSAGES: messagesSince = now; break;
        }
    }
}
