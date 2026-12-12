package dev.k770.nativeui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Host-only checks against the production keypad and index. No Android classes required. */
public final class AppSearchTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static void matches(String label, String... queries) {
        AppSearch app = new AppSearch(label, null);
        for (String query : queries) check(app.rank(query) > 0, label + " missed " + query);
    }

    private static void misses(AppSearch app, String... queries) {
        for (String query : queries) check(app.rank(query) < 0, "Unexpected match for " + query);
    }

    private static void keypad() {
        for (int mode = 0; mode < 7; mode++) {
            for (int key = 0; key < 10; key++) {
                String group = KeypadLetters.group(mode, key, true) + KeypadLetters.group(mode, key, false);
                check(!group.isEmpty(), "Missing mode " + mode + " key " + key);
                for (int i = 0; i < group.length(); i++) {
                    char c = group.charAt(i);
                    if (!Character.isLetterOrDigit(c) || c == 'ـ') continue;
                    String letter = String.valueOf(c);
                    String expected = KeypadLetters.signature(mode, letter);
                    if (mode == 3 && c == 'x') expected = "9";
                    AppSearch app = new AppSearch(letter, "");
                    for (int digit = 0; digit < 10; digit++) {
                        String q = String.valueOf(digit);
                        check((app.rank(q) > 0) == expected.equals(q), "mode " + mode + " " + c + " key " + digit);
                    }
                }
            }
        }
        matches("Hello", "43556", "355", "ELLO");
        matches("Привет", "564236", "прИВ", "423");
        matches("Київ", "4442", "КИЇВ", "киів");
        matches("ҐєЇ", "234");
        matches("İstanbul", "47826285", "ISTANBUL", "ıStanbul", "I\u0307STANBUL");
        matches("Iıİi", "4444", "iiii");
        matches("مَرْحَـبًا", "86233", "مرحبا");
        matches("أإا", "773", "ااا");
        matches("ا\u0654ا\u0655ا", "773");
        matches("ÆØßΓΔΛΠΩ", "26723570", "æøßγδλπω");
        matches("Café Noël", "22336635", "cafe", "fé no", "cafe\u0301noe\u0308l");
        matches("Știri", "78474", "STIRI");
        matches("X-Київ مرحبا ٠١", "944428623301", "Xкиїв", "9480", "xкم0");
    }

    private static void boundaries() {
        AppSearch blank = new AppSearch(null, null);
        check(blank.rank(null) == 0 && blank.rank("") == 0 && blank.rank("  ") == 0, "Empty query");
        misses(blank, "a", "1", "?", "\u0301", "\uD800");
        matches("012٣٤５", "012345", "١٢٣", "23", "345");
        matches("Google Play-Store", "gps", "gp", "477", "47", "plays", "gleplay", "537529");
        matches("YouTube Music", "ytm", "986");
        matches("K770i", "57704", "770", "k770i");
        matches("📷  Maps...+Go!", "mg", "64", "627746", "s go");
        misses(new AppSearch("A+?! B", ""), "20", "21", "222", "1", "0");
        matches("A中B", "中b", "a中");
        misses(new AppSearch("A中B", ""), "22", "ab");
        matches("𐐀 Go", "𐐨go", "46");
        misses(new AppSearch("A𐐀B", ""), "22", "ab");
        matches("Música", "mu\u0301sica", "usi", "687422");
        matches("1-2 3", "123", "١٢٣");
        misses(new AppSearch("xyz", "foo.123"), "123", "١٢٣", "123!", "１２３");
        misses(new AppSearch("Café", "org.example.app123"), "123", "١٢٣", "1-23", "39726753", "cafe2");
        AppSearch pkg = new AppSearch("Clock", "Org.Example.App123");
        check(pkg.rank("EXAMPLE") > 0 && pkg.rank("example.app") > 0 && pkg.rank("app123") > 0,
                "Package text");
        misses(pkg, "123", "111", "22222222222222222222");
    }

    private static void ordered(String query, String... labels) {
        int previous = 0;
        for (String label : labels) {
            int current = new AppSearch(label, "").rank(query);
            check(current > previous, query + " order at " + label + " (" + previous + ", " + current + ")");
            previous = current;
        }
    }

    private static void ranking() {
        ordered("go", "Go", "GoPro", "A go", "Game Orbit", "Lego");
        ordered("46", "46", "Go", "460", "GoPro", "A 46", "A Go", "Game Orbit", "146", "Lego");
        ordered("go", "Lego Go", "Lego");
        ordered("46", "Lego Go", "Lego");
        ordered("46", "𐐀 Go", "Lego");
        check(new AppSearch("Lego", "").rank("go") < new AppSearch("Clock", "org.go").rank("go"),
                "Package should follow label substring");
        List<String> labels = new ArrayList<>(Arrays.asList("GoPro", "Gold", "Go", "Good", "Lego"));
        Map<String, Integer> ranks = new HashMap<>();
        for (String label : labels) ranks.put(label, new AppSearch(label, "").rank("46"));
        labels.sort(Comparator.comparingInt(ranks::get));
        check(labels.equals(Arrays.asList("Go", "GoPro", "Gold", "Good", "Lego")), "Stable ties " + labels);
    }

    public static void main(String[] args) {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            keypad();
            boundaries();
            ranking();
        } finally {
            Locale.setDefault(original);
        }
        System.out.println("PASS AppSearch (" + checks + " checks)");
    }
}
