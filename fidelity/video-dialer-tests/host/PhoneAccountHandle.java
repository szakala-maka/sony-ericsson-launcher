package android.telecom;

public class PhoneAccountHandle {
    final PhoneAccount account;
    public PhoneAccountHandle(PhoneAccount value) { account = value; }
    @Override public String toString() { throw new AssertionError("Account identifier read"); }
}
