package dev.k770.nativeui.media;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;

/** Selector over the caller's current library or playback screen. */
final class MusicOptions {
    private final SonyUi ui;
    private final MusicMoreView more;
    private final MusicLabels labels;
    private String[] rows,child;
    private int row,cursor;
    MusicOptions(SonyUi ui){this.ui=ui;more=new MusicMoreView(ui);labels=new MusicLabels(ui);}
    boolean visible(){return rows!=null;}
    void close(){rows=child=null;row=cursor=0;}
    void open(String... values){close();rows=values;}
    private String[] submenu(){
        switch(rows[row]){
            case "Settings":return new String[]{"Play mode","Equalizer","Stereo widening"};
            case "File":return new String[]{"Information","Add to playlist","Send","Stop"};
            default:return null;
        }
    }
    private List<String> translate(String[] items){
        List<String> result=new ArrayList<>(items.length);
        for(String item:items)result.add("Find".equals(item)?TrackSearchLabels.text(ui,item):labels.t(item));
        return result;
    }
    void draw(Canvas canvas)throws IOException{
        int[] arrows="Settings".equals(rows[0])?new int[]{0,1}:new int[0];
        more.draw(canvas,translate(rows),row,arrows,false);
        if(child!=null)more.draw(canvas,translate(child),cursor,new int[0],true);
    }
    String key(int key){
        if(key==BACK||key==LEFT||key==RSK){
            if(child==null)close();else child=null;
        }else if(key==UP||key==DOWN){
            int delta=key==DOWN?1:-1;
            if(child==null)row=Math.floorMod(row+delta,rows.length);
            else cursor=Math.floorMod(cursor+delta,child.length);
        }else if(key==SELECT||key==LSK||key==RIGHT){
            if(child==null&&submenu()!=null){child=submenu();cursor=0;}
            else if(key!=RIGHT){
                String action=child==null?rows[row]:child[cursor];
                close();return action;
            }
        }
        return "";
    }
}
