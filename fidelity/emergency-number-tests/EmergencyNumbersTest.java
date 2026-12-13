package dev.k770.nativeui.phone;

import android.content.Context;
import android.os.Build;
import android.telephony.emergency.EmergencyNumber;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class EmergencyNumbersTest {
    public static void main(String[] args) throws IOException {
        access();
        snapshot();
        failures();
        limits();
        System.out.println("PASS EmergencyNumbers access, snapshots, malformed data, failures and limits");
    }

    private static void access() throws IOException {
        Context context = new Context();
        Build.VERSION.SDK_INT = 28;
        reject(context);
        check(context.checks == 0 && context.lookups == 0, "API gate before Android access");
        Build.VERSION.SDK_INT = 29;
        context.granted = false;
        reject(context);
        check(context.checks == 1 && context.lookups == 0, "permission gate before service");
        context.granted = true;
        context.phone.lists.put(7, Collections.singletonList(new EmergencyNumber("0042")));
        check(EmergencyNumbers.read(context).equals(Collections.singletonList("0042")), "API 29");
        check(context.checks == 2 && context.lookups == 1 && context.phone.reads == 1, "single query");
        Build.VERSION.SDK_INT = 35;
    }

    private static void snapshot() throws IOException {
        Context context = new Context();
        check(EmergencyNumbers.read(context).isEmpty(), "empty map without fallback");
        context.phone.lists.put(8, Collections.emptyList());
        check(EmergencyNumbers.read(context).isEmpty(), "empty group");
        EmergencyNumber first = new EmergencyNumber("050");
        context.phone.lists.put(9, Arrays.asList(first, first, new EmergencyNumber("50")));
        context.phone.lists.put(1, Arrays.asList(new EmergencyNumber("050"), new EmergencyNumber("3")));
        List<String> result = EmergencyNumbers.read(context);
        context.phone.lists.clear();
        check(result.equals(Arrays.asList("050", "50", "3")), "unique in encounter order");
        check(EmergencyNumbers.read(context).isEmpty(), "fresh read");
    }

    private static void failures() {
        reject(null);
        Context context = new Context();
        context.phone = null;
        reject(context);
        context = new Context();
        context.phone.failure = new SecurityException("private");
        reject(context);
        context.phone.failure = new UnsupportedOperationException("private");
        reject(context);
        context.phone.failure = new IllegalStateException("private");
        reject(context);
        context.phone.failure = null;
        context.phone.lists.put(1, Collections.singletonList(new EmergencyNumber("0042")));
        context.phone.lists.put(2, null);
        reject(context);
        context.phone.lists.put(2, Collections.singletonList(null));
        reject(context);
        for (String invalid : new String[]{null, "", " ", " 123", "123\n", "12-3", "12,3", "1;2",
                "12a", "*123#", "+123", "\u0661", "\u202e12", "1234567890123456"}) {
            context.phone.lists.put(2, Collections.singletonList(new EmergencyNumber(invalid)));
            reject(context);
        }
        context.phone.lists = null;
        reject(context);
    }

    private static void limits() throws IOException {
        Context context = new Context();
        for (int i = 0; i < 16; i++) context.phone.lists.put(i, Collections.emptyList());
        EmergencyNumber repeated = new EmergencyNumber("123456789012345");
        context.phone.lists.put(0, Collections.nCopies(256, repeated));
        check(EmergencyNumbers.read(context).size() == 1, "inclusive entry and group bounds");
        context.phone.lists.put(16, Collections.emptyList());
        reject(context);
        context.phone.lists.remove(16);
        context.phone.lists.put(1, Collections.singletonList(repeated));
        reject(context);
        context.phone.lists.clear();
        List<EmergencyNumber> rows = new ArrayList<>();
        context.phone.lists.put(0, rows);
        for (int i = 0; i < 64; i++) rows.add(new EmergencyNumber(Integer.toString(i)));
        check(EmergencyNumbers.read(context).size() == 64, "inclusive unique bound");
        rows.add(new EmergencyNumber("64"));
        reject(context);
    }

    private static void reject(Context context) {
        try {
            EmergencyNumbers.read(context);
            throw new AssertionError("Expected IOException");
        } catch (IOException expected) {
            check(expected.getCause() == null && "Emergency numbers unavailable.".equals(expected.getMessage()),
                    "generic error without provider details");
        }
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}
