package dev.k770.nativeui.jme.midp.lcdui;
import dev.k770.nativeui.jme.JmeRuntime;
import dev.k770.nativeui.jme.midp.midlet.MIDlet;
public final class Display {
    private static final Display INSTANCE=new Display();
    public static Display getDisplay(MIDlet m){return INSTANCE;}
    public void setCurrent(Displayable d){JmeRuntime.current.show(d);}
    public Displayable getCurrent(){return JmeRuntime.current.display;}
    public boolean vibrate(int duration){return false;} public void flashBacklight(int duration){}
    public void callSerially(Runnable r){r.run();}
    public boolean isColor(){return true;}public int numColors(){return 65536;}
}
