package dev.k770.nativeui.media;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.Equalizer;
import android.media.audiofx.Virtualizer;

public final class SessionEffectsTest {
    private static final int[] FLAT = new int[5];
    private static final int[] CURVE = {-400, -200, 0, 200, 400};
    private static int checks;

    private static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("Session effects check " + checks);
    }

    private static void levels(int... expected) {
        short[] actual = Equalizer.last.levels;
        check(actual.length == expected.length);
        for (int i = 0; i < actual.length; i++) check(expected[i] == actual[i]);
    }

    private static void bands() {
        SessionEffects effects = new SessionEffects();
        check(effects.apply(0, CURVE, true).contains("session"));
        check(effects.apply(-1, FLAT, true).contains("session"));
        check(effects.apply(1, FLAT, false).isEmpty());
        check(effects.apply(1, null, false).contains("Invalid"));
        check(effects.apply(1, new int[6], true).contains("Invalid"));
        check(AudioEffect.instances == 0);

        int[] gains = {Integer.MIN_VALUE, -300, 10, 250, Integer.MAX_VALUE};
        check(effects.apply(1, gains, false).isEmpty());
        Equalizer eq = Equalizer.last;
        levels(-900, -300, 10, 250, 600);
        check(gains[0] == Integer.MIN_VALUE && gains[4] == Integer.MAX_VALUE);
        check(effects.apply(1, gains.clone(), false).isEmpty());
        check(eq == Equalizer.last && eq.enables == 1 && eq.writes == 5);
        gains[1] = -250;
        check(effects.apply(1, gains, false).isEmpty());
        levels(-900, -250, 10, 250, 600);
        eq.enabled = false;
        check(effects.apply(1, gains, false).isEmpty() && eq.enables == 2);

        Equalizer.count = 9;
        check(effects.apply(2, CURVE, false).isEmpty());
        check(eq.disables == 1 && eq.releases == 1);
        levels(-400, -300, -200, -100, 0, 100, 200, 300, 400);
        check(effects.apply(2, new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0, 0}, false).isEmpty());
        levels(-900, 0, 600, 600, 0, 0, 0, 0, 0);

        Equalizer.count = 3;
        check(effects.apply(3, new int[]{0, 500, 0, -250, 0}, false).isEmpty());
        levels(200, 50, -100);
        Equalizer.count = 1;
        check(effects.apply(4, new int[]{500, 0, 0, 0, 0}, false).isEmpty());
        levels(100);
        Equalizer.count = 0;
        check(effects.apply(5, CURVE, false).contains("Equalizer"));
        check(Equalizer.last.releases == 1);
        Equalizer.count = 5;
        Equalizer.range = new short[]{100, -100};
        check(effects.apply(5, CURVE, false).contains("Equalizer"));
        check(Equalizer.last.releases == 1 && Equalizer.last.writes == 0);
        Equalizer.range = new short[]{-900, 600};
        effects.release();
    }

    private static void lifecycle() {
        SessionEffects effects = new SessionEffects();
        check(effects.apply(11, CURVE, true).isEmpty());
        Equalizer eq = Equalizer.last;
        Virtualizer stereo = Virtualizer.last;
        check(eq.session == 11 && stereo.session == 11);
        check(effects.apply(11, CURVE, true).isEmpty());
        check(stereo == Virtualizer.last && stereo.enables == 1 && stereo.writes == 1);
        check(effects.apply(11, FLAT, true).isEmpty());
        check(eq.releases == 1 && !eq.enabled && stereo.enabled);
        check(effects.apply(12, CURVE, true).isEmpty());
        check(stereo.releases == 1 && !stereo.enabled);
        eq = Equalizer.last;
        stereo = Virtualizer.last;
        check(eq.session == 12 && stereo.session == 12);
        check(effects.apply(12, CURVE, false).isEmpty());
        check(stereo.releases == 1 && eq.enabled && eq.writes == 5);
        check(effects.apply(0, CURVE, true).contains("session"));
        check(eq.releases == 1 && !eq.enabled);

        Virtualizer.adjustable = false;
        Virtualizer.mode = 3; // Transaural
        check(effects.apply(13, FLAT, true).isEmpty());
        check(Virtualizer.last.writes == 0 && Virtualizer.last.enabled);
        Virtualizer.mode = 0; // Output route no longer supports virtualization.
        check(effects.apply(13, FLAT, true).contains("Stereo"));
        check(Virtualizer.last.releases == 1 && !Virtualizer.last.enabled);
        Virtualizer.mode = 2;
        Virtualizer.adjustable = true;
        check(effects.apply(13, CURVE, true).isEmpty());
        Equalizer.last.failDisable = true;
        check(effects.apply(13, FLAT, false).contains("turn off"));
        check(Equalizer.last.releases == 1 && Virtualizer.last.releases == 1);
        check(effects.apply(13, FLAT, false).isEmpty());
        check(effects.apply(13, CURVE, true).isEmpty());
        Equalizer.last.failDisable = true;
        Equalizer.last.failRelease = true;
        effects.release();
        effects.release();
        check(Equalizer.last.releases == 1 && Virtualizer.last.releases == 1);
        check(!Virtualizer.last.enabled);
    }

    private static void failures() {
        SessionEffects effects = new SessionEffects();
        AudioEffect.initialControl = false;
        check(effects.apply(21, CURVE, true).contains("and stereo"));
        check(Equalizer.last.releases == 1 && Virtualizer.last.releases == 1);
        check(Equalizer.last.writes == 0 && Virtualizer.last.writes == 0);
        AudioEffect.initialControl = true;
        AudioEffect.initialEnabled = true;
        check(effects.apply(21, CURVE, true).contains("and stereo"));
        check(Equalizer.last.enabled && Virtualizer.last.enabled);
        check(Equalizer.last.writes == 0 && Virtualizer.last.writes == 0);
        AudioEffect.initialEnabled = false;

        Virtualizer.unsupported = true;
        check(effects.apply(21, CURVE, true).contains("Stereo"));
        Equalizer eq = Equalizer.last;
        check(eq.enabled && eq.releases == 0);
        Virtualizer.unsupported = false;
        Virtualizer.rejectEnable = true;
        check(effects.apply(21, CURVE, true).contains("Stereo"));
        check(Virtualizer.last.releases == 1);
        Virtualizer.rejectEnable = false;
        Virtualizer.ignoreEnable = true;
        check(effects.apply(21, CURVE, true).contains("Stereo"));
        check(Virtualizer.last.releases == 1);
        Virtualizer.ignoreEnable = false;
        check(effects.apply(21, CURVE, true).isEmpty());
        check(eq == Equalizer.last && eq.writes == 5);

        Virtualizer stereo = Virtualizer.last;
        eq.failBand = 2;
        check(effects.apply(21, new int[]{1, 2, 3, 4, 5}, true).contains("Equalizer"));
        check(eq.releases == 1 && !eq.enabled && stereo.enabled);
        Equalizer.denied = true;
        check(effects.apply(21, CURVE, true).contains("Equalizer"));
        check(stereo == Virtualizer.last && stereo.releases == 0);
        Equalizer.denied = false;
        check(effects.apply(21, CURVE, true).isEmpty());
        eq = Equalizer.last;
        eq.control = false;
        stereo.control = false;
        check(effects.apply(21, CURVE, true).contains("and stereo"));
        check(eq.releases == 1 && stereo.releases == 1);
        check(eq.disables == 0 && stereo.disables == 0);
        effects.release();
    }

    public static void main(String[] args) {
        bands();
        lifecycle();
        failures();
        System.out.println("SessionEffectsTest passed: " + checks + " checks");
    }
}
