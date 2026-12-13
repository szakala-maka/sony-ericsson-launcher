package dev.k770.nativeui.remote;

import static dev.k770.nativeui.remote.RemoteProfile.*;

public final class RemoteProfileTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void checkMissing(int profile, int key) {
        check(!mapped(profile, key) && "".equals(label(profile, key))
                && modifiers(profile, key) == 0 && usage(profile, key) == 0,
                "Unexpected mapping for profile " + profile + ", key " + key);
    }

    private static String keyName(int key) {
        switch (key) {
            case '*': return "STAR";
            case '#': return "HASH";
            case VOL_UP: return "VOL_UP";
            case VOL_DOWN: return "VOL_DOWN";
            default:
                check(key >= '0' && key <= '9', "Unexpected key " + key);
                return Character.toString((char) key);
        }
    }

    private static void verify(int profile, String name, String expected, String labels, String[] originals) {
        check(name.equals(title(profile)), "Title for " + profile);
        int[] keys = keys(profile);
        String[] guide = labels.split("[|]");
        check(keys.length == guide.length, name + " key count");
        StringBuilder actual = new StringBuilder();
        boolean[] listed = new boolean[VOL_DOWN + 2];
        for (int i = 0; i < keys.length; i++) {
            int key = keys[i];
            String tag = keyName(key);
            check(!listed[key] && mapped(profile, key), name + " mapping " + tag);
            listed[key] = true;
            check(guide[i].equals(label(profile, key)), name + " label " + tag);
            if (i > 0) actual.append(' ');
            actual.append(String.format("%s:%02X%02X", tag, modifiers(profile, key), usage(profile, key)));
        }
        check(expected.contentEquals(actual), name + " shortcuts " + actual);
        if (originals.length != 0) {
            check(originals[profile].contentEquals(actual),
                    name + " KCF " + originals[profile] + " differs from " + actual);
        }
        for (int key = 0; key < listed.length; key++) {
            if (!listed[key]) checkMissing(profile, key);
        }
        checkMissing(profile, -1);
        checkMissing(profile, Integer.MAX_VALUE);
        keys[0] = 0;
        check(keys(profile)[0] == '1', name + " leaked keys");
    }

    public static void main(String[] args) {
        check(args.length == 0 || args.length == 3, "Expected zero or three KCF maps");
        check(DESKTOP == 0 && MEDIA == 1 && PRESENTER == 2, "Profile IDs");
        check(VOL_UP == 1001 && VOL_DOWN == 1002, "Volume IDs");
        // KCF key name followed by the modifier byte and usage byte, in file order.
        verify(DESKTOP, "Desktop",
                "1:0029 2:0052 3:042B 4:0050 5:0028 6:004F 7:0043 8:0051 9:062B STAR:051E 0:051F HASH:0800",
                "Escape|Up arrow|Alt+Tab|Left arrow|Enter|Right arrow|F10|Down arrow|Alt+Shift+Tab|Ctrl+Alt+1|Ctrl+Alt+2|Left GUI", args);
        verify(MEDIA, "Media player",
                "1:0305 2:0113 3:0309 4:0105 5:0116 6:0109 7:0041 VOL_UP:0043 VOL_DOWN:0042",
                "Rewind|Play|Fast forward|Previous|Stop|Next|Mute|Volume up|Volume down", args);
        verify(PRESENTER, "Presenter",
                "1:004A 2:003E 3:004D 4:0005 5:0029 6:001A VOL_UP:004E VOL_DOWN:004B",
                "First slide|Start show|Last slide|Black screen|End show|White screen|Next step|Previous step", args);
        for (int profile : new int[]{Integer.MIN_VALUE, -1, 3, Integer.MAX_VALUE}) {
            check("".equals(title(profile)) && keys(profile).length == 0, "Invalid profile " + profile);
            checkMissing(profile, '1');
            checkMissing(profile, VOL_UP);
        }
        System.out.println("PASS RemoteProfile: 3 profiles, 29 shortcuts, labels, invalid inputs, key copies"
                + (args.length == 0 ? "" : ", 3 original KCFs"));
    }
}
