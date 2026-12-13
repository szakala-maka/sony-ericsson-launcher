package dev.k770.nativeui.mms;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;

public final class VoiceViewTest {
    private final SonyUi ui;
    private final VoiceView view;
    private Canvas c;

    private VoiceViewTest(String sony) throws Exception {
        ui = new SonyUi(Paths.get(sony));
        view = new VoiceView(ui);
    }

    private void draw(boolean recording, boolean playing, long position, long duration,
                      int amplitude, String status, int icon) throws IOException {
        c = new Canvas();
        String title = "Voice message / Record sound", left = "Record new", right = "Recorded sounds";
        view.draw(c, title, status, recording, playing, position, duration, amplitude, left, right);
        c.finish();
        assert c.icons.equals(Collections.singletonList(icon)) : c.icons;
        assert ui.heading.equals(title) && c.keys.equals(left + "/" + right);
        assert playing == (ui.progress >= 0);
    }

    private void level(int lit) {
        for (int i = 0; i < 20; i++) {
            int x = 31 + 9 * i;
            assert c.lcd.getRGB(x, 270) == ui.color(i < lit ? "Progress_bar_slider" : "Progress_bar_fill");
            assert c.lcd.getRGB(x + 7, 270) == 0xff000000;
        }
    }

    private void run() throws Exception {
        draw(false, false, 999, 0, 123, "Ready", 62168);
        assert c.text.equals(Arrays.asList("Ready", "0:00"));
        for (int frame = 0; frame <= 6; frame++) {
            for (int offset : new int[]{0, 149}) {
                draw(true, false, 150 * frame + offset, 60000, -1, "Recording", 62168 + frame % 6);
                level(0);
            }
        }
        draw(true, false, 49999, 60000, 8192, "Recording", 62171);
        level(10);
        assert c.text.equals(Arrays.asList("Recording", "0:49"));
        draw(true, false, 50000, 60000, 99999, "Recording", 60915);
        level(20);
        assert c.text.equals(Arrays.asList("Seconds", "remaining: 10")) : c.text;
        draw(true, false, 60001, 60000, 0, "Recording", 60915);
        assert c.text.contains("remaining: 0");
        for (String tag : new String[]{"ar", "az", "ru", "tr", "uk", "en"}) {
            ui.locale(tag);
            draw(true, false, 59999, 60000, 32767, ui.slot(6979), 60915);
            assert String.join(" ", c.text).equals(ui.slot(6983).replace('\n', ' ') + " 1") : tag + c.text;
        }
        draw(false, false, 0, 65000, 32767, "OK  Play     \u2193  More", 62174);
        assert c.text.contains("1:05") && c.lcd.getRGB(31, 270) == 0xff000000;
        draw(false, true, 12345, 60000, 0, "Playing", 62172);
        assert c.text.equals(Arrays.asList("Playing", "0:12 / 1:00")) : c.text;
        assert ui.progress == 12345 && ui.total == 60000;
        draw(false, true, 60001, 60000, 0, "Playing", 62172);
        assert ui.progress == 60000;
        draw(false, false, -1, -1, 0, "Allow microphone access", 62168);
        assert c.text.size() == 3 && c.text.get(2).equals("0:00");
        draw(false, false, 0, 0, 0, String.join("", Collections.nCopies(64, "Wide")), 62168);
        assert c.text.size() == 3 && c.text.get(1).endsWith("...");
        ui.failIcon = true;
        c = new Canvas();
        try {
            view.draw(c, "", "", false, false, 0, 0, 0, "", "");
            throw new AssertionError("Missing art was ignored");
        } catch (IOException expected) {
            c.finish();
            assert c.keys == null;
        }
    }

    public static void main(String[] args) throws Exception {
        new VoiceViewTest(args[0]).run();
        System.out.println("PASS voice art, frame boundaries, levels, timer, replay, six countdown locales and clips");
    }
}
