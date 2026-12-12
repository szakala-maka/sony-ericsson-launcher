package dev.k770.nativeui.swf;

import java.io.IOException;
import java.util.Arrays;
import dev.k770.nativeui.swf.SwfTimeline.Instance;

/** Graphics from Aperture_desktop. The launcher owns focus input, localized titles and dispatch. */
final class DesktopAnimation extends ThemeMovie {
    private final Spiral spiral = new Spiral(32);
    private final Instance[] icons = track(27, 1), fades = track(28, 1);
    private final Instance[] camera = track(45, 1), glow = track(45, 2);
    private final Instance grid, title;
    private final long[] changes = new long[12];
    private int selected = -1;
    private long previousTick = -1;
    private double x, y;

    DesktopAnimation(byte[] original) throws IOException {
        super(Source.DESKTOP.parse(original));
        SwfTimeline.Snapshot root = SwfTimeline.sample(movie.root, 1);
        grid = root.displayList.get(1);
        title = root.displayList.get(12);
    }

    private static int centerX(int index) { return 50 + 70 * (index % 3); }
    private static int centerY(int index) { return 77 + 58 * (index / 3); }

    void frame(Sink sink, long tick, int index) {
        if (index < 0 || index >= icons.length) throw new IllegalArgumentException("Invalid desktop index");
        if (tick < previousTick || selected == -1) {
            Arrays.fill(changes, -1);
            changes[index] = 0;
            selected = index;
            x = y = 0;
            previousTick = 0;
        }
        // Sprite 38 halves the remaining distance to the focused icon each tick.
        // Consume skipped ticks at the old focus and apply a new target on this tick.
        long skipped = tick - previousTick;
        if (index != selected) {
            if (skipped > 1) approach(skipped - 1);
            changes[selected] = changes[index] = tick;
            selected = index;
            if (skipped > 0) approach(1);
        } else {
            approach(skipped);
        }
        previousTick = tick;

        sink.shape(grid.characterId, pose.start(0, 0, 0, 1).place(grid));
        drawSpiral(sink, tick);
        if (index == 3) {
            int frame = (int) Math.min(tick - changes[index], camera.length - 1);
            sink.shape(camera[frame].characterId, pose.start(0, 0, 0, 1).place(title).place(camera[frame]));
            if (glow[frame] != null)
                sink.shape(glow[frame].characterId, pose.start(0, 0, 0, 1).place(title).place(glow[frame]));
        }
        // Cloned icons are above the static grid and spiral. Preserve depth ordering
        // even during rapid focus changes with several simultaneous deselect fades.
        for (int i = 0; i < icons.length; i++) {
            if (changes[i] < 0) continue;
            long age = tick - changes[i];
            if (i != selected && age >= 6) continue;
            int frame = i == selected ? 2 + (int) Math.min(3, age) : 6 + (int) age;
            sink.shape(icons[i].characterId, pose.start(centerX(i), centerY(i), 0, 1)
                    .place(fades[frame]).place(icons[i]));
        }
    }

    private void approach(long ticks) {
        double remaining = Math.pow(.5, ticks);
        x = centerX(selected) + (x - centerX(selected)) * remaining;
        y = centerY(selected) + (y - centerY(selected)) * remaining;
    }

    private void drawSpiral(Sink sink, long tick) {
        // The two depth ranges wrap at 90. Only 34 generations can coexist.
        for (int arm = 0; arm < 2; arm++) {
            for (int slot = 0; slot < 90; slot++) {
                int age = (int) ((tick + 89 - slot) % 90);
                if (age >= spiral.lifetime() || age >= tick) continue;
                long birth = tick - age;
                double degrees = ((birth - 1) % 32) * 11.25;
                int angle = (int) (720.5 + (arm == 0 ? -degrees : degrees));
                spiral.draw(sink, birth, age, x - .1, y + .35, angle,
                        arm == 0 ? .70 : .52, 105);
            }
        }
    }
}
