package dev.k770.nativeui.messages;

import java.util.Locale;

/** Java 8 host checks against the production matcher. */
public final class MailSearchTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static String repeat(String value, int times) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < times; i++) s.append(value);
        return s.toString();
    }

    private static void expect(String expected, String query, String address, String body) {
        String actual = MailSearch.match(query, address, body);
        check(expected == null ? actual == null : expected.equals(actual),
                "Query [" + query + "] expected [" + expected + "] got [" + actual + "]");
    }

    private static void text() {
        expect(null, null, null, null);
        expect(null, "", "sender", "body");
        expect(null, " \t\u00a0", null, " ");
        expect(null, "\u0301", null, "plain");
        expect(null, "q", null, null);
        expect("", "q", "Q", null);
        expect("A", "a", null, "A");
        expect("Café Noël", " CAFE noe\u0308l ", "", "Café Noël");
        expect("Cafe\u0301 Noël", "fé no", null, "Cafe\u0301 Noël");
        expect("Today", "şTIRi", "Știri", "Today");
        expect("Istanbul", "istanbul", "", "Istanbul");
        expect("Привет, Ёж", "ЕТ, еж", null, "Привет, Ёж");
        expect("øŸø", "øYØ", null, "øŸø"); // Low seven bits collide in the field cache.
        expect("𐐀🐱", "𐐨🐱", null, "𐐀🐱");
        expect("[a+b].*?", "[a+B].*?", null, "[a+b].*?");
        expect(null, ".*", null, "anything");
        expect("Yes!", "+", "+40", "Yes!");
        expect(null, "+", null, "1234");
        expect(null, "a.b", "", "a b");
        expect("OK", "a+b@example.", "A+B@example.com", "OK");
    }

    private static void numbers() {
        expect("Call +40 (721) 12-34.56", "40721123456", "", "Call +40 (721) 12-34.56");
        expect("Tomorrow", "0721-23", "07 21 23 45 67", "Tomorrow");
        expect("Tomorrow", "1234", "+1 (2) 3\u20114", "Tomorrow");
        expect("١٢３４", "1234", null, "١٢３４");
        expect("123", "١٢٣", null, "123");
        expect(null, "1234", null, "12 some text 34");
        expect(null, "1234", "12", "34");
        expect("Hello!", "43556", null, "Hello!");
        expect("HÉLLO", "355", null, "HÉLLO");
        expect("Today", "43556", "hello", "Today");
        expect("Z", "9", null, "Z");
        expect("Привет", "564236", null, "Привет");
        expect("Київ", "4442", null, "Київ");
        expect(null, "43556", null, "he llo");
        expect(null, "43556", null, "he中llo");
        expect(null, "43556", null, "he556");
        expect(null, "43556", null, "43llo");
        expect(null, "43-556", null, "hello");
        expect(null, "22", null, repeat("a1", 8000));
    }

    private static void snippets() {
        String controls = "\u061c\u200e\u200f\u202a\u202b\u202c\u202d\u202e\u2066\u2067\u2068\u2069";
        expect("Hi there!", "hi there", null, "  H" + controls + "i\r\n\t\u2028there!\u0000 ");
        expect("Hi there", "x", "x", "\ud800Hi\u0085\u2029there\udc00");
        String pad = repeat("x", 80);
        String result = MailSearch.match("cafe", "cafe", pad + "Café first" + pad + "cafe last");
        check(result.contains("Café first") && !result.contains("last"), "first body hit");
        check(result.startsWith("…") && result.endsWith("…") && result.length() <= 40, "ellipsis");
        check(Math.abs(result.indexOf("Café") - 18) <= 1, "centered excerpt");
        check(MailSearch.match("x", null, pad).equals(repeat("x", 38) + "…"), "start");
        check(MailSearch.match("q", "Q", "Opening" + pad).startsWith("Opening"), "address preview");
        check(MailSearch.match("43556", null, pad + "Hello" + pad + "43556").contains("Hello"),
                "earlier keypad hit");
        check(MailSearch.match("123456", null, pad + "12-34-56" + pad).contains("12-34-56"),
                "phone formatting");
        check(MailSearch.match("🚲", null, repeat("e\u0301", 42) + "🚲").endsWith("🚲"), "tail");
        String cluster = "👩🏽‍💻";
        String emojis = repeat(cluster, 40);
        result = MailSearch.match("find", null, emojis + "find" + emojis);
        check(result.contains("find") && result.codePointCount(0, result.length()) <= 40, "emoji size");
        check(result.replace(cluster, "").equals("…find…"), "intact emoji clusters");
        String accents = repeat("e\u0301", 40);
        result = MailSearch.match("find", null, accents + "find" + accents);
        check(result.replace("e\u0301", "").equals("…find…"), "intact combining marks");
        String flags = repeat("🇷🇴", 40);
        result = MailSearch.match("find", null, flags + "find" + flags);
        check(result.replace("🇷🇴", "").equals("…find…"), "intact flags");
    }

    private static void limits() {
        String q = repeat("a", 64);
        check(MailSearch.match(q + "!", null, q) != null, "query prefix");
        expect(null, "z", repeat("a", 256) + "z", "");
        expect("", "z", repeat("a", 255) + "z", "");
        expect(null, "z", "", repeat("a", 16000) + "z");
        check(MailSearch.match("z", "", repeat("a", 15999) + "z").endsWith("z"), "body cap");
        expect(null, "🚲", null, repeat("a", 15999) + "🚲");
        check(MailSearch.match("🚲", null, repeat("a", 15998) + "🚲").endsWith("🚲"), "whole pair");
        expect(null, repeat("a", 63) + "b", null, repeat("a", 16000));
        Thread.currentThread().interrupt();
        try {
            expect(null, "x", "x", "x");
            check(Thread.currentThread().isInterrupted(), "interrupt status preserved");
        } finally {
            Thread.interrupted();
        }
        expect("x", "x", null, "x");
    }

    public static void main(String[] args) {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            text();
            numbers();
            snippets();
            limits();
        } finally {
            Locale.setDefault(previous);
        }
        System.out.println("MailSearch passed " + checks + " checks");
    }
}
