package dev.k770.nativeui.messages;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class MailNumbersTest {
    private static int checks;

    private static void equal(Object expected, Object actual, String input) {
        checks++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(input + " expected " + expected + " but got " + actual);
        }
    }

    private static void find(String sender, String text, String... numbers) {
        equal(Arrays.asList(numbers), MailNumbers.find(sender, text), text);
    }

    private static String repeat(char c, int length) {
        char[] result = new char[length];
        Arrays.fill(result, c);
        return new String(result);
    }

    public static void main(String[] args) {
        equal("112", MailNumbers.address(" 112 "), "short address");
        equal("+12025550123", MailNumbers.address(" +1 (202) 555-0123 "), "formatted");
        equal("02079460000", MailNumbers.address("(020) 7946.0000"), "trunk prefix");
        equal("+123456789012345", MailNumbers.address("+123456789012345"), "maximum");
        for (String invalid : new String[]{null, "", "   ", "12", "+", "+ 1 2", "5551234.",
                "1234567\n", "\t1234567", "555-0123, ", repeat(' ', 1000) + "5550123"}) {
            equal(null, MailNumbers.address(invalid), invalid);
        }
        find(null, null);
        find(null, "Call 555-0123. 9 am works.");
        find(null, "555-0123 .9");
        equal(null, MailNumbers.spans(repeat('2', 195)).get(0).number, "disabled long number");
        find("112", null, "112");
        find("Sender", "Call +1 (202) 555-0123, or 020 7946 0000.", "+12025550123", "02079460000");
        find(" 555.0123 ", "Call 555-0199! 5550123 or 555 0199? Also +5550123.",
                "5550123", "5550199", "+5550123");
        find(null, "1234567, 2345678; 3456789", "1234567", "2345678", "3456789");
        find(null, "1234567\n2345678\r3456789\r\n4567890", "1234567", "2345678", "3456789", "4567890");
        find(null, "*\n1234567\n#\n2345678", "1234567", "2345678");
        find(null, "Call: (212) 555-0101 today", "2125550101");
        find(null, "123456\n+123456789012345", "+123456789012345");
        find("123", "123\n123456\n555-0100", "123", "5550100");

        for (String bad : new String[]{
                "1234567890123456", "+1234567890123456", "123 456 789 012 3456", "12345678-12345678",
                "12345678 12345678", "1234567 2345678", "++1234567", "123+4567890", "+1 +1234567",
                "555-0123 555-0199", "555-0123. 555-0199", "5550123 (5550199)",
                "-1234567", ".1234567", "1234567-", "123..4567", "123--4567", "123()4567",
                "123(4567", "123)4567", "((123))4567", "1234567\t2345678", "12\u00003456789",
                "\u202e5551234", "5551234\u200b", "1234567\u00a02345678", "\uff111234567", "1234567\u0662",
                "5551234x12", "5551234 X 12", "5551234 ext. 456", "5551234 extension 1234567",
                "5551234p12", "5551234 W 12", "5551234 pause 12", "5551234 wait 12",
                "5551234p 1234567", "5551234x 1234567", "5551234 , 12", "5551234 ;1234567",
                "5551234 \t 1234567", "5551234 \u200e 1234567", "+44 (0)20 7946 0000",
                "5551234,12", "5551234;1234567", "5551234, 12", "5551234;ext=12",
                "*21*5551234#", "*5551234", "5551234#", "# 5551234", "5551234 * 3",
                "tel:+1 202 555 0100", "SMS: 5551234", "https://example.org/5551234",
                "https://example.org/?q=5551234", "5551234@example.org", "user@5551234.com",
                "id5551234", "5551234abc", "id_5551234", "5551234/1234567",
                "2026-12-13", "13.12.2026", "12/13/2026", "2026 1 25", "12-1-2026",
                "20261213", "13122026", "12132026", "2026 - 12 - 13", "13. 12. 2026", "192.168.10.11"}) {
            equal(null, MailNumbers.address(bad), bad);
            find(null, bad);
            find("112", bad + "\n5550199", "112", "5550199");
        }
        find(null, "OTP 123456. Code 12345678. Your PIN is 87654321.");
        find(null, "12345678 is your verification code. Call 5550123.", "5550123");
        find(null, "1234567" + repeat(' ', 1000) + "2345678\n5550199", "5550199");
        find(null, "1234567" + repeat(' ', 1000) + "ext. 12");
        find(null, "tel:" + repeat(' ', 1000) + "1234567");
        find(null, repeat('9', 1000000) + "\n5550199");
        find(null, "5550199\n" + repeat('a', 16367) + " 1234567890123456", "5550199");
        find(null, "5550199\n" + repeat(' ', 1000000), "5550199");

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 50; i++) many.append(5550100 + i).append('\n');
        List<String> numbers = MailNumbers.find("555-0101", many.toString());
        equal(16, numbers.size(), "total limit");
        equal("5550101", numbers.get(0), "sender first");
        equal("5550100", numbers.get(1), "first different number");
        equal("5550115", numbers.get(15), "last different number");
        System.out.println("PASS MailNumbers (" + checks + " checks)");
    }
}
