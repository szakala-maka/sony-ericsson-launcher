package dev.k770.nativeui.messages;
import dev.k770.nativeui.SonyUi;
import android.graphics.Canvas;
final class MessageReader {
    private final SonyUi ui;
    MessageReader(SonyUi ui){this.ui=ui;}
    void links(String body){}
    void clearFocus(){}
    boolean step(int delta){return false;}
    boolean focused(){return false;}
    String number(){return null;}
    int draw(Canvas c,String title,String text,int scroll,String left,String right){
        ui.message(c,title,text,scroll,left,right);return scroll;
    }
}
