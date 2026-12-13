package dev.k770.nativeui.messages;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ordinary numbers for explicit review only. Never interpret dial commands. */
final class MailNumbers {
    private static final int MAX_RESULTS = 16;
    private static final int MAX_BODY = 16384;
    private static final int MAX_TOKEN = 64;

    // Consume a whole numeric run even if malformed or too long. Retrying inside
    // a rejected run could turn its last few groups into a different number.
    private static final Pattern RUN = Pattern.compile("[+(0-9][0-9+(). -]*");
    // Inspect only the immediate context on this line. A space can separate
    // digits from an extension, service prefix or invisible control.
    private static final String UNSAFE = "[*#/@\\p{Cc}\\p{Cf}&&[^\\r\\n]]";
    private static final String COMMAND = "(?:ext(?:ension)?|x|p|w|pause|wait)";
    private static final String CODE = "(?:otp|pin|passcode|code)";
    private static final Pattern BEFORE = Pattern.compile(
            "(?:" + UNSAFE + "|\\b(?:tel|sms|smsto|mms|mailto|sip):|(?:\\b|[0-9])" + COMMAND + "[.:=]?"
            + "|\\b" + CODE + "(?: is)?[:=]?)\\z", Pattern.CASE_INSENSITIVE);
    // A comma or semicolon can introduce another full number in a list,
    // but attached digits and short trailing groups can be post-dial digits.
    private static final Pattern AFTER = Pattern.compile(
            " *(?:[,;] *)?(?:" + UNSAFE + "|" + COMMAND + "(?![a-z])|(?:is (?:your )?)?"
            + "(?:verification )?" + CODE + "\\b)| *[,;](?:[0-9]| +[0-9]{1,6}(?![0-9]|[ .()-]+[0-9]))",
            Pattern.CASE_INSENSITIVE);

    private static final String YEAR = "(?:19|20)[0-9]{2}";
    private static final String MONTH = "(?:0?[1-9]|1[0-2])";
    private static final String DAY = "(?:0?[1-9]|[12][0-9]|3[01])";
    private static final Pattern DATE = datePattern("(?: *[.-] *| +)");
    private static final Pattern COMPACT_DATE = datePattern("");
    private static final Pattern IP = Pattern.compile("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}");

    private MailNumbers() {}

    private static Pattern datePattern(String sep) {
        return Pattern.compile(YEAR + sep + MONTH + sep + DAY
                + "|" + DAY + sep + MONTH + sep + YEAR
                + "|" + MONTH + sep + DAY + sep + YEAR);
    }

    static String address(String value) {
        return normalize(value, 3);
    }

    private static String normalize(String value, int minimum) {
        if (value == null || value.length() > MAX_TOKEN) return null;
        StringBuilder out = new StringBuilder(16);
        boolean open = false, grouped = false;
        int digits = 0, split = -1;
        char previous = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ' ') {
                // Two independently plausible numbers with no clear delimiter.
                if (digits >= 7 && split < 0) split = digits;
                continue;
            }
            if (c >= '0' && c <= '9') {
                if (++digits > 15) return null;
                out.append(c);
            } else if (c == '+' && previous == 0) {
                out.append(c);
            } else if (c == '(' && !grouped) {
                open = grouped = true;
            } else if (c == ')' && open && previous != '(') {
                open = false;
            } else if ((c == '-' || c == '.') && !open) {
                if (digits == 0 || previous == '-' || previous == '.') return null;
            } else {
                return null;
            }
            previous = c;
        }
        if (open || previous == '.' || previous == '-' || digits < minimum) return null;
        if (split >= 0 && digits - split >= 7) return null;
        String token = value.trim();
        // A sentence ending in a number can be followed by a time or a date.
        // Never join the two, even when their combined length looks dialable.
        if (token.contains(". ") || token.contains(" .")) return null;
        if (DATE.matcher(token).matches() || (token.length() == 8 && COMPACT_DATE.matcher(token).matches())
                || IP.matcher(token).matches() || (token.startsWith("+") && token.contains("(0)"))) return null;
        return out.toString();
    }

    static final class Span {
        final int start, end;
        final String number;
        Span(int start, int end, String number) {
            this.start = start;
            this.end = end;
            this.number = number;
        }
    }

    static List<String> find(String address, String body) {
        List<String> result = new ArrayList<>();
        String sender = address(address);
        if (sender != null) result.add(sender);
        for (Span span : spans(body)) {
            if (span.number != null && !result.contains(span.number)) result.add(span.number);
            if (result.size() == MAX_RESULTS) break;
        }
        return result;
    }

    static List<Span> spans(String body) {
        List<Span> result = new ArrayList<>();
        if (body == null) return result;
        // A long all-digit draft is underlined on the LCD but never a dial target.
        if (body.length() > 15 && body.length() <= MAX_BODY && body.matches("[0-9]+")) {
            result.add(new Span(0, body.length(), null));
            return result;
        }
        int limit = Math.min(body.length(), MAX_BODY);
        Matcher runs = RUN.matcher(body).region(0, limit);
        while (result.size() < MAX_RESULTS && runs.find()) {
            int start = runs.start(), end = runs.end();
            if (end == limit && limit < body.length()) break;
            if (end - start > MAX_TOKEN) continue;
            while (end > start && body.charAt(end - 1) == ' ') end--;
            if (end - start < 7 || !standalone(body, start, end)) continue;
            if (body.charAt(end - 1) == '.') end--; // sentence punctuation
            String number = normalize(body.substring(start, end), 7);
            if (number != null) result.add(new Span(start, end, number));
        }
        return result;
    }

    private static boolean standalone(String text, int start, int end) {
        if (start > 0 && " \r\n\"'[".indexOf(text.charAt(start - 1)) < 0) return false;
        if (end < text.length()) {
            char next = text.charAt(end);
            if (" \r\n\"']".indexOf(next) < 0) {
                if (",;!?".indexOf(next) < 0) return false;
                if (end + 1 < text.length() && " \r\n".indexOf(text.charAt(end + 1)) < 0) return false;
            }
        }
        while (start > 0 && text.charAt(start - 1) == ' ') start--;
        return !BEFORE.matcher(text).region(Math.max(0, start - MAX_TOKEN), start).find()
                && !AFTER.matcher(text).region(end, Math.min(text.length(), end + MAX_TOKEN)).lookingAt();
    }
}
