package dev.k770.nativeui.files;

import dev.k770.nativeui.KeypadLetters;
import java.util.Arrays;
import java.util.Locale;

public final class FileNameMatchTest {
    private static int checks;

    private static void expect(int rank, String name, String query) {
        int actual = FileNameMatch.rank(name, query);
        checks++;
        if (rank != actual) {
            throw new AssertionError(name + " / " + query + " expected " + rank + ", got " + actual);
        }
    }

    private static void names() {
        expect(0, "My Pictures", "  my\t\u00a0PICTURES  ");
        expect(2, "Moon River.mp3", "moon river");
        expect(4, "Honeymoon_Moonlight.jpg", "moon");
        expect(6, "Honeymoon.jpg", "moon");
        expect(8, "03-Blue_Moon.live.MP3", "moon blue 03");
        expect(-1, "03-Blue_Moon.live.MP3", "moon blue 04");
        expect(6, "concert[1].jpg", "[1]");
        expect(-1, "concert1.jpg", "[1]");
        expect(6, "Song.MP3", ".mp3");
        expect(0, ".nomedia", ".NOMEDIA");
        expect(8, "Archive.Backup.TAR.GZ", ".tar.gz arch");
        expect(8, "Blue Moon.mp3", "blue .Mp3");
        expect(-1, "song.mp3.bak", ".mp3");
        expect(-1, "song.mp30", "song .mp3");
        expect(-1, "mp3 playlist", ".mp3");
        expect(-1, "song.mp3", ".673");
        expect(-1, ".mp3 demo", ".mp3 demo");
        expect(-1, "file.", ".");
    }

    private static void unicode() {
        expect(0, "Știri_Istanbul_Čaj", "stiri_ıSTANBUL_caj");
        expect(0, "Cafe\u0301\u200f Noël", "CAFÉ noel");
        expect(0, "ЁЖИК", "ежик");
        expect(0, "𐐀 音楽 한글", "𐐨 音楽 한글");
        expect(-1, "한글", "한극");
        expect(0, "Ｋ７٧𝟎", "ｋ770");
        expect(0, "1234", "１٢३𝟒");
        expect(2, "K７٧0i.jpg", "k770");
        expect(0, "ØÆß", "øæß");
    }

    private static void keypad() {
        // Check the standalone mapping against the actual writing-language tables.
        for (int mode : new int[]{0, 1, 2, 4, 5}) {
            for (int key = 2; key <= 9; key++) {
                for (boolean upper : new boolean[]{true, false}) {
                    String group = KeypadLetters.group(mode, key, upper);
                    for (int i = 0; i < group.length(); i++) {
                        char c = group.charAt(i);
                        if (Character.isLetter(c) && !(c >= 'Γ' && c <= 'Ω')) {
                            expect(1, String.valueOf(c), String.valueOf(key));
                        }
                    }
                }
            }
        }
        expect(0, "２２３３", "2233");
        expect(1, "Café", "２٢３３");
        expect(2, "2233.jpg", "2233");
        expect(3, "Café.jpg", "2233");
        expect(4, "New-2233.jpg", "2233");
        expect(5, "New-Café.jpg", "2233");
        expect(6, "x2233.jpg", "2233");
        expect(7, "xCafé.jpg", "2233");
        expect(8, "2233.jpg", "2233 .jpg");
        expect(9, "Café.jpg", "2233 .jpg");
        expect(1, "Привет Київ", "564236 4442");
        expect(9, "Привет Київ", "4442 ПРИ");
        expect(1, "K770i", "57704");
        expect(-1, "a𐐀b", "22");
        expect(-1, "he中llo", "43556");
        expect(-1, "he-llo", "43556");
        expect(-1, "he llo", "43556");
        expect(-1, "abc", "a22");
    }

    private static String fill(int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, 'x');
        return new String(chars);
    }

    private static void limits() {
        expect(-1, null, "file");
        expect(-1, "", "file");
        for (String query : new String[]{null, "", "\t \u00a0", "\u0301", "\u200f", "\ud800"}) {
            expect(-1, "file", query);
        }
        expect(0, fill(48), fill(48) + "ignored");
        expect(-1, fill(48), fill(47) + "z");
        expect(0, fill(47), fill(47) + "𐐀");
        expect(-1, fill(48), fill(46) + "𐐀");
        expect(6, fill(1020) + ".jpg", ".jpg");
        expect(-1, fill(1020) + ".jpgx", ".jpg");
        expect(-1, fill(1025), "x");
        String terms = "a b c d e f g h i j k l m n o p q r s t u v w x";
        expect(8, "abcdefghijklmnopqrstuvwx", terms);
        expect(-1, "abcdefghijklmnopqrstuvw", terms);
    }

    private static void scan() {
        String[] names = new String[20000];
        for (int i = 0; i < names.length; i++) {
            names[i] = "Привет-Café-" + i + (i % 2 == 0 ? ".mp3" : ".jpg");
        }
        long start = System.nanoTime();
        for (String name : names) expect(2, name, "привет");
        for (int i = 0; i < names.length; i++) {
            expect(i % 2 == 0 ? 9 : -1, names[i], "564236 .mp3");
        }
        for (String name : names) expect(-1, name, "absent");
        System.out.println("Three 20,000-name scans including checks took "
                + (System.nanoTime() - start) / 1000000 + " ms");
    }

    public static void main(String[] args) {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            names();
            unicode();
            keypad();
            limits();
            scan();
            System.out.println("FileNameMatch passed " + checks + " checks");
        } finally {
            Locale.setDefault(saved);
        }
    }
}
