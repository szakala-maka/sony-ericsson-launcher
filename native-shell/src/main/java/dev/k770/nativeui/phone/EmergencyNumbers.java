package dev.k770.nativeui.phone;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.TelephonyManager;
import android.telephony.emergency.EmergencyNumber;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Display-only snapshot of Android's emergency number lists. Read on a worker thread. */
final class EmergencyNumbers {
    private static final int MAX_GROUPS = 16;
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_NUMBERS = 64;
    private static final int MAX_DIGITS = 15;
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    private EmergencyNumbers() {}

    static List<String> read(Context context) throws IOException {
        if (Build.VERSION.SDK_INT < 29 || context == null) throw unavailable();
        try {
            if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    != PackageManager.PERMISSION_GRANTED) throw unavailable();
            TelephonyManager phone = context.getSystemService(TelephonyManager.class);
            if (phone == null) throw unavailable();
            Map<Integer, List<EmergencyNumber>> lists = phone.getEmergencyNumberList();
            if (lists == null) throw unavailable();

            // Ignore subscription keys. Bound work even when every entry is a duplicate.
            LinkedHashSet<String> numbers = new LinkedHashSet<>();
            int groups = 0, entries = 0;
            for (List<EmergencyNumber> list : lists.values()) {
                if (list == null || ++groups > MAX_GROUPS) throw unavailable();
                for (EmergencyNumber entry : list) {
                    if (entry == null || ++entries > MAX_ENTRIES) throw unavailable();
                    String number = entry.getNumber();
                    if (number == null || number.isEmpty() || number.length() > MAX_DIGITS
                            || !DIGITS.matcher(number).matches()) throw unavailable();
                    numbers.add(number);
                    if (numbers.size() > MAX_NUMBERS) throw unavailable();
                }
            }
            return new ArrayList<>(numbers);
        } catch (RuntimeException failure) {
            // Permission can change during the read. Keep provider details out of the UI.
            throw unavailable();
        }
    }

    private static IOException unavailable() {
        return new IOException("Emergency numbers unavailable.");
    }
}
