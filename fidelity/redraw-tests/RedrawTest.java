package dev.k770.nativeui;

/** Run with the production MenuMotion class and a Java 8-compatible compiler. */
public final class RedrawTest {
    private static int checks;
    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
        checks++;
    }

    private static void deadline(MenuMotion m, long ms) {
        check(!m.animating(), "unexpected motion");
        check(m.nextFrameDelay(false) == ms, "expected " + ms + " got " + m.nextFrameDelay(false));
        check(m.nextFrameDelay(true) == Math.min(ms, 50), "wallpaper must keep advancing");
    }

    private static void pulses(boolean drawer) {
        MenuMotion m = new MenuMotion();
        MenuMotion.Grid grid = drawer ? m.apps : m.grid;
        m.begin(0);
        grid.sample(4);
        check(m.animating(), "entry");
        m.begin(340);
        grid.sample(4);
        deadline(m, 670);
        m.begin(1010);
        grid.sample(4);
        check(m.animating(), "pulse wake");
        m.begin(1220);
        grid.sample(4);
        check(m.animating() && grid.focusScale < .7f, "first pulse");
        m.begin(1390);
        grid.sample(4);
        deadline(m, 1000);
        m.begin(2390);
        grid.sample(4);
        deadline(m, 240);
        m.begin(2630);
        grid.sample(4);
        check(m.animating(), "next pulse");
        m.begin(2700);
        grid.sample(5);
        check(m.animating() && grid.previous == 4, "D-pad during pulse");
        m.begin(2880);
        grid.sample(5);
        deadline(m, 1000);
        m.begin(3880);
        grid.sample(5);
        check(m.animating(), "pulse after move");
        m.reset();
        deadline(m, 1000);
        m.begin(9000);
        grid.sample(5);
        check(m.animating() && grid.previous == -1, "resume");
    }

    private static void labels() {
        MenuMotion m = new MenuMotion();
        m.begin(100);
        check(m.list.pan(1, "first", 10) == 0, "start");
        deadline(m, 1000);
        m.begin(1081);
        m.list.pan(1, "first", 10);
        deadline(m, 19);
        m.begin(1200);
        check(m.list.pan(1, "first", 10) == 5 && m.animating(), "forward");
        m.begin(1300);
        check(m.list.pan(1, "first", 10) == 10, "right edge");
        deadline(m, 800);
        m.begin(2130);
        check(m.list.pan(1, "first", 10) == 9 && m.animating(), "reverse");
        m.begin(2300);
        check(m.list.pan(1, "first", 10) == 0, "left edge");
        deadline(m, 1000);
        m.begin(3180);
        m.list.pan(2, "second", 10);
        deadline(m, 1000);
        m.begin(4000);
        m.list.pan(2, "second", 10);
        m.panel.pan(1, "overlay", 40);
        deadline(m, 180);
        m.begin(4010);
        m.list.pan(2, "second", 0);
        deadline(m, 1000);
    }

    public static void main(String[] args) {
        pulses(false);
        pulses(true);
        labels();
        System.out.println("PASS " + checks + " redraw timing checks");
    }
}
