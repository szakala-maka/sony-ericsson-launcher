package dev.k770.nativeui.writing;

import dev.k770.nativeui.KeypadLetters;
import dev.k770.nativeui.OriginalLanguage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Host-only integration checks with the unmodified launcher assets. */
public final class WordIndexTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Path languageRoot = Paths.get(args[0]);
        Locale.setDefault(new Locale("tr"));
        String[] tags = {"en", "tr", "ru", "ar", "uk"};
        String[] greetings = {"hello", "merhaba", "привет", "مرحبا", "привіт"};
        String[] keys = {"43556", "6374222", "564236", "86233", "564246"};
        for (int mode = 0; mode < tags.length; mode++) {
            OriginalLanguage language = OriginalLanguage.parse(Files.readAllBytes(
                    languageRoot.resolve(tags[mode] + ".lng")));
            WordIndex index = WordIndex.build(language, mode);
            Locale locale = mode == 1 ? new Locale("tr") : Locale.ROOT;
            String label = language.slot(3741).text.toLowerCase(locale);
            String digits = KeypadLetters.signature(mode, label);
            System.out.println(tags[mode] + " " + keys[mode] + " -> " + index.candidates(keys[mode], null, 3)
                    + ", LNG 3741 " + digits + " -> " + label);
            check(index.candidates(keys[mode], null, 1).equals(Collections.singletonList(greetings[mode])),
                    "greeting " + tags[mode]);
            check(!digits.isEmpty() && index.candidates(digits, null, 64).contains(label),
                    "settings from pack " + tags[mode]);
            check(!WordIndex.build(null, mode).candidates(digits, null, 64).contains(label),
                    "settings independent of seeds");
            for (int key = 2; key <= 9; key++) {
                String prefix = String.valueOf(key);
                List<String> words = index.candidates(prefix, null, Integer.MAX_VALUE);
                check(!words.isEmpty() && words.size() <= 64, "bounded " + key);
                check(words.get(0).length() == 1, "initial character " + key);
                check(new HashSet<>(words).size() == words.size(), "duplicates");
                boolean longer = false;
                for (String word : words) {
                    String signature = KeypadLetters.signature(mode, word);
                    check(signature.startsWith(prefix), "prefix " + word);
                    check(!longer || !signature.equals(prefix), "exact follows longer word");
                    longer |= signature.length() > 1;
                    check(word.equals(word.toLowerCase(locale)), "case " + word);
                }
            }
            if (mode == 0) {
                english(index);
                check(index.following("WRITING").contains("language"), "original Writing language pair");
                check(index.following("writing").size() <= 8, "pair bound");
                check(index.following("zzzunknown").isEmpty(), "no invented following word");
                check(WordIndex.build(null, 0).following("writing").isEmpty(), "no learning from typing");
            }
            if (mode == 3) check(!index.candidates("3", Arrays.asList("اx", "ا١"), 64).contains("اx"),
                    "Arabic zero-key letter excluded");
            if (mode == 1) check(index.candidates("4745", Arrays.asList("IŞIK", "İPİK"), 2)
                    .equals(Arrays.asList("ışık", "ipik")), "Turkish dotted I");
        }
        System.out.println("PASS " + checks + " checks");
    }

    private static void english(WordIndex index) {
        check(index.candidates("2", null, 1).equals(Collections.singletonList("a")), "2");
        check(index.candidates("3", null, 1).equals(Collections.singletonList("e")), "3");
        check(index.candidates("4663", null, 4).equals(Arrays.asList("good", "home", "gone", "hood")),
                "ambiguous exact signatures");
        List<String> supplied = Arrays.asList("HOMES", "GONE", "gone", null, "4663", "good!", "дом");
        check(index.candidates("4663", supplied, 2).equals(Arrays.asList("gone", "good")), "exact priority");
        List<String> words = index.candidates("4663", supplied, 64);
        check(words.indexOf("homes") > words.indexOf("hood") && !words.contains("4663")
                && !words.contains("good!") && Collections.frequency(words, "gone") == 1, "personal words");
        check(index.candidates("4663", null, 1).equals(Collections.singletonList("good")), "no retention");
        check(index.candidates("4355", null, 8).contains("hello"), "completion");
        for (String bad : Arrays.asList(null, "", "0", "1", "23a", "323 ", "222222222222222222222222222222222"))
            check(index.candidates(bad, supplied, 8).isEmpty(), "invalid digits");
        check(index.candidates("2", null, 0).isEmpty() && index.candidates("2", null, -1).isEmpty(), "limit");
        List<String> many = new ArrayList<>(Collections.nCopies(512, "a"));
        many.add("zzzzzzz");
        check(index.candidates("9999999", many, 8).isEmpty(), "personal word budget");
    }
}
