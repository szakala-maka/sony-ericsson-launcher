package dev.k770.nativeui;

import android.content.Context;
import android.graphics.Canvas;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class SonyUi {
    public final Context activity=new Context();
    public String title,body,left,right;
    public int selected,scroll,redraws;
    public void invalidate(){redraws++;}
    public String text(String value)throws IOException{return value;}
    public List<String> wrap(String value,int size,int width){
        assert size==20&&width==230;
        List<String> rows=new ArrayList<>();
        for(String line:value.split("\n",-1)){
            while(line.length()>18){
                rows.add(line.substring(0,18));
                line=line.substring(18);
            }
            rows.add(line);
        }
        return rows;
    }
    public void message(Canvas c,String title,String body,int scroll,String left,String right){
        this.title=title;this.body=body;this.scroll=scroll;this.left=left;this.right=right;
    }
    public void list(Canvas c,String title,List<String> rows,int selected,String left,String right){
        this.selected=selected;
        message(c,title,String.join("\n",rows),0,left,right);
    }
}
