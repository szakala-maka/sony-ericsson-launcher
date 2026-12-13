package dev.k770.nativeui.media;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Search a stable library snapshot on a worker. All scratch space belongs to one call. */
final class TrackSearch {
    private static final int QUERY_LIMIT = 48;
    // Leave the next slot after each phrase rank for an equivalent keypad hit.
    private static final int EXACT = 0, PREFIX = 2, WORD = 4, INFIX = 6,
            TITLE_TERMS = 8, MIXED = 9, TAGS = 10, MISS = 11;

    private final StringBuilder text = new StringBuilder(), keys = new StringBuilder();
    private final int[] cache = new int[256];
    private final String phrase;
    private final String[] terms;
    private final boolean[] numeric;
    private final boolean anyNumeric, allNumeric;

    private TrackSearch(String query) {
        normalize(query, Math.min(query.length(), QUERY_LIMIT));
        phrase = text.toString();
        terms = phrase.split(" ");
        numeric = new boolean[terms.length];
        boolean any = false, all = true;
        for (int i = 0; i < terms.length; i++) {
            numeric[i] = digits(terms[i]);
            any |= numeric[i];
            all &= numeric[i];
        }
        anyNumeric = any;
        allNumeric = all;
    }

    static List<MediaItem> find(List<MediaItem> tracks, String query) {
        Thread worker = Thread.currentThread();
        if (worker.isInterrupted() || tracks == null || query == null) return Collections.emptyList();
        TrackSearch search = new TrackSearch(query);
        if (search.phrase.isEmpty()) return Collections.emptyList();

        List<List<MediaItem>> buckets = new ArrayList<>(MISS);
        for (int i = 0; i < MISS; i++) buckets.add(new ArrayList<>());
        int count = 0;
        for (MediaItem item : tracks) {
            if (worker.isInterrupted()) return Collections.emptyList();
            if (item == null) continue;
            int rank = search.rank(item);
            if (rank == MISS) continue;
            buckets.get(rank).add(item);
            count++;
        }
        if (worker.isInterrupted() || count == 0) return Collections.emptyList();
        for (List<MediaItem> bucket : buckets) {
            if (bucket.size() == count) return bucket;
        }
        List<MediaItem> result = new ArrayList<>(count);
        for (List<MediaItem> bucket : buckets) {
            if (bucket.isEmpty()) continue;
            if (worker.isInterrupted()) return Collections.emptyList();
            result.addAll(bucket);
        }
        return worker.isInterrupted() ? Collections.emptyList() : result;
    }

    private int rank(MediaItem item) {
        field(item.title);
        int best = placement(text);
        if (allNumeric && best != EXACT) best = Math.min(best, placement(keys) + 1);
        if (best < MISS) return best;

        // At most 24 nonempty terms separated by spaces fit the query budget.
        int all = (1 << terms.length) - 1;
        int missing = terms.length == 1 ? all : remaining(all);
        if (missing == 0) return TITLE_TERMS;
        int rank = missing == all ? TAGS : MIXED;
        field(item.artist);
        missing = remaining(missing);
        if (missing == 0) return rank;
        field(item.album);
        return remaining(missing) == 0 ? rank : MISS;
    }

    private int placement(StringBuilder value) {
        int at = value.indexOf(phrase);
        if (at < 0) return MISS;
        if (at == 0) return value.length() == phrase.length() ? EXACT : PREFIX;
        for (; at >= 0; at = value.indexOf(phrase, at + 1)) {
            if (value.charAt(at - 1) == ' ') return WORD;
        }
        return INFIX;
    }

    private int remaining(int missing) {
        for (int i = 0; i < terms.length; i++) {
            int bit = 1 << i;
            if ((missing & bit) == 0) continue;
            if (text.indexOf(terms[i]) >= 0 || (numeric[i] && keys.indexOf(terms[i]) >= 0)) {
                missing &= ~bit;
            }
        }
        return missing;
    }

    private void field(String value) {
        // MediaItem already bounds each tag to 512 units.
        normalize(value, value == null ? 0 : value.length());
        if (!anyNumeric) return;
        keys.setLength(0);
        for (int i = 0; i < text.length(); i++) keys.append(key(text.charAt(i)));
    }

    private void normalize(String value, int end) {
        text.setLength(0);
        boolean space = false;
        for (int i = 0; i < end;) {
            int c = value.codePointAt(i);
            i += Character.charCount(c);
            if (i > end) break; // Pair crossing the query cap.
            if (ignored(c)) continue;
            if (!Character.isLetterOrDigit(c)) {
                space = text.length() > 0;
                continue;
            }
            if (space) text.append(' ');
            space = false;
            text.appendCodePoint(fold(c));
        }
    }

    private static boolean ignored(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK || type == Character.FORMAT;
    }

    private int fold(int c) {
        if (c < 128) return Character.toLowerCase(c);
        if (Character.isDigit(c)) return '0' + Character.digit(c, 10);
        // Repeated non-ASCII artist names need only a small direct-mapped cache.
        int slot = c & 127;
        if (cache[slot] == c) return cache[slot + 128];
        cache[slot] = c;
        String s = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD);
        int base = s.codePointAt(0), next = Character.charCount(base);
        if (next < s.length() && ignored(s.codePointAt(next))) c = base;
        return cache[slot + 128] = Character.toLowerCase(Character.toUpperCase(c));
    }

    private static boolean digits(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') return false;
        }
        return true;
    }

    // K770 Latin and Russian/Ukrainian writing groups after accent folding.
    private static char key(char c) {
        if (c == ' ' || (c >= '0' && c <= '9')) return c;
        if (c >= 'a' && c <= 'z') return "22233344455566677778889999".charAt(c - 'a');
        if (c >= 'а' && c <= 'я') return (char) ('2' + (c - 'а') / 4);
        if (c == 'ґ' || c == 'æ') return '2';
        if (c == 'є') return '3';
        if (c == 'і') return '4';
        if (c == 'ø') return '6';
        if (c == 'ß') return '7';
        return '\0'; // Unsupported letters must break keypad matches.
    }
}
