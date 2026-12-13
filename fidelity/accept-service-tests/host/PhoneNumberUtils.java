package android.telephony;

import android.os.Build;

/** Just enough to exercise country forwarding and SDK dispatch for the US fixtures. */
public final class PhoneNumberUtils {
    public static boolean broken;

    public static String formatNumberToE164(String number, String region) {
        if (broken) throw new IllegalStateException();
        if (number.startsWith("+")) return number;
        return "US".equals(region) && number.length() == 10 ? "+1" + number : null;
    }

    public static boolean areSamePhoneNumber(String first, String second, String region) {
        if (Build.VERSION.SDK_INT < 31) throw new NoSuchMethodError();
        String a = formatNumberToE164(first, region);
        return a != null && a.equals(formatNumberToE164(second, region));
    }
}
