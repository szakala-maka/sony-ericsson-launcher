package android.telephony;

public class PhoneNumberUtils {
    public static boolean denied;
    public static boolean isEmergencyNumber(String value) {
        if (denied) throw new IllegalStateException();
        return "999".equals(value);
    }
}
