package dev.k770.nativeui.demo;

public final class DemoSessionTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(!new DemoSession(null, false, 0).requested, "direct launch");
        String play = DemoSession.issuePlay();
        DemoSession live = new DemoSession(play, false, 0);
        check(live.requested, "explicit Play");
        check(!new DemoSession(play, false, 0).requested, "task history must not replay");
        live.pause();
        check(!live.requested, "pause must cancel pending preparation");
        live.seek(-5000, 31713);
        check(live.position == 0, "seek before start");
        live.seek(5000, 31713);
        check(live.position == 5000 && !live.requested, "paused seek");
        DemoSession restored = new DemoSession(DemoSession.issuePlay(), true, live.position);
        check(restored.position == 5000 && !restored.requested, "restore only the bookmark");
        restored.seek(50000, 31713);
        check(restored.position == 31712, "seek past end");
        live.requested = true;
        live.complete();
        check(live.position == 0 && !live.requested, "no loop");
        System.out.println("DemoSession checks passed");
    }
}
