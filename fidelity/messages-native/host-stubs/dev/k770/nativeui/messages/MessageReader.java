package dev.k770.nativeui.messages;
import dev.k770.nativeui.SonyUi;
import android.graphics.Canvas;
final class MessageReader {
    private final SonyUi ui;
    MessageReader(SonyUi ui){this.ui=ui;}
    int draw(Canvas c,String title,String text,int scroll,String left,String right){
        ui.message(c,title,text,scroll,left,right);return scroll;
    }
}
