package dev.k770.nativeui;

import java.text.Normalizer;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/** Immutable search data for one launcher entry. Build once when loading the catalog. */
public final class AppSearch {
    private static final Map<Integer, Character> KEYS = keypad();
    private static final int EXACT = 1, PREFIX = 3, WORD = 5, INITIALS = 7, INFIX = 9,
            PACKAGE = 11, MISS = 12;

    private final String text, keys, initials, initialKeys, packageText;
    private final BitSet starts = new BitSet();

    public AppSearch(String label, String packageName) {
        String source = Normalizer.normalize(label == null ? "" : label, Normalizer.Form.NFC);
        StringBuilder letters = new StringBuilder(), digits = new StringBuilder();
        StringBuilder first = new StringBuilder(), firstKeys = new StringBuilder();
        int previous = -1;
        for (int i = 0; i < source.length();) {
            int c = source.codePointAt(i);
            i += Character.charCount(c);
            if (ignored(c)) continue;
            if (!Character.isLetterOrDigit(c)) {
                previous = -1;
                continue;
            }
            int folded = fold(c);
            char key = key(c, folded);
            if (previous < 0 || Character.isDigit(previous) != Character.isDigit(c)
                    || (Character.isLowerCase(previous) && Character.isUpperCase(c))) {
                starts.set(letters.length());
                first.appendCodePoint(folded);
                firstKeys.append(key);
            }
            letters.appendCodePoint(folded);
            digits.append(key);
            // Keep UTF-16 word offsets aligned, including unmapped supplementary letters.
            if (Character.isSupplementaryCodePoint(folded)) digits.append('\0');
            previous = c;
        }
        text = letters.toString();
        keys = digits.toString();
        initials = first.toString();
        initialKeys = firstKeys.toString();
        packageText = compact(packageName == null ? "" : packageName);
    }

    /** Negative for a miss. Sort ascending and keep the original catalog order on ties. */
    public int rank(String query) {
        if (query == null || query.isEmpty()) return 0;
        boolean digits = numeric(query);
        String q = digits ? query : compact(query);
        if (q.isEmpty()) return query.trim().isEmpty() ? 0 : -1;
        int best = match(text, initials, q);
        if (digits || numeric(q)) {
            // A literal number wins a tie with an equally placed keypad spelling.
            best = Math.min(best, match(keys, initialKeys, q) + 1);
        } else if (best == MISS && packageText.contains(q)) {
            return PACKAGE;
        }
        return best == MISS ? -1 : best;
    }

    private int match(String value, String first, String q) {
        int at = value.indexOf(q);
        if (at == 0) return value.length() == q.length() ? EXACT : PREFIX;
        for (int i = at; i >= 0; i = value.indexOf(q, i + 1)) {
            if (starts.get(i)) return WORD;
        }
        if (q.length() > 1 && first.startsWith(q)) return INITIALS;
        return at >= 0 ? INFIX : MISS;
    }

    private static boolean numeric(String q) {
        for (int i = 0; i < q.length(); i++) {
            if (q.charAt(i) < '0' || q.charAt(i) > '9') return false;
        }
        return true;
    }

    private static String compact(String s) {
        // Reuse lowercase ASCII queries without allocating per app.
        StringBuilder out = null;
        for (int i = 0; i < s.length();) {
            int c = s.codePointAt(i);
            int folded = !ignored(c) && Character.isLetterOrDigit(c) ? fold(c) : -1;
            if (out == null && folded != c) out = new StringBuilder(s.length()).append(s, 0, i);
            if (out != null && folded >= 0) out.appendCodePoint(folded);
            i += Character.charCount(c);
        }
        return out == null ? s : out.toString();
    }

    private static boolean ignored(int c) {
        int type = Character.getType(c);
        return c == 0x0640 || type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK;
    }

    private static int fold(int c) {
        if (Character.isDigit(c)) return '0' + Character.digit(c, 10);
        if (c > 127) {
            String decomposed = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD);
            int base = decomposed.codePointAt(0);
            int next = Character.charCount(base);
            if (next < decomposed.length() && ignored(decomposed.codePointAt(next))) c = base;
        }
        // Includes dotted and dotless Turkish I without consulting the device locale.
        return Character.toLowerCase(Character.toUpperCase(c));
    }

    private static char key(int original, int folded) {
        if (folded >= '0' && folded <= '9') return (char) folded;
        // Arabic alef with hamza and plain alef have distinct physical keys.
        Character digit = KEYS.get(original);
        if (digit == null) digit = KEYS.get(folded);
        return digit == null ? '\0' : digit;
    }

    private static Map<Integer, Character> keypad() {
        Map<Integer, Character> result = new HashMap<>();
        for (int mode = 0; mode <= 5; mode++) {
            for (int digit = 0; digit <= 9; digit++) {
                String group = KeypadLetters.group(mode, digit, true);
                for (int i = 0; i < group.length(); i++) {
                    int c = group.charAt(i);
                    if (!Character.isLetter(c) || ignored(c)) continue;
                    // English x on 9 takes precedence over the Arabic symbol on 0.
                    result.putIfAbsent(Character.toLowerCase(c), (char) ('0' + digit));
                    result.putIfAbsent(c, (char) ('0' + digit));
                }
            }
        }
        return result;
    }
}
