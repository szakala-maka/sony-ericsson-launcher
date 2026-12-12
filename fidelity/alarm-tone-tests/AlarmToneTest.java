package dev.k770.nativeui.organizer;

import android.media.AudioManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Host-only checks. Android ringer constants are inlined at compile time. */
public final class AlarmToneTest {
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void original(Path main, String filename, String raw) throws Exception {
        AlarmTone tone = AlarmTone.forSignal(filename);
        check(filename.equals(tone.filename), filename);
        String key = raw.substring(0, raw.lastIndexOf('.'));
        String expected = "android.resource://dev.k770.launcher/raw/" + key;
        check(expected.equals(tone.resourceUri("dev.k770.launcher")), "Incorrect resource for " + filename);
        check(tone.channelId().equals("sony-organizer-alarms-v1-" + key), "Changed channel for " + filename);
        byte[] source = Files.readAllBytes(main.resolve("assets/sony/sounds").resolve(filename));
        byte[] resource = Files.readAllBytes(main.resolve("res/raw").resolve(raw));
        check(source.length > 0 && Arrays.equals(source, resource), "Missing or altered copy of " + filename);
    }

    private static void recovered(Path main, String filename, String raw, String digest) throws Exception {
        AlarmTone tone = AlarmTone.forSignal(filename);
        check(filename.equals(tone.filename), filename);
        check(tone.resourceUri("test").equals("android.resource://test/raw/" + raw.split("[.]")[0]), raw);
        byte[] source = Files.readAllBytes(main.resolve("res/raw").resolve(raw));
        byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(source);
        check(String.format("%064x", new java.math.BigInteger(1,hash)).equals(digest), filename);
    }

    public static void main(String[] args) throws Exception {
        Path main = Paths.get(args[0]);
        original(main, "Wonderful alarm.m4a", "alarm_wonderful.m4a");
        original(main, "Sony Ericsson.mid", "alarm_sony_ericsson.mid");
        original(main, "MusicDJ demo.mid", "alarm_musicdj_demo.mid");
        original(main, "reminder.3gp", "alarm_reminder.3gp");
        original(main, "timer.3gp", "alarm_timer.3gp");

        recovered(main, "Climb message.m4a", "alarm_climb_message.m4a", "5dc4283cd59ea0c276a5305225368ff1be6fc70899c26f617af471cf7c477a56");
        recovered(main, "Drops message.m4a", "alarm_drops_message.m4a", "c83f5cea35934bd1b14cad85157fa3920a74935dc34bc5156f26e268ca328e15");
        recovered(main, "Bless you.amr", "alarm_bless_you.amr", "08d8fb7f0a3f6604f28260760b47cb34f9a3b1aa607d8a0170ef9334f854335a");
        recovered(main, "Goal.amr", "alarm_goal.amr", "dfecb2270566f9403718408d077a52d6808954b890456e212c69f36d7bfe6692");
        recovered(main, "Hey beautiful.amr", "alarm_hey_beautiful.amr", "790ea55ed51454ea2d1b00277285c72a6a807b2c9516e9f5b123a71944224d17");
        recovered(main, "Jackpot.amr", "alarm_jackpot.amr", "69642dc23c772caaea1b104dc61c18ff47e00f12cb4554e08b54857bd0c17c41");
        recovered(main, "Stop.amr", "alarm_stop.amr", "66e9bcdf4022d05e94cdcf651c38c6d76aa3e9db2361289c4dd7108d49e8328a");
        for (String invalid : new String[]{null, "", "../timer.3gp", "C:\\timer.3gp", "timer.3gp?x",
                "timer.3gp\0", "TIMER.3gp", "content://evil/timer.3gp", "other.mid", "silent", "vibrate"}) {
            check(AlarmTone.forSignal(invalid) == AlarmTone.DEFAULT, "Untrusted signal " + invalid);
        }
        check("sony-organizer-alarms-v1".equals(AlarmTone.DEFAULT.channelId()), "Legacy channel");
        Set<String> channels = new HashSet<>();
        for (AlarmTone tone : AlarmTone.values()) {
            check(channels.add(tone.channelId()), "Duplicate channel " + tone);
            check(tone.muted() == (tone == AlarmTone.SILENT || tone == AlarmTone.VIBRATE), "Quiet mode " + tone);
            if (tone == AlarmTone.DEFAULT || tone.muted()) {
                check(tone.resourceUri("test") == null, "Unexpected URI " + tone);
            }
            if (tone.muted()) continue;
            check(tone.inMode(false, AudioManager.RINGER_MODE_NORMAL) == tone, "Normal " + tone);
            check(tone.inMode(false, AudioManager.RINGER_MODE_VIBRATE) == AlarmTone.VIBRATE, "Vibrate " + tone);
            check(tone.inMode(false, AudioManager.RINGER_MODE_SILENT) == AlarmTone.SILENT, "Silent " + tone);
            check(tone.inMode(false, -1) == AlarmTone.SILENT, "Unknown mode " + tone);
            check(tone.inMode(true, AudioManager.RINGER_MODE_NORMAL) == tone, "Normal allowed " + tone);
            check(tone.inMode(true, AudioManager.RINGER_MODE_VIBRATE) == tone, "Vibrate allowed " + tone);
            check(tone.inMode(true, AudioManager.RINGER_MODE_SILENT) == tone, "Silent allowed " + tone);
        }
        check(channels.size() == 15, "Unexpected channel count");
        System.out.println("PASS twelve original sounds, stable URIs, bounded channels, fallback and ringer policy");
    }
}
