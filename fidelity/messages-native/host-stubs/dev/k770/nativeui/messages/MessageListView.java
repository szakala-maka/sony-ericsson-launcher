package dev.k770.nativeui.messages;
import dev.k770.nativeui.SonyUi;
import android.graphics.Canvas;
import java.util.List;
final class MessageListView {
    private final SonyUi ui;
    MessageListView(SonyUi ui){this.ui=ui;}
    int icon(int type,boolean read,boolean saved){return type;}
    int newTemplateIcon(){return 0;}
    int templateIcon(){return 60840;}
    void draw(Canvas c,String title,List<String> rows,List<String> secondary,int[] icons,int selected,String left,String right){
        ui.list(c,title,rows,selected,left,right);ui.icons=icons;
    }
}
