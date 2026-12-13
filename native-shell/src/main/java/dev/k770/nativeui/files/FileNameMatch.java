package dev.k770.nativeui.files;

import java.text.Normalizer;

/** Ranks one display name for recursive Find files. Never use folded names for file operations. */
final class FileNameMatch {
    private static final int QUERY_LIMIT = 48, NAME_LIMIT = 1024;
    // Each odd rank is the keypad equivalent of the preceding literal rank.
    private static final int EXACT = 0, PREFIX = 2, WORD = 4, INFIX = 6, TERMS = 8;

    private FileNameMatch() {}

    /** Lower is better. A negative result means the name did not match. */
    static int rank(String name, String query) {
        if (name == null || name.isEmpty() || name.length() > NAME_LIMIT || query == null) return -1;
        if (query.length() > QUERY_LIMIT) {
            int end = QUERY_LIMIT;
            if (Character.isHighSurrogate(query.charAt(end - 1))) end--;
            query = query.substring(0, end);
        }
        String phrase = fold(query);
        if (phrase.isEmpty()) return -1;
        String text = fold(name);

        // A leading dot anchors that term to the end, even in a multi-term search.
        String[] terms = phrase.indexOf(' ') < 0 ? new String[]{phrase} : phrase.split(" ");
        for (String term : terms) {
            if (term.startsWith(".") && (term.length() == 1 || !text.endsWith(term))) return -1;
        }

        int literal = placement(text, phrase);
        if (literal == EXACT) return EXACT;
        String keys = null;
        if (numeric(phrase)) {
            keys = keypad(text);
            int predicted = placement(keys, phrase);
            if (predicted >= 0 && (literal < 0 || predicted < literal)) return predicted + 1;
        }
        if (literal >= 0 || terms.length == 1) return literal;

        boolean predicted = false;
        for (String term : terms) {
            if (text.contains(term)) continue;
            if (!numeric(term)) return -1;
            if (keys == null) keys = keypad(text);
            if (!keys.contains(term)) return -1;
            predicted = true;
        }
        return predicted ? TERMS + 1 : TERMS;
    }

    private static int placement(String text, String phrase) {
        int at = text.indexOf(phrase);
        if (at < 0) return -1;
        if (at == 0) return text.length() == phrase.length() ? EXACT : PREFIX;
        for (; at >= 0; at = text.indexOf(phrase, at + 1)) {
            if (!Character.isLetterOrDigit(text.codePointBefore(at))) return WORD;
        }
        return INFIX;
    }

    private static String fold(String value) {
        // Most rows repeat the same short, already folded ASCII query.
        boolean unchanged = true;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c > 127) {
                value = Normalizer.normalize(value, Normalizer.Form.NFD);
                unchanged = false;
                break;
            }
            if (c <= ' ' || (c >= 'A' && c <= 'Z')) unchanged = false;
        }
        if (unchanged) return value;
        StringBuilder out = new StringBuilder(value.length());
        boolean space = false;
        for (int i = 0; i < value.length();) {
            int c = value.codePointAt(i);
            i += Character.charCount(c);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK || type == Character.FORMAT
                    || type == Character.SURROGATE) continue;
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                space = out.length() > 0;
                continue;
            }
            if (space) out.append(' ');
            space = false;
            if (Character.isDigit(c)) c = '0' + Character.digit(c, 10);
            else c = Character.toLowerCase(Character.toUpperCase(c));
            out.appendCodePoint(c);
        }
        return out.toString();
    }

    private static boolean numeric(String phrase) {
        for (int i = 0; i < phrase.length(); i++) {
            char c = phrase.charAt(i);
            if (c != ' ' && (c < '0' || c > '9')) return false;
        }
        return true;
    }

    // Same folded Latin and Cyrillic groups as TrackSearch. Keep unsupported
    // characters as boundaries and preserve offsets for word-start ranking.
    private static String keypad(String text) {
        char[] keys = text.toCharArray();
        for (int i = 0; i < keys.length; i++) {
            char c = keys[i];
            if (c >= 'a' && c <= 'z') keys[i] = "22233344455566677778889999".charAt(c - 'a');
            else if (c >= 'а' && c <= 'я') keys[i] = (char) ('2' + (c - 'а') / 4);
            else if (c == 'ґ' || c == 'æ') keys[i] = '2';
            else if (c == 'є') keys[i] = '3';
            else if (c == 'і') keys[i] = '4';
            else if (c == 'ø') keys[i] = '6';
            else if (c == 'ß') keys[i] = '7';
        }
        return new String(keys);
    }
}
