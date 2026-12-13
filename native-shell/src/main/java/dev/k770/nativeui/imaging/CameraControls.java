package dev.k770.nativeui.imaging;

import android.graphics.Rect;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.util.Range;
import android.util.Size;
import java.util.Arrays;

import static android.hardware.camera2.CameraMetadata.*;
import static dev.k770.nativeui.imaging.CameraConfig.has;

/** Stream selection and request settings for the selected lens. */
final class CameraControls {
    private final Rect sensor;
    private final int af;
    final int sensorAngle;
    final boolean front;

    CameraControls(CameraCharacteristics lens, CameraConfig.Caps caps, boolean video) {
        front = Integer.valueOf(LENS_FACING_FRONT).equals(lens.get(CameraCharacteristics.LENS_FACING));
        Integer angle = lens.get(CameraCharacteristics.SENSOR_ORIENTATION);
        sensorAngle = angle == null ? 0 : angle;
        sensor = lens.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        Float maximum = lens.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
        if (sensor != null && maximum != null && maximum > 1) caps.maxZoom = Math.min(8, maximum);
        Range<Integer> range = lens.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        if (range != null) {
            caps.minExposure = range.getLower();
            caps.maxExposure = range.getUpper();
        }
        int[] effects = lens.get(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS);
        if (effects != null && effects.length > 0) caps.effects = effects.clone();
        int[] modes = lens.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        if (modes != null) {
            // OFF requires manual gains and a colour transform.
            int[] supported = new int[modes.length];
            int count = 0;
            for (int mode : modes) if (mode != CONTROL_AWB_MODE_OFF) supported[count++] = mode;
            if (count > 0) caps.whiteBalances = Arrays.copyOf(supported, count);
        }
        int[] ae = lens.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
        caps.flash = Boolean.TRUE.equals(lens.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                && has(ae, CONTROL_AE_MODE_ON_AUTO_FLASH) && has(ae, CONTROL_AE_MODE_ON_ALWAYS_FLASH);
        af = autofocus(lens.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES), video);
        caps.focus = af != CONTROL_AF_MODE_OFF;
    }

    static int autofocus(int[] modes, boolean video) {
        if (video && has(modes, CONTROL_AF_MODE_CONTINUOUS_VIDEO)) return CONTROL_AF_MODE_CONTINUOUS_VIDEO;
        if (has(modes, CONTROL_AF_MODE_CONTINUOUS_PICTURE)) return CONTROL_AF_MODE_CONTINUOUS_PICTURE;
        if (has(modes, CONTROL_AF_MODE_AUTO)) return CONTROL_AF_MODE_AUTO;
        if (has(modes, CONTROL_AF_MODE_CONTINUOUS_VIDEO)) return CONTROL_AF_MODE_CONTINUOUS_VIDEO;
        return CONTROL_AF_MODE_OFF;
    }

    static int orientation(int sensor, int display, boolean front) {
        return (sensor + (front ? display : -display) + 360) % 360;
    }

    int orientation(int display) {
        return orientation(sensorAngle, display, front);
    }

    static int metering(CameraConfig config) {
        if (!config.video && config.flash == 1) return CONTROL_AE_MODE_ON_AUTO_FLASH;
        if (!config.video && config.flash == 2) return CONTROL_AE_MODE_ON_ALWAYS_FLASH;
        return CONTROL_AE_MODE_ON;
    }

    // Requests use a constrained copy. Keep the same AE mode during preview,
    // precapture and still exposure so the flash decision survives metering.
    void apply(CaptureRequest.Builder builder, CameraConfig config) {
        builder.set(CaptureRequest.CONTROL_MODE, CONTROL_MODE_AUTO);
        builder.set(CaptureRequest.CONTROL_AF_MODE, af);
        builder.set(CaptureRequest.CONTROL_AE_MODE, metering(config));
        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, config.exposure);
        builder.set(CaptureRequest.CONTROL_EFFECT_MODE, config.effect);
        builder.set(CaptureRequest.CONTROL_AWB_MODE, config.whiteBalance);
        if (sensor != null && config.zoom > 1) {
            int dx = (int) ((sensor.width() - sensor.width() / config.zoom) / 2);
            int dy = (int) ((sensor.height() - sensor.height() / config.zoom) / 2);
            builder.set(CaptureRequest.SCALER_CROP_REGION, new Rect(sensor.left + dx, sensor.top + dy,
                    sensor.right - dx, sensor.bottom - dy));
        }
    }

    private static long area(Size size) {
        return (long) size.getWidth() * size.getHeight();
    }

    static Size photo(Size[] sizes, int setting) {
        long cap = setting == 0 ? 640 * 480 : setting == 1 ? 1024 * 1024 : 2048 * 1536;
        Size best = null, smallest = null;
        if (sizes != null) for (Size size : sizes) {
            if (smallest == null || area(size) < area(smallest)) smallest = size;
            if (area(size) <= cap && (best == null || area(size) > area(best))) best = size;
        }
        return best == null ? smallest : best;
    }

    static Size video(Size[] sizes, Size[] previews) {
        if (sizes == null || previews == null || previews.length == 0) return null;
        Size best = null;
        int bestScore = -1;
        for (Size size : sizes) {
            int w = size.getWidth(), h = size.getHeight();
            if (w > 1280 || h > 720 || ((w | h) & 1) != 0) continue;
            // Prefer a common, standard recorder/preview stream over a larger exotic size.
            int score = (int) area(size);
            if ((w == 640 && h == 480) || (w == 1280 && h == 720)) score += 1000000;
            for (Size p : previews) if (p.equals(size)) { score += 2000000; break; }
            if (score > bestScore) {
                best = size;
                bestScore = score;
            }
        }
        return best;
    }

    static Size preview(Size[] sizes, Size output) {
        Size best = null;
        double bestError = Double.MAX_VALUE;
        if (sizes != null) for (Size size : sizes) {
            if (size.getWidth() > 1280 || size.getHeight() > 960) continue;
            if (size.equals(output)) return size;
            double error = Math.abs((double) size.getWidth() / size.getHeight()
                    - (double) output.getWidth() / output.getHeight());
            if (error < bestError || (error == bestError && area(size) > area(best))) {
                best = size;
                bestError = error;
            }
        }
        return best == null ? photo(sizes, 0) : best;
    }
}
