package dev.k770.nativeui.jme.midp.media.control;
public interface VideoControl extends dev.k770.nativeui.jme.midp.media.Control {
    int getDisplayHeight(); int getDisplayWidth(); int getDisplayX(); int getDisplayY();
    int getSourceHeight(); int getSourceWidth(); byte[] getSnapshot(String options);
    Object initDisplayMode(int mode,Object target); void setDisplayFullScreen(boolean full);
    void setDisplayLocation(int x,int y); void setDisplaySize(int width,int height); void setVisible(boolean visible);
}
