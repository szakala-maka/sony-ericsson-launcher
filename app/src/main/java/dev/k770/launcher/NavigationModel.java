package dev.k770.launcher;

/** Platform-free keypad rules, shared by the UI and the host regression checks. */
public final class NavigationModel {
    private NavigationModel() {}
    public static int gridMove(int index, int dx, int dy, int columns, int count) {
        if (count <= 0 || columns <= 0) return 0;
        int rows = (count + columns - 1) / columns;
        int row = Math.max(0, Math.min(index, count - 1)) / columns;
        int col = Math.max(0, Math.min(index, count - 1)) % columns;
        row = (row + dy % rows + rows) % rows;
        int width = Math.min(columns, count - row * columns);
        col = (col + dx % width + width) % width;
        return row * columns + col;
    }
    public static boolean matches(String label, String query) {
        String text = label.toLowerCase(java.util.Locale.ROOT);
        String q = query.toLowerCase(java.util.Locale.ROOT).trim();
        if (text.contains(q)) return true;
        if (!q.matches("[2-9]+")) return false;
        StringBuilder digits = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= 'a' && c <= 'z') digits.append("22233344455566677778889999".charAt(c - 'a'));
            else if (Character.isDigit(c)) digits.append(c);
        }
        return digits.toString().startsWith(q);
    }
    public static String componentId(String packageName, String className) { return packageName + "/" + className; }
}
