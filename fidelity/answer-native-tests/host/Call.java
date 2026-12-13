package android.telecom;

public final class Call {
    public static final int STATE_RINGING = 2;
    public int state = STATE_RINGING;
    public Details details = new Details();
    public Details getDetails() { return details; }
    public int getState() { return state; }
    public static final class Details {
        public int handle = TelecomManager.PRESENTATION_ALLOWED, display;
        public int getHandlePresentation() { return handle; }
        public int getCallerDisplayNamePresentation() { return display; }
    }
}
