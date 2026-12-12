package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Use actual theme, fonts, bank decoder and the launcher's icon channel order. */
public final class SonyUi {
    public final SonyUi artwork = this;
    public final Font regular, bold;
    private final BufferedImage background;
    private final Map<Integer, BufferedImage> icons = new HashMap<>();
    public String title, keys;

    public SonyUi(Path assets) throws Exception {
        Path fonts = assets.resolve("fs/tpa/preset/system/fonts");
        regular = Font.createFont(Font.TRUETYPE_FONT, fonts.resolve("Sans-Serif_Europe_Reg.ttf").toFile());
        bold = Font.createFont(Font.TRUETYPE_FONT, fonts.resolve("Sans-Serif_Europe_Bd.ttf").toFile());
        try (InputStream input = Files.newInputStream(assets.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            background = ImageIO.read(new ByteArrayInputStream(OriginalTheme.read(input).image("Background_image")));
        }
        for (int id = 58820; id <= 58822; id++) {
            OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
            BufferedImage image = new BufferedImage(icon.width, icon.height, BufferedImage.TYPE_INT_ARGB);
            int[] pixels = icon.copyArgb();
            for (int i = 0; i < pixels.length; i++) {
                int p = pixels[i];
                pixels[i] = (p & 0xff00ff00) | ((p & 255) << 16) | ((p >>> 16) & 255);
            }
            image.setRGB(0, 0, icon.width, icon.height, pixels, 0, icon.width);
            icons.put(id, image);
        }
    }

    public BufferedImage icon(int id) throws IOException {
        if (!icons.containsKey(id)) throw new IOException("Unexpected bank ID " + id);
        return icons.get(id);
    }
    public void background(Canvas c) { c.background(background); }
    public void title(Canvas c, String text) { title = text; }
    public String text(String value) { return value; }
    public void softkeys(Canvas c, String left, String right) { keys = left + "/" + right; }
}
