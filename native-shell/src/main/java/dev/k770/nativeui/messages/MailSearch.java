package dev.k770.nativeui.messages;

import java.text.Normalizer;

/** Stateless, bounded search for one message on the mailbox worker. */
final class MailSearch {
    private static final int WIDTH = 40;
    private static final String ELLIPSIS = "\u2026";

    private MailSearch() {}

    /** Null means miss or cancellation. An address-only hit can have an empty preview. */
    static String match(String query, String address, String body) {
        if (Thread.currentThread().isInterrupted()) return null;
        String q = line(query, 64);
        if (q.isEmpty()) return null;
        StringBuilder text = new StringBuilder(), digits = new StringBuilder();
        boolean phone = true;
        for (int i = 0; i < q.length();) {
            int cp = q.codePointAt(i);
            i += Character.charCount(cp);
            if (mark(cp)) continue;
            int c = fold(cp);
            text.appendCodePoint(c);
            if (c >= '0' && c <= '9') digits.append((char) c);
            else if (!separator(c)) phone = false;
        }
        if (text.length() == 0) return null;
        String literal = text.toString();
        String number = phone && digits.length() > 0 ? digits.toString() : null;
        String preview = line(body, 16000);
        int center = find(preview, literal, number);
        if (Thread.currentThread().isInterrupted()) return null;
        if (center < 0) {
            if (find(line(address, 256), literal, number) < 0) return null;
            center = 0;
        }
        return snippet(preview, center);
    }

    // Keep source offsets through folding and phone formatting so the excerpt retains
    // the sender's spelling. A numeric query also matches its literal digits here.
    private static int find(String source, String literal, String number) {
        if (source.isEmpty() || Thread.currentThread().isInterrupted()) return -1;
        boolean keypad = literal.equals(number);
        String needle = number == null ? literal : number;
        // Alternating letters and digits can add one boundary per character.
        int capacity = keypad ? 2 * source.length() : source.length();
        StringBuilder value = new StringBuilder(capacity);
        char[] offsets = new char[capacity]; // Source indices are bounded by 16000.
        int[] cache = null;
        boolean inWord = false;
        for (int i = 0; i < source.length();) {
            if ((i & 255) == 0 && Thread.currentThread().isInterrupted()) return -1;
            int start = i, cp = source.codePointAt(i);
            i += Character.charCount(cp);
            if (mark(cp)) continue;
            int c;
            if (cp < 128) {
                c = Character.toLowerCase(cp);
            } else {
                // Cache recurring letters within this field only. Normalizing every
                // Cyrillic letter separately is costly on a full mailbox scan.
                if (cache == null) cache = new int[256];
                int slot = cp & 127;
                if (cache[slot] != cp) {
                    cache[slot] = cp;
                    cache[slot + 128] = fold(cp);
                }
                c = cache[slot + 128];
            }
            if (number != null) {
                if (separator(c) && !inWord) continue;
                boolean word = keypad && Character.isLetter(c);
                // Never join the end of a word to a nearby phone number.
                if (word != inWord && value.length() > 0) value.append(' ');
                inWord = word;
                if (word) c = key(c);
                else if (c < '0' || c > '9') c = ' ';
            }
            offsets[value.length()] = (char) start;
            value.appendCodePoint(c);
        }
        int at = value.indexOf(needle);
        if (at < 0 || Thread.currentThread().isInterrupted()) return -1;
        int first = offsets[at];
        int last = offsets[at + needle.offsetByCodePoints(needle.length(), -1)];
        return (first + last) / 2;
    }

    private static boolean separator(int c) {
        return c == ' ' || c == '+' || c == '(' || c == ')' || c == '.' || c == '-'
                || c == '/' || (c >= 0x2010 && c <= 0x2014);
    }

    // Latin and Russian/Ukrainian groups in K770 writing order, after accent folding.
    private static int key(int c) {
        if (c >= 'a' && c <= 'z') return "22233344455566677778889999".charAt(c - 'a');
        if (c >= 'а' && c <= 'я') return '2' + (c - 'а') / 4;
        if (c == 'ґ' || c == 'æ') return '2';
        if (c == 'є') return '3';
        if (c == 'і') return '4';
        if (c == 'ø') return '6';
        if (c == 'ß') return '7';
        return ' ';
    }

    private static int fold(int c) {
        if (Character.isDigit(c)) return '0' + Character.digit(c, 10);
        if (c < 128) return Character.toLowerCase(c);
        if (Character.isLetter(c)) {
            String s = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD);
            int base = s.codePointAt(0), next = Character.charCount(base);
            if (next < s.length() && mark(s.codePointAt(next))) c = base;
        }
        return Character.toLowerCase(Character.toUpperCase(c));
    }

    private static boolean mark(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static String line(String s, int limit) {
        if (s == null) return "";
        int end = Math.min(s.length(), limit);
        StringBuilder out = new StringBuilder(end);
        boolean space = false;
        for (int i = 0; i < end;) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (i > end) break;
            if (c == 0x061c || c == 0x200e || c == 0x200f
                    || (c >= 0x202a && c <= 0x202e) || (c >= 0x2066 && c <= 0x206f)) continue;
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)
                    || Character.getType(c) == Character.SURROGATE) {
                space = out.length() > 0;
                continue;
            }
            if (space) out.append(' ');
            space = false;
            out.appendCodePoint(c);
        }
        return out.toString();
    }

    private static String snippet(String s, int center) {
        int count = s.codePointCount(0, s.length());
        if (count <= WIDTH) return s;
        int width = WIDTH - 2;
        int from = Math.max(0, Math.min(count - width, s.codePointCount(0, center) - width / 2));
        int start = s.offsetByCodePoints(0, from);
        int end = s.offsetByCodePoints(start, width);
        while (start < end && joined(s, start)) start += Character.charCount(s.codePointAt(start));
        while (end > start && joined(s, end)) end -= Character.charCount(s.codePointBefore(end));
        return (start > 0 ? ELLIPSIS : "") + s.substring(start, end).trim()
                + (end < s.length() ? ELLIPSIS : "");
    }

    private static boolean joined(String s, int at) {
        if (at == 0 || at == s.length()) return false;
        int c = s.codePointAt(at);
        if (regional(c)) {
            int before = at;
            while (before > 0 && regional(s.codePointBefore(before))) before -= 2;
            return (at - before) % 4 == 2; // Two supplementary indicators per flag.
        }
        return mark(c) || (c >= 0x1f3fb && c <= 0x1f3ff)
                || c == 0x200d || s.codePointBefore(at) == 0x200d;
    }

    private static boolean regional(int c) {
        return c >= 0x1f1e6 && c <= 0x1f1ff;
    }
}
