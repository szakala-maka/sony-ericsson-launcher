package dev.k770.nativeui.media;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/** Java 8 host checks using the production MediaItem and TrackSearch. */
public final class TrackSearchTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static MediaItem row(String title, String artist, String album) {
        return new MediaItem(null, title, artist, album, 0, 0);
    }

    private static MediaItem song(String title) {
        return row(title, "中", "中");
    }

    private static void expect(List<MediaItem> source, String query, MediaItem... expected) {
        List<MediaItem> actual = TrackSearch.find(source, query);
        check(actual.size() == expected.length,
                query + " expected " + expected.length + " hits, got " + actual.size());
        for (int i = 0; i < expected.length; i++) {
            check(actual.get(i) == expected[i], query + " wrong row at " + i);
        }
    }

    private static void matches(MediaItem item, String... queries) {
        for (String q : queries) expect(Collections.singletonList(item), q, item);
    }

    private static void unicode() {
        MediaItem cafe = row("Café — Noël", "Știri", "İSTANBUL");
        matches(cafe, "FE no", "cafe\u0301\tNOE\u0308L", "STIRI", "sTi ıstanb Fé",
                "İstanbul\u00a0Café", "noël-cafe", "CA\u200fFE", "2233 6635", "78474 noel");
        expect(Collections.singletonList(cafe), "cafe istanbul missing");
        expect(Collections.singletonList(cafe), "elst"); // Never splice fields.
        matches(song("𐐀𐐁 音楽 한글"), "𐐨𐐩", "楽", "글");
        matches(song("øŸø"), "ØyØ", "696"); // Same low seven bits in the fold cache.
        matches(row("Привет", "Київ", "ҐєЇ"), "приВЕТ", "Ет", "киів", "564236", "423",
                "4442", "234", "444 564", "при 234", "234 444 564");
        matches(song("Ёж Й"), "еж", "33 4");
        matches(song("ÆØß"), "267");
        matches(song("K７٧0i"), "K770I", "770", "７٧０", "57704");
        matches(song("１２٣٤"), "1234", "٢٣");
        expect(Collections.singletonList(song("he中llo")), "43556");
        expect(Collections.singletonList(song("he llo")), "43556");
        expect(Collections.singletonList(song("a𐐀b")), "22");
    }

    private static void keypad() {
        String[] groups = {"ABCÇÂÄÁÅÆАБВГҐ", "DEFÉДЕЁЖЗЄ", "GHIİĞÎИЙКЛІЇ", "JKLМНОП",
                "MNOÖÓÔÑØРСТУ", "PQRSŞßФХЦЧ", "TUVÜÛÚШЩЪЫ", "WXYZЬЭЮЯ"};
        for (int i = 0; i < groups.length; i++) {
            String letters = groups[i];
            matches(song(letters), repeat(String.valueOf(i + 2), letters.length()));
        }
    }

    private static void ranking() {
        MediaItem album = row("Sky", "Dust", "Moon");
        MediaItem artist = row("Sun", "Moon", "Sea");
        MediaItem partial = song("Honeymoon");
        MediaItem word = song("Honeymoon Moonlit");
        MediaItem prefix = song("Moon River");
        MediaItem first = song("Moon"), second = song("Moon");
        List<MediaItem> source = Collections.unmodifiableList(Arrays.asList(
                album, partial, null, word, first, prefix, artist, second, first));
        expect(source, "moon", first, second, first, prefix, word, partial, album, artist);
        expect(source, "MOÓN", first, second, first, prefix, word, partial, album, artist);
        MediaItem tags = row("Star", "River", "Moon");
        MediaItem mixed = row("River", "Moon", "Sky");
        MediaItem reordered = song("River of the Moon");
        expect(Arrays.asList(tags, mixed, reordered, prefix), "moon river",
                prefix, reordered, mixed, tags);
        MediaItem digits = song("43556"), letters = song("Hello");
        MediaItem literalPrefix = song("43556 remix"), keypadPrefix = song("Hello again");
        expect(Arrays.asList(keypadPrefix, letters, literalPrefix, digits), "43556",
                digits, letters, literalPrefix, keypadPrefix);
    }

    private static String repeat(String value, int times) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < times; i++) out.append(value);
        return out.toString();
    }

    private static void limits() {
        expect(null, "hello");
        expect(Collections.emptyList(), "hello");
        List<MediaItem> tracks = Arrays.asList(null, song("hello 👋!"));
        for (String q : new String[]{null, "", " \t\n\u00a0", "\u0301", "\ud800", "👋!", ".*", "\u200f"}) {
            expect(tracks, q);
        }
        String limit = repeat("a", 48);
        matches(song(limit), limit + repeat("x", 100000));
        expect(Collections.singletonList(song(limit)), repeat("a", 47) + "b");
        matches(song(repeat("a", 47)), repeat("a", 47) + "𐐀");
        expect(Collections.singletonList(song(limit)), repeat("a", 46) + "𐐀");
        matches(song(repeat("x", 508) + "tail"), "tail");
        String maxTerms = "a b c d e f g h i j k l m n o p q r s t u v w x";
        matches(row("abcdefgh", "ijklmnop", "qrstuvwx"), maxTerms);
        expect(Collections.singletonList(row("abcdefgh", "ijklmnop", "qrstuvw")), maxTerms);
    }

    private static void cancellation() {
        MediaItem hit = song("Hello");
        Thread worker = Thread.currentThread();
        try {
            worker.interrupt();
            expect(Collections.singletonList(hit), "hello");
            check(worker.isInterrupted(), "entry interrupt lost");
        } finally {
            Thread.interrupted();
        }
        for (int cancelAt : new int[]{5, 9}) {
            List<MediaItem> rows = new AbstractList<MediaItem>() {
                public int size() { return 10; }
                public MediaItem get(int index) {
                    if (index == cancelAt) worker.interrupt();
                    if (index > cancelAt) throw new AssertionError("continued after cancellation");
                    return hit;
                }
            };
            try {
                expect(rows, "hello");
                check(worker.isInterrupted(), "mid-scan interrupt lost");
            } finally {
                Thread.interrupted();
            }
        }
        matches(hit, "hello");
    }

    private static void library() {
        int size = 20000;
        List<MediaItem> rows = new LinkedList<>();
        for (int i = 0; i < size; i++) rows.add(row("Song " + i, "Привет", "Café"));
        MediaItem last = song("Song");
        rows.add(last);
        long start = System.nanoTime();
        List<MediaItem> found = TrackSearch.find(rows, "song");
        check(found.size() == size + 1 && found.get(0) == last, "late exact hit or truncation");
        int index = 1;
        for (MediaItem row : rows) {
            if (row != last) check(found.get(index++) == row, "source order");
        }
        check(TrackSearch.find(rows, "564236 2233").size() == size, "cross-field T9 count");
        expect(rows, "absent");
        System.out.println("Three scans of " + rows.size() + " rows including checks took "
                + (System.nanoTime() - start) / 1000000 + " ms");
    }

    public static void main(String[] args) {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            unicode();
            keypad();
            ranking();
            limits();
            cancellation();
            library();
            System.out.println("TrackSearch passed " + checks + " checks");
        } finally {
            Locale.setDefault(previous);
        }
    }
}
