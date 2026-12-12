import android.graphics.Canvas;
import dev.k770.nativeui.*;
import dev.k770.nativeui.setup.SetupArtwork;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.Locale;
import javax.imageio.ImageIO;

public final class SetupArtworkTest {
    static final Path EXTRACT = Paths.get("artifacts/android-launcher/fidelity-resources/extracted-v3");
    static final Path LCD = Paths.get("artifacts/native-offline-settings-followup/first");
    static final String[] NAMES = {"070-basicsetup-next", "073-basicsetup-stage2",
        "074-basicsetup-stage3", "075-basicsetup-stage4", "076-basicsetup-stage5"};

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void reject(SetupArtwork art, int stage, boolean tutorial) throws Exception {
        Canvas c = new Canvas();
        try {
            if (tutorial) art.tutorial(c,stage,0);
            else art.progress(c,stage);
            throw new AssertionError("Invalid stage " + stage + " accepted");
        } catch (IllegalArgumentException expected) {
            check(c.drawn == null, "Invalid stage drew artwork");
        }
    }

    static int lcd(int color) {
        return ((color >> 19 & 31) * 255 / 31 << 16)
             | ((color >> 10 & 63) * 255 / 63 << 8) | (color >> 3 & 31) * 255 / 31;
    }

    static void frame(SetupArtwork art, int stage, int ms, BufferedImage expected) throws Exception {
        Canvas c = new Canvas();
        art.tutorial(c, stage, ms);
        check(c.left == 3 && c.top == 65 && c.drawn.getWidth() == 233 && c.drawn.getHeight() == 110,
              "GIF placement");
        for (int y = 0; y < 110; y++) for (int x = 0; x < 233; x++) {
            int v = expected.getRGB(x,y);
            if (c.drawn.getRGB(x,y) != (v >>> 24 == 0 ? 0 : v))
                throw new AssertionError("GIF stage " + stage + " at " + ms + " ms " + x + "," + y);
        }
    }

    public static void main(String[] args) throws Exception {
        SonyUi ui = new SonyUi();
        SetupArtwork art = new SetupArtwork(ui);
        reject(art,-1,false);
        reject(art,5,false);
        reject(art,1,true);
        reject(art,5,true);
        BufferedImage[] starts = new BufferedImage[3];
        OriginalPng bg;
        try (InputStream stream = ui.open("sony/custom/Theme_Sony Ericsson_6024.1.thm")) {
            bg = OriginalPng.decode(OriginalTheme.read(stream).image("Background_image"));
        }
        int[] backdrop = bg.copyArgb();
        for (int stage = 0; stage < 5; stage++) {
            BufferedImage screen = ImageIO.read(LCD.resolve(NAMES[stage] + ".png").toFile());
            Canvas c = new Canvas();
            art.progress(c, stage);
            check(c.left == 0 && c.top == 2 && c.drawn.getWidth() == 240 && c.drawn.getHeight() == 24,
                  "Progress placement");
            for (int y = 0; y < 26; y++) for (int x = 0; x < 240; x++) {
                int color = y < 2 ? backdrop[y*240+x] : c.drawn.getRGB(x,y-2);
                check(lcd(color) == (screen.getRGB(x,y) & 0xffffff), "Progress pixels");
            }
            if (stage < 2) continue;
            int k = stage - 2;
            String name = new String[]{"BACK","LONG_BACK","CLEAR"}[k];
            String file = "tpa/preset/wizard/SUG_" + name + "_KEY_IMG.gif";
            byte[] data = Files.readAllBytes(ui.root.resolve("sony/fs/" + file));
            check(Arrays.equals(data, Files.readAllBytes(EXTRACT.resolve("original-fs/" + file))), file);
            OriginalGif gif = OriginalGif.decode(data);
            int last = stage == 3 ? 70 : 50;
            check(gif.loopCount == 0 && gif.frameCount() == last+1, "GIF loops or count");
            int ms = 0, best = -1, min = Integer.MAX_VALUE, maxError = 0;
            for (int j = 0; j <= last; j++) {
                int delay = j == last ? 500 : 100;
                check(gif.frame(j).delayMs == delay, "GIF delay");
                BufferedImage ref = ImageIO.read(EXTRACT.resolve("decoded/fs/" + file)
                        .resolve(String.format(Locale.ROOT,"frame-%04d.png",j)).toFile());
                if (j == 0) starts[k] = ref;
                frame(art,stage,ms,ref);
                frame(art,stage,ms+delay-1,ref);
                ms += delay;
                int errors = 0, peak = 0;
                for (int y = 0; y < 110; y++) for (int x = 0; x < 233; x++) {
                    int color = ref.getRGB(x,y);
                    if (color >>> 24 == 0) color = backdrop[(65+y)*240+3+x];
                    int a = lcd(color), b = screen.getRGB(3+x,65+y) & 0xffffff;
                    if (a == b) continue;
                    errors++;
                    for (int shift = 0; shift <= 16; shift += 8)
                        peak = Math.max(peak, Math.abs((a >> shift & 255) - (b >> shift & 255)));
                }
                if (errors < min) { best = j; min = errors; maxError = peak; }
            }
            frame(art,stage,ms,starts[k]);
            System.out.printf("%s %d frames %d ms, LCD frame %d, %d differing pixels, max %d%n",
                name,last+1,ms,best,min,maxError);
            check(best == new int[]{26,24,27}[k] && min == new int[]{1167,1194,608}[k]
                  && maxError <= 9, "GIF LCD comparison");
        }
        // Change pages while the same frame number is cached, including reverse traversal.
        for (int stage : new int[]{3,2,4,2}) frame(art,stage,0,starts[stage-2]);
        System.out.println("Five exact 240x26 headers and 173 GIF frames with loop boundaries passed");
    }
}
