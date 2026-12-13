package dev.k770.nativeui.imaging;

import android.util.Size;
import static android.hardware.camera2.CameraMetadata.*;

/** Host checks for decisions made before a camera device is available. */
public final class CameraControlsTest {
    private static void check(boolean test, String label) {
        if (!test) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        Size vga = new Size(640, 480), mp = new Size(1024, 768), full = new Size(2048, 1536);
        Size hd = new Size(1280, 720), large = new Size(3840, 2160);
        Size[] photos = { large, mp, vga, full };
        check(CameraControls.photo(photos, 0) == vga, "VGA cap");
        check(CameraControls.photo(photos, 1) == mp, "1 MP cap");
        check(CameraControls.photo(photos, 2) == full, "3 MP cap");
        check(CameraControls.photo(new Size[]{ large, mp, hd }, 0) == mp, "smallest fallback");
        check(CameraControls.photo(null, 2) == null, "missing JPEG");
        check(CameraControls.preview(new Size[]{ large, hd, vga, mp }, full) == mp,
                "match photo aspect before area");
        check(CameraControls.preview(new Size[]{ hd, vga, mp }, new Size(640, 480)) == vga,
                "exact preview dimensions");
        check(CameraControls.preview(new Size[0], full) == null, "missing preview");
        Size[] movies = { large, hd, vga, new Size(855, 480) };
        check(CameraControls.video(movies, new Size[]{ new Size(640, 480) }) == vga, "shared VGA");
        check(CameraControls.video(movies, new Size[]{ vga, hd }) == hd, "shared HD");
        check(CameraControls.video(movies, new Size[]{ mp }) == hd, "standard recorder fallback");
        check(CameraControls.video(new Size[]{ large, new Size(855, 480) }, photos) == null,
                "reject oversize and odd dimensions");
        check(CameraControls.video(null, photos) == null, "missing recorder output");
        check(CameraControls.video(movies, null) == null, "missing video preview");
        check(CameraControls.orientation(90, 270, false) == 180, "back camera wrap");
        check(CameraControls.orientation(270, 90, true) == 0, "front camera wrap");
        check(CameraControls.orientation(90, 90, true) == 180, "front camera sign");
        int[] modes = { CONTROL_AF_MODE_AUTO, CONTROL_AF_MODE_CONTINUOUS_VIDEO, CONTROL_AF_MODE_CONTINUOUS_PICTURE };
        check(CameraControls.autofocus(modes, false) == CONTROL_AF_MODE_CONTINUOUS_PICTURE, "photo AF");
        check(CameraControls.autofocus(modes, true) == CONTROL_AF_MODE_CONTINUOUS_VIDEO, "movie AF");
        check(CameraControls.autofocus(null, false) == CONTROL_AF_MODE_OFF, "fixed focus");
        CameraConfig c = new CameraConfig();
        c.flash = 1;
        check(CameraControls.metering(c) == CONTROL_AE_MODE_ON_AUTO_FLASH, "auto flash");
        c.flash = 2;
        check(CameraControls.metering(c) == CONTROL_AE_MODE_ON_ALWAYS_FLASH, "forced flash");
        c.video = true;
        check(CameraControls.metering(c) == CONTROL_AE_MODE_ON, "no flash for video");
        c.video = false;
        c.zoom = 9;
        c.exposure = -8;
        c.whiteBalance = c.effect = 999;
        CameraConfig.Caps caps = new CameraConfig.Caps();
        caps.maxZoom = 3;
        caps.minExposure = -4;
        c.constrain(caps);
        check(c.zoom == 3 && c.exposure == -4, "range bounds");
        check(c.flash == 0 && c.effect == CONTROL_EFFECT_MODE_OFF && c.whiteBalance == CONTROL_AWB_MODE_AUTO,
                "unsupported settings");
        System.out.println("Camera stream selection, rotation, focus and control checks passed");
    }
}
