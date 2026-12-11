package dev.k770.nativeui;
import android.graphics.Canvas;
import java.io.IOException;
import java.util.List;
/** Host-only spy, not a renderer or a claim of Android UI qualification. */
public final class SonyUi {
    public final FakeActivity activity=new FakeActivity();
    public String displayedEditor="",body="";
    public int exits;
    public static final class FakeActivity {public Object getApplicationContext(){return this;}}
    public void invalidate(){}
    public void exit(){exits++;}
    public String text(String text)throws IOException {return text;}
    public String label(String symbol)throws IOException {return "Code memo";}
    public void message(Canvas c,String title,String body,int scroll,String left,String right){this.body=body;}
    public void editor(Canvas c,String title,SonyEditor editor,String left,String right){displayedEditor=editor.text;}
    public void list(Canvas c,String title,List<String> rows,int selected,String left,String right){}
}
