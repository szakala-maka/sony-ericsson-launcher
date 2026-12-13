package android.telephony;

import java.util.function.Predicate;

public final class TelephonyManager {
    public String iso = "us";
    public Predicate<String> emergency = number -> false;
    public boolean isEmergencyNumber(String number) { return emergency.test(number); }
    public String getNetworkCountryIso() { return iso; }
}
