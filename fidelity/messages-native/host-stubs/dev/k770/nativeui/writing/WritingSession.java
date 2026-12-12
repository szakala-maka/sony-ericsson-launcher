package dev.k770.nativeui.writing;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;

// Legacy controller isolation only. Real input, rendering and persistence run on Android.
public final class WritingSession {
    public WritingSession(SonyUi ui,SonyEditor editor){}
    public boolean key(int key,int unicode,int repeat){return false;}
    public void draw(Canvas c,boolean small){}
    public boolean standard(){return false;}
    public void reset(){}
    public void options(){}
    public void afterSeparator(){}
}
