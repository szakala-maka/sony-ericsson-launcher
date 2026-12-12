package dev.k770.nativeui.swf;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import static dev.k770.nativeui.swf.SwfMovie.*;
import dev.k770.nativeui.swf.SwfTimeline.Instance;

/** Only the qualified FWS files have native choreography. No actions are evaluated. */
abstract class ThemeMovie {
    enum Source {
        APERTURE(6260, "cec15ffa0c5aaa27b029fbd1b891cd492591e33411de3e8b425a6687b4d0111a"),
        GRID(35318, "95444e99b2caba4487062357b40ebd7329a861de008cedb7a4d21da527f81b40"),
        DESKTOP(83841, "c2ef3957630074cfd26170a6b510ed30defe3e9f06d0d310dba03fd371dd1a1e");

        final int length;
        final String digest;
        Source(int length, String digest) {
            this.length = length;
            this.digest = digest;
        }

        SwfMovie parse(byte[] bytes) throws IOException {
            if (bytes == null || bytes.length != length) throw new IOException("Unsupported SWF size");
            byte[] copy = bytes.clone();
            try {
                byte[] hash = MessageDigest.getInstance("SHA-256").digest(copy);
                for (int i = 0; i < hash.length; i++) {
                    if ((hash[i] & 255) != Integer.parseInt(digest.substring(i * 2, i * 2 + 2), 16))
                        throw new IOException("Unrecognized " + name() + " SWF");
                }
            } catch (NoSuchAlgorithmException e) {
                throw new IOException("SHA-256 unavailable", e);
            }
            return SwfParser.parse(copy);
        }
    }

    /** A single reusable transform from shape twips to stage pixels, valid during draw only. */
    static final class Pose {
        double a, b, c, d, x, y;
        private final ColorTransform[] colors = new ColorTransform[6];
        private int count;

        Pose start(double x, double y, double degrees, double scale) {
            double radians = Math.toRadians(degrees);
            a = d = Math.cos(radians) * scale / 20;
            b = Math.sin(radians) * scale / 20;
            c = -b;
            this.x = x;
            this.y = y;
            count = 0;
            return this;
        }

        Pose place(Instance placement) {
            Matrix m = placement.matrix;
            return place(placement, m.a, m.b, m.c, m.d);
        }

        // _rotation on the named strobeItem replaces the local rotation before scaling.
        Pose rotated(Instance placement, double degrees) {
            Matrix m = placement.matrix;
            double sin = Math.sin(Math.toRadians(degrees)), cos = Math.cos(Math.toRadians(degrees));
            return place(placement, m.a * cos, m.a * sin, -m.d * sin, m.d * cos);
        }

        private Pose place(Instance placement, double ma, double mb, double mc, double md) {
            Matrix m = placement.matrix;
            x += a * m.tx + c * m.ty;
            y += b * m.tx + d * m.ty;
            double oldA = a, oldB = b;
            a = oldA * ma + c * mb;
            b = oldB * ma + d * mb;
            c = oldA * mc + c * md;
            d = oldB * mc + d * md;
            colors[count++] = placement.color;
            return this;
        }

        int color(int argb) {
            for (int i = count - 1; i >= 0; i--) argb = colors[i].apply(argb);
            return argb;
        }
    }

    interface Sink {
        void shape(int id, Pose pose);
    }

    final SwfMovie movie;
    final Pose pose = new Pose();
    final int background;

    ThemeMovie(SwfMovie movie) {
        this.movie = movie;
        background = SwfTimeline.sample(movie.root, 0).background;
    }

    // Sample once at decode. The known clips contain inherited moves and color-only tweens.
    final Instance[] track(int spriteId, int depth) {
        Timeline t = ((Sprite) movie.symbols.get(spriteId)).timeline;
        Instance[] result = new Instance[t.frames.size()];
        for (int i = 0; i < result.length; i++)
            result[i] = SwfTimeline.sample(t, i).displayList.get(depth);
        return result;
    }

    final class Spiral {
        private final Instance[] flash, hue, fade;
        private final Instance item, stroke;

        Spiral(int shape) {
            flash = track(shape + 5, 1);
            hue = track(shape + 4, 1);
            fade = track(shape + 3, 1);
            item = track(shape + 2, 1)[0];
            stroke = track(shape + 1, 2)[0];
        }

        int lifetime() {
            return fade.length - 1; // RemoveSprite("../../") on the last frame
        }

        void draw(Sink sink, long birth, int age, double x, double y, double angle,
                  double scale, double itemAngle) {
            // GetTimeSeconds + 1 selects a one-based hue frame, then Play advances it.
            int colorFrame = (int) ((birth / 20 + age) % hue.length);
            pose.start(x, y, angle, scale).place(flash[age]).place(hue[colorFrame])
                    .place(fade[age]).rotated(item, itemAngle).place(stroke);
            sink.shape(stroke.characterId, pose);
        }
    }
}
