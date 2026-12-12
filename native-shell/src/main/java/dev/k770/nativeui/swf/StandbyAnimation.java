package dev.k770.nativeui.swf;

import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import dev.k770.nativeui.swf.SwfTimeline.Instance;

/** Fixed translations of the two standby frame loops. One tick is 50 ms. */
abstract class StandbyAnimation extends ThemeMovie {
    StandbyAnimation(SwfMovie movie) {
        super(movie);
    }

    static StandbyAnimation decode(byte[] original, Random random) throws IOException {
        if (original != null && original.length == Source.GRID.length)
            return new Grid(Source.GRID.parse(original), random.nextLong());
        return new Aperture(Source.APERTURE.parse(original), random);
    }

    abstract void frame(Sink sink, long tick);

    private static final class Grid extends StandbyAnimation {
        final Instance backgroundShape;
        final Instance[] lighting = track(7, 1), lines = track(6, 1), glow = track(6, 6);
        final Random random = new Random(0);
        final long seed;

        Grid(SwfMovie movie, long seed) {
            super(movie);
            this.seed = seed;
            backgroundShape = SwfTimeline.sample(movie.root, 0).displayList.get(1);
        }

        @Override void frame(Sink sink, long tick) {
            sink.shape(backgroundShape.characterId, pose.start(0, 0, 0, 1).place(backgroundShape));
            // Timer starts at 50. The offstage lineBase crosses y=0 immediately. After
            // newLine, it crosses on clone 12 (450 - 12*40), then counts 60 more ticks.
            if (tick < 11) return;
            long wave = (tick - 11) / 71;
            int step = (int) ((tick - 11) % 71);
            random.setSeed(seed + wave * 0x9e3779b97f4a7c15L);
            double angle = (random.nextInt(200) - 100) / 2.0;
            double dx = (random.nextInt(100) - 50) / 100.0;
            // Each clone gets one more position increment than its prototype.
            // Depth 20 is continually replaced below the visible range.
            for (int i = 1; i <= Math.min(step + 1, 19); i++) {
                int frame = step - i + 2; // both clips goto frame index 1 and Play
                if (frame >= lighting.length - 1) continue;
                double x = 120 + (i + 1) * dx, y = 450 - 40 * (i + 1);
                Instance line = lines[frame], light = lighting[frame];
                sink.shape(line.characterId, pose.start(x, y, angle, .8).place(light).place(line));
                if (glow[frame] != null)
                    sink.shape(glow[frame].characterId,
                            pose.start(x, y, angle, .8).place(light).place(glow[frame]));
            }
        }
    }

    private static final class Burst {
        final int divisions, x, y, offset, percent, steps;

        Burst(Random random) {
            int divs = 4 * (4 + random.nextInt(2));
            divisions = random.nextBoolean() ? -divs : divs;
            boolean horizontal = random.nextBoolean(), low = random.nextBoolean();
            x = 100 + (horizontal ? 1 + random.nextInt(60) : low ? 0 : 60);
            y = 60 + (horizontal ? low ? 0 : 120 : 1 + random.nextInt(120));
            offset = random.nextInt(720) - 360;
            percent = random.nextInt(20) + 50;
            steps = divs * 2 * (1 + random.nextInt(4)) + 1; // reset when counter > duration
        }
    }

    private static final class Aperture extends StandbyAnimation {
        final Spiral spiral = new Spiral(2);
        // Precompute a bounded repeating random sequence for constant-cost seeks.
        final Burst[] bursts = new Burst[128];
        final int[] ends = new int[bursts.length];
        final int[] ages = new int[262]; // maximum clipNum 161, second arm offset 100
        final int[] steps = new int[ages.length];
        final Burst[] owners = new Burst[ages.length];

        Aperture(SwfMovie movie, Random random) {
            super(movie);
            int total = 0;
            for (int i = 0; i < bursts.length; i++) {
                bursts[i] = new Burst(random);
                ends[i] = total += bursts[i].steps;
            }
        }

        @Override void frame(Sink sink, long tick) {
            // Frame zero initializes; frame one starts makeclip. A reset leaves older
            // clones alive until their last frame, unless a newer depth replaces them.
            Arrays.fill(ages, -1);
            int period = ends[ends.length - 1];
            for (int age = (int) Math.min(spiral.lifetime(), tick) - 1; age >= 0; age--) {
                int step = (int) ((tick - age - 1) % period);
                int index = Arrays.binarySearch(ends, step + 1);
                if (index < 0) index = -index - 1;
                int clip = step + 1 - (index == 0 ? 0 : ends[index - 1]);
                owners[clip] = owners[clip + 100] = bursts[index];
                ages[clip] = ages[clip + 100] = age;
                steps[clip] = steps[clip + 100] = clip - 1;
            }
            for (int depth = 1; depth < ages.length; depth++) {
                int age = ages[depth];
                if (age < 0) continue;
                Burst burst = owners[depth];
                int step = steps[depth];
                boolean second = depth == step + 101;
                double angle = step * 180.0 / burst.divisions;
                double scale = burst.percent * .01 * Math.pow(1.003, step);
                spiral.draw(sink, tick - age, age, burst.x, burst.y,
                        burst.offset + (second ? angle : -angle),
                        second ? scale / .6 : scale, second ? -90 : 90);
            }
        }
    }
}
