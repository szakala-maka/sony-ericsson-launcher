package dev.k770.nativeui.organizer;

import java.util.ArrayList;
import java.util.List;

/** Wrap using the handset font's measured UTF-16 counts and the editor's separators. */
final class NotesViewLayout {
    interface Fit { int count(int start, int end); }

    private static int lineEnd(String text, int start) {
        for (int i = start; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n' || ch == '\r' || ch == '\u2029') return i;
        }
        return text.length();
    }

    static String preview(String text) {
        return text.substring(0, lineEnd(text, 0));
    }

    static List<String> wrap(String text, Fit fit) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        while (true) {
            int end = lineEnd(text, start);
            if (start == end) lines.add("");
            while (start < end) {
                int next = start + fit.count(start, end);
                if (next < end) {
                    if (next > start && Character.isLowSurrogate(text.charAt(next))
                            && Character.isHighSurrogate(text.charAt(next - 1))) next--;
                    if (next == start) next += Character.charCount(text.codePointAt(start));
                    for (int i = Math.min(next, end - 1); i > start; i--) {
                        if (text.charAt(i) == ' ') { next = i; break; }
                    }
                }
                lines.add(text.substring(start, next));
                start = next;
                if (start < end && text.charAt(start) == ' ') start++;
            }
            if (end == text.length()) return lines;
            start = end + 1;
            if (text.charAt(end) == '\r' && start < text.length() && text.charAt(start) == '\n') start++;
        }
    }
}
