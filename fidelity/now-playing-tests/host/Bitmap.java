package android.graphics;

import java.awt.image.BufferedImage;

public final class Bitmap {
    public final BufferedImage image;
    public final int id;
    public Bitmap(int id, int width, int height, int[] pixels) {
        this.id = id;
        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
    }
    public int getWidth() { return image.getWidth(); }
    public int getHeight() { return image.getHeight(); }
}
