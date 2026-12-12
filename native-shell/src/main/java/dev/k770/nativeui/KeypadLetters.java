package dev.k770.nativeui;

/** K770 writing-language order. See fidelity/keypad-letters-tests for MAIN evidence. */
public final class KeypadLetters {
    private KeypadLetters() {}

    // Original UTF-16 groups, indexed by writing language then physical digit.
    private static final String PUNCTUATION = ".,-?!'@:;/()1";
    private static final String[][] UPPER = {
        {"+0", PUNCTUATION, "ABC2", "DEF3", "GHI4", "JKL5", "MNO6", "PQRS7", "TUV8", "WXYZ9"},
        {"+0", PUNCTUATION, "ABCÇÂÄÁ2", "DEFÉ3", "GHIİĞÎ4", "JKL5", "MNOÖÓÔ6", "PQRSŞ7", "TUVÜÛÚ8", "WXYZ9"},
        {"+0", PUNCTUATION, "АБВГ2", "ДЕЁЖЗ3", "ИЙКЛ4", "МНОП5", "РСТУ6", "ФХЦЧ7", "ШЩЪЫ8", "ЬЭЮЯ9"},
        {"+ـ@x$٪=\\«»٠0", "-؟!،.:\"؛()١1", "جچحخ٢2", "ابپتثىآ٣3", "طظعغ٤4", "سشصض٥5",
            "دذرزژ٦6", "ويءةأإئؤ٧7", "منه٨8", "فقكگل٩9"},
        {"+0", PUNCTUATION, "АБВГҐ2", "ДЕЁЖЗЄ3", "ИЙКЛІЇ4", "МНОП5", "РСТУ6", "ФХЦЧ7", "ШЩЪЫ8", "ЬЭЮЯ9"},
        {"+0ΘΞΨΩ", PUNCTUATION, "ABCÅÄÆàÇ2Γ", "DEFèÉ3ΔΦ", "GHIì4", "JKL5Λ", "MNOÑÖØò6",
            "PQRSß7ΠΣ", "TUVÜù8", "WXYZ9"},
        {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"}
    };
    private static final String[][] LOWER = lowerGroups();

    private static String[][] lowerGroups() {
        String[][] groups = new String[UPPER.length][10];
        for (int mode = 0; mode < groups.length; mode++) {
            for (int digit = 0; digit < 10; digit++) {
                char[] letters = UPPER[mode][digit].toCharArray();
                for (int i = 0; i < letters.length; i++) {
                    char c = letters[i];
                    // Keep GSM Greek symbols fixed and each tap exactly one UTF-16 unit.
                    if (mode == 5 && c >= 'Γ' && c <= 'Ω') continue;
                    letters[i] = mode == 1 && c == 'I' ? 'ı' : Character.toLowerCase(c);
                }
                groups[mode][digit] = new String(letters);
            }
        }
        return groups;
    }

    /** Returns the tap cycle for a digit 0..9, or empty for an invalid index. */
    public static String group(int mode, int digit, boolean upper) {
        if (mode < 0 || mode >= UPPER.length || digit < 0 || digit > 9) return "";
        return (upper ? UPPER : LOWER)[mode][digit];
    }

    /** One digit per supported character in either case. Reject the entire word on a miss. */
    public static String signature(int mode, String word) {
        if (mode < 0 || mode >= UPPER.length || word == null) return "";
        StringBuilder digits = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            int digit = 0;
            while (digit < 10 && LOWER[mode][digit].indexOf(c) < 0 && UPPER[mode][digit].indexOf(c) < 0) {
                digit++;
            }
            if (digit == 10) return "";
            digits.append((char) ('0' + digit));
        }
        return digits.toString();
    }
}
