package dev.k770.nativeui.jme.nokia;
import dev.k770.nativeui.jme.midp.lcdui.Graphics;
public final class DirectUtils {
    public static DirectGraphics getDirectGraphics(Graphics g){return g::setARGBColor;}
}
