package dev.k770.nativeui.remote;

/** Fixed guide entries in the order of the original Desktop, MediaPlayer and Presenter KCFs. */
final class RemoteProfile {
    static final int DESKTOP = 0, MEDIA = 1, PRESENTER = 2;
    static final int VOL_UP = 1001, VOL_DOWN = 1002;

    private static final class Shortcut {
        final int key, modifiers, usage;
        final String label;

        Shortcut(int key, String label, int modifiers, int usage) {
            this.key = key;
            this.label = label;
            this.modifiers = modifiers;
            this.usage = usage;
        }
    }

    private static final String[] TITLES = {"Desktop", "Media player", "Presenter"};
    private static final Shortcut[][] SHORTCUTS = {
        {
            new Shortcut('1', "Escape", 0x00, 0x29),
            new Shortcut('2', "Up arrow", 0x00, 0x52),
            new Shortcut('3', "Alt+Tab", 0x04, 0x2B),
            new Shortcut('4', "Left arrow", 0x00, 0x50),
            new Shortcut('5', "Enter", 0x00, 0x28),
            new Shortcut('6', "Right arrow", 0x00, 0x4F),
            new Shortcut('7', "F10", 0x00, 0x43),
            new Shortcut('8', "Down arrow", 0x00, 0x51),
            new Shortcut('9', "Alt+Shift+Tab", 0x06, 0x2B),
            new Shortcut('*', "Ctrl+Alt+1", 0x05, 0x1E),
            new Shortcut('0', "Ctrl+Alt+2", 0x05, 0x1F),
            new Shortcut('#', "Left GUI", 0x08, 0x00)
        },
        {
            new Shortcut('1', "Rewind", 0x03, 0x05),
            new Shortcut('2', "Play", 0x01, 0x13),
            new Shortcut('3', "Fast forward", 0x03, 0x09),
            new Shortcut('4', "Previous", 0x01, 0x05),
            new Shortcut('5', "Stop", 0x01, 0x16),
            new Shortcut('6', "Next", 0x01, 0x09),
            new Shortcut('7', "Mute", 0x00, 0x41),
            new Shortcut(VOL_UP, "Volume up", 0x00, 0x43),
            new Shortcut(VOL_DOWN, "Volume down", 0x00, 0x42)
        },
        {
            new Shortcut('1', "First slide", 0x00, 0x4A),
            new Shortcut('2', "Start show", 0x00, 0x3E),
            new Shortcut('3', "Last slide", 0x00, 0x4D),
            new Shortcut('4', "Black screen", 0x00, 0x05),
            new Shortcut('5', "End show", 0x00, 0x29),
            new Shortcut('6', "White screen", 0x00, 0x1A),
            new Shortcut(VOL_UP, "Next step", 0x00, 0x4E),
            new Shortcut(VOL_DOWN, "Previous step", 0x00, 0x4B)
        }
    };

    private RemoteProfile() {}

    static String title(int profile) {
        return profile >= 0 && profile < TITLES.length ? TITLES[profile] : "";
    }

    static int[] keys(int profile) {
        if (profile < 0 || profile >= SHORTCUTS.length) return new int[0];
        Shortcut[] entries = SHORTCUTS[profile];
        int[] keys = new int[entries.length];
        for (int i = 0; i < entries.length; i++) keys[i] = entries[i].key;
        return keys;
    }

    private static Shortcut find(int profile, int key) {
        if (profile < 0 || profile >= SHORTCUTS.length) return null;
        for (Shortcut entry : SHORTCUTS[profile]) {
            if (entry.key == key) return entry;
        }
        return null;
    }

    static String label(int profile, int key) {
        Shortcut entry = find(profile, key);
        return entry == null ? "" : entry.label;
    }

    static int modifiers(int profile, int key) {
        Shortcut entry = find(profile, key);
        return entry == null ? 0 : entry.modifiers;
    }

    static int usage(int profile, int key) {
        Shortcut entry = find(profile, key);
        return entry == null ? 0 : entry.usage;
    }

    static boolean mapped(int profile, int key) {
        // Desktop # is a modifier-only shortcut with usage 0.
        return find(profile, key) != null;
    }
}
