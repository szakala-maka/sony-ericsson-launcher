package dev.k770.nativeui.mms;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Looper;
import java.io.File;
import java.util.Arrays;

public final class VoiceRecorderTest {
    private static final Looper MAIN = Looper.getMainLooper();
    private static final byte[] FRAME = new byte[38];
    static {
        System.arraycopy(new byte[]{'#','!','A','M','R','\n',0x3c}, 0, FRAME, 0, 7);
        FRAME[37] = 77;
    }

    private static final class Events implements VoiceCapture.Listener {
        String history = "";
        @Override public void started() { Looper.requireMain(); history += "S"; }
        @Override public void level(int value) {
            Looper.requireMain();
            check(value == 2345);
            history += "L";
        }
        @Override public void ready(byte[] result) {
            Looper.requireMain();
            check(Arrays.equals(result, FRAME));
            history += "R";
        }
        @Override public void failed(String reason) {
            Looper.requireMain();
            check(reason.equals("Recording failed"));
            history += "F";
        }
        void expect(String expected) {
            if (!history.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + history);
        }
    }

    private final Context context = new Context();
    private final VoiceRecorder recorder = new VoiceRecorder(context);
    private final File cache;

    private VoiceRecorderTest(File cache) {
        this.cache = cache;
        check(cache.mkdir());
        context.cache = cache;
        MediaRecorder.payload = FRAME;
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private Events begin(int cap) {
        Events events = new Events();
        recorder.start(cap, events);
        Looper.worker.drain();
        events.expect("");
        return events;
    }

    private void verify(Events events, String expected) {
        Looper.worker.drain();
        MAIN.drain();
        events.expect(expected);
        check(Looper.worker.idle() && MAIN.idle());
        MediaRecorder last = MediaRecorder.last;
        if (last != null) check(last.released && !last.fd.valid());
        check(cache.list().length == 0);
        MediaRecorder.fail = "";
        MediaRecorder.payload = FRAME;
    }

    private void recording() {
        Events events = begin(Integer.MAX_VALUE);
        MediaRecorder first = MediaRecorder.last;
        check(first.context == context && first.cap == 96006);
        Looper.worker.advance(99);
        MAIN.drain();
        events.expect("S");
        Looper.worker.advance(101);
        recorder.stop();
        recorder.stop();
        verify(events, "SLLR");
        check(first.stopped);
        Build.VERSION.SDK_INT = 26;
        events = begin(38);
        check(MediaRecorder.last.context == null && MediaRecorder.last.cap == 38);
        recorder.stop();
        verify(events, "SR");
        Build.VERSION.SDK_INT = 35;
    }

    private void limits() {
        for (int what : new int[]{800, 801}) {
            Events events = begin(1000);
            MediaRecorder.fail = "stop"; // Native recorder already stopped.
            MediaRecorder.last.info(802);
            Looper.worker.drain();
            check(!MediaRecorder.last.released);
            MediaRecorder.last.info(what);
            MediaRecorder.last.error();
            recorder.stop();
            verify(events, "SR");
        }
        MediaRecorder.fail = "meter";
        Events events = begin(1000);
        Looper.worker.advance(59999);
        check(MediaRecorder.last.samples == 1 && !MediaRecorder.last.released);
        MediaRecorder.fail = "stop"; // Native limit and local deadline can race.
        Looper.worker.advance(1);
        verify(events, "SR");
    }

    private void failures() {
        verify(begin(6), "F");
        context.cache = null;
        verify(begin(100), "F");
        context.cache = cache;
        for (String stage : new String[]{"prepare", "start", "stop"}) {
            MediaRecorder.fail = stage;
            Events events = begin(100);
            recorder.stop();
            verify(events, stage.equals("stop") ? "SF" : "F");
        }
        for (int size : new int[]{0, 6, 39, 96007}) {
            MediaRecorder.payload = new byte[size];
            Events events = begin(size == 96007 ? Integer.MAX_VALUE : 38);
            recorder.stop();
            verify(events, "SF");
        }
        Events events = begin(100);
        MediaRecorder.last.error();
        MediaRecorder.last.info(801);
        verify(events, "SF");
    }

    private void cancellation() {
        Events events = new Events();
        MediaRecorder prior = MediaRecorder.last;
        recorder.start(100, events);
        recorder.cancel();
        verify(events, "");
        check(prior == MediaRecorder.last);

        MediaRecorder.preparing = () -> {
            new android.os.Handler(MAIN).post(recorder::cancel);
            MAIN.drain();
        };
        verify(begin(100), "");
        MediaRecorder.preparing = null;
        check(!MediaRecorder.last.started);

        for (String stage : new String[]{"release", "ready", "error"}) {
            events = begin(100);
            Looper.worker.advance(100);
            if (stage.equals("ready")) recorder.stop();
            if (stage.equals("error")) MediaRecorder.last.error();
            if (stage.equals("release")) MediaRecorder.fail = "release";
            Looper.worker.drain(); // started, level and any terminal event await main delivery
            recorder.cancel();
            verify(events, "");
        }

        Events old = begin(100);
        MediaRecorder stale = MediaRecorder.last;
        Events next = begin(100);
        stale.info(801);
        stale.error();
        recorder.stop();
        verify(next, "SR");
        old.expect("");

        events = begin(100);
        recorder.close();
        recorder.close();
        recorder.start(100, events);
        verify(events, "");
        check(Looper.worker.closed());
    }

    public static void main(String[] args) {
        VoiceRecorderTest test = new VoiceRecorderTest(new File(args[0], "cache"));
        test.recording();
        test.limits();
        test.failures();
        test.cancellation();
        System.out.println("PASS VoiceRecorder settings, metering, stop, limits, failures, cancellation and cleanup");
    }
}
