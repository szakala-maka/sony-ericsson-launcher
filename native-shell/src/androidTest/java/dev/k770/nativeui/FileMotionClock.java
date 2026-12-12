package dev.k770.nativeui;

/** Local clock for the isolated file browser, independent of the running launcher. */
public final class FileMotionClock {
    private final MenuMotion clock=new MenuMotion();
    public FileMotionClock(SonyUi ui){ui.motion=clock;}
    public void begin(long time){clock.begin(time);}
    public void reset(){clock.reset();}
}
