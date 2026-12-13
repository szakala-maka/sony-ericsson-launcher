package android.telecom;

import android.content.Context;

public abstract class CallScreeningService extends Context {
    public abstract void onScreenCall(Call.Details details);
    public void onDestroy() {}

    public final void respondToCall(Call.Details details, CallResponse response) {
        details.quiet = response.quiet;
        details.replies.incrementAndGet();
        details.replied.countDown();
        if (details.disconnected) throw new IllegalStateException();
    }

    // Any other response setter in the production bytecode would fail to link.
    public static final class CallResponse {
        private boolean quiet;
        public static final class Builder {
            private final CallResponse result = new CallResponse();
            public Builder setSilenceCall(boolean quiet) {
                if (!quiet) throw new AssertionError();
                result.quiet = true;
                return this;
            }
            public CallResponse build() { return result; }
        }
    }
}
