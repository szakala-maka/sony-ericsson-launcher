package dev.k770.nativeui.media;

import android.media.audiofx.*;
import java.util.Arrays;

/** Confined to the playback worker. Release before disposing of the associated MediaPlayer. */
@SuppressWarnings("deprecation") // Virtualizer is optional and session-local, including on API 35.
final class SessionEffects {
    private static final int[] FLAT = new int[5];
    private int session;
    private Equalizer equalizer;
    private int[] applied;
    private Virtualizer virtualizer;

    SessionEffects() {}

    String apply(int sessionId, int[] gains, boolean stereo) {
        if (gains == null || gains.length != FLAT.length) {
            release();
            return "Invalid equalizer settings";
        }
        boolean eq = !Arrays.equals(gains, FLAT);
        if (sessionId <= 0) {
            release();
            return eq || stereo ? "Audio session unavailable" : "";
        }
        if (session != sessionId) {
            release();
            session = sessionId;
        }
        boolean eqOk = eq ? applyEqualizer(gains) : dropEqualizer();
        if (!eqOk && eq) dropEqualizer();
        boolean stereoOk = stereo ? applyStereo() : dropStereo();
        if (!stereoOk && stereo) dropStereo();
        if ((!eq && !eqOk) || (!stereo && !stereoOk)) return "Could not turn off audio effects";
        if (!eqOk && !stereoOk) return "Equalizer and stereo widening unavailable";
        if (!eqOk) return "Equalizer unavailable";
        return stereoOk ? "" : "Stereo widening unavailable on this output";
    }

    private boolean applyEqualizer(int[] gains) {
        try {
            if (equalizer == null) equalizer = acquire(new Equalizer(0, session));
            if (!equalizer.hasControl()) return false;
            if (Arrays.equals(applied, gains) && equalizer.getEnabled()) return true;

            short count = equalizer.getNumberOfBands();
            short[] range = equalizer.getBandLevelRange();
            if (count < 1 || range == null || range.length < 2 || range[0] >= range[1]) return false;
            for (short band = 0; band < count; band++) {
                long level = levelFor(gains, band, count);
                equalizer.setBandLevel(band, (short) Math.max(range[0], Math.min(range[1], level)));
            }
            if (!enable(equalizer)) return false;
            applied = gains.clone();
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    // The five controls specify order, not frequencies. Average overlapping bands when
    // reducing so a boost on the second or fourth slider isn't skipped on a 3-band EQ.
    private static long levelFor(int[] gains, int band, int count) {
        if (count < gains.length) {
            int start = band * gains.length;
            int end = start + gains.length;
            long sum = 0;
            for (int i = start / count; i * count < end; i++) {
                int overlap = Math.min(end, (i + 1) * count) - Math.max(start, i * count);
                sum += (long) gains[i] * overlap;
            }
            return Math.round((double) sum / gains.length);
        }
        double position = (double) band * (gains.length - 1) / (count - 1);
        int low = (int) position;
        int high = Math.min(low + 1, gains.length - 1);
        return Math.round(gains[low] + (position - low) * ((double) gains[high] - gains[low]));
    }

    private boolean applyStereo() {
        try {
            if (virtualizer == null) {
                virtualizer = acquire(new Virtualizer(0, session));
                if (virtualizer.getStrengthSupported()) virtualizer.setStrength((short) 500);
            }
            if (!enable(virtualizer)) return false;
            int mode = virtualizer.getVirtualizationMode();
            return mode == Virtualizer.VIRTUALIZATION_MODE_BINAURAL
                || mode == Virtualizer.VIRTUALIZATION_MODE_TRANSAURAL;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    // Android can share an engine between handles. Leave an already active engine alone.
    private static <T extends AudioEffect> T acquire(T effect) {
        try {
            if (!effect.hasControl() || effect.getEnabled()) throw new IllegalStateException();
            return effect;
        } catch (RuntimeException unavailable) {
            effect.release();
            throw unavailable;
        }
    }

    private static boolean enable(AudioEffect effect) {
        return effect.hasControl() && (effect.getEnabled()
            || (effect.setEnabled(true) == AudioEffect.SUCCESS && effect.getEnabled()));
    }

    private static boolean detach(AudioEffect effect) {
        if (effect == null) return true;
        boolean ok = true;
        try {
            if (effect.hasControl() && effect.getEnabled()) {
                ok = effect.setEnabled(false) == AudioEffect.SUCCESS && !effect.getEnabled();
            }
        } catch (RuntimeException unavailable) {
            ok = false;
        }
        try {
            effect.release();
        } catch (RuntimeException unavailable) {
            ok = false;
        }
        return ok;
    }

    private boolean dropEqualizer() {
        boolean ok = detach(equalizer);
        equalizer = null;
        applied = null;
        return ok;
    }

    private boolean dropStereo() {
        boolean ok = detach(virtualizer);
        virtualizer = null;
        return ok;
    }

    void release() {
        dropEqualizer();
        dropStereo();
        session = 0;
    }
}
