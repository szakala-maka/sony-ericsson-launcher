package dev.k770.nativeui;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static dev.k770.nativeui.KeypadLetters.group;
import static dev.k770.nativeui.KeypadLetters.signature;

public final class KeypadLettersTest {
    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected [" + expected + "], got [" + actual + "]");
    }

    public static void main(String[] args) throws Exception {
        equal("+0", group(0, 0, false));
        equal(".,-?!'@:;/()1", group(0, 1, true));
        equal("abc2", group(0, 2, false));
        equal("PQRS7", group(0, 7, true));
        equal("43556", signature(0, "Hello"));
        equal("ghıiğî4", group(1, 4, false));
        equal("GHIİĞÎ4", group(1, 4, true));
        equal("4444", signature(1, "Iiİı"));
        equal("47826285", signature(1, "İstanbul"));
        equal("564236", signature(2, "Привет"));
        equal("деёжз3", group(2, 3, false));
        equal("86233", signature(3, "مرحبا"));
        equal("0123456789", signature(3, "٠١٢٣٤٥٦٧٨٩"));
        equal("4442", signature(4, "Київ"));
        equal("234", signature(4, "ҐєЇ"));
        equal("abcåäæàç2Γ", group(5, 2, false));
        equal("PQRSß7ΠΣ", group(5, 7, true));
        equal("0123456789", signature(6, "0123456789"));
        equal("", signature(6, "a"));
        equal("", signature(0, "a b"));
        equal("", signature(0, "a\uD83D\uDE00b"));
        equal("", signature(1, "\uD800"));
        equal("", signature(2, "Ї"));
        equal("", signature(0, null));
        equal("", signature(0, ""));
        equal("", signature(-1, "a"));
        equal("", signature(7, "0"));
        equal("", group(-1, 2, false));
        equal("", group(7, 2, true));
        equal("", group(0, -1, false));
        equal("", group(0, 10, true));

        BufferedReader main = args.length == 1 && args[0].equals("--main")
                ? new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)) : null;
        for (int mode = 0; mode < 7; mode++) {
            for (int digit = 0; digit < 10; digit++) {
                String lower = group(mode, digit, false);
                String upper = group(mode, digit, true);
                if (main != null) equal(upper, main.readLine());
                if (lower.length() != upper.length() || lower.isEmpty()) throw new AssertionError("Invalid cycle");
                if (mode == 3) equal(lower, upper);
                if (mode == 6) equal(String.valueOf(digit), lower);
                String both = lower + upper;
                for (int i = 0; i < both.length(); i++) {
                    if (Character.isSurrogate(both.charAt(i))) throw new AssertionError("Surrogate tap");
                    equal(String.valueOf(digit), signature(mode, both.substring(i, i + 1)));
                }
            }
        }
        if (main != null && main.readLine() != null) throw new AssertionError("Unexpected group");
        System.out.println("PASS keypad letters, 70 groups in both cases" + (main == null ? "" : " and MAIN replay"));
    }
}
