package dev.k770.nativeui;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
/** Controller spy only; this does not verify Android rendering, permissions, or telephony. */
public final class SonyUi {
    public final FakeActivity activity;
    public final Artwork artwork=new Artwork();
    public static final class Artwork {
        public final Artwork language=this;
        public String slot(int id)throws IOException{return "";}
        public int color(String key){return 0;}
    }
    public void softkeys(Canvas c,String left,String right){this.left=left;this.right=right;}
    public void title(Canvas c,String label){heading=label;}
    public void text(Canvas c,String value,float x,float y,int size,int ink){}
    public void centered(Canvas c,String value,float y,int size,int ink){body=value;}
    public void smallEditor(Canvas c,String title,String field,SonyEditor value,String left,String right){smallEditor(c,title,field,value,left,right,0);}
    public String signature="";
    public String selectedSignature(){return signature;}
    public String heading="",body="",editor="",opened="",left="",right="",profile="";
    public Bundle arguments;
    public int exits,selected;
    public List<String> rows=new ArrayList<>();
    public int[] icons;
    public SonyUi(SharedPreferences preferences){activity=new FakeActivity(preferences);}
    public static final class FakeActivity {
        public final SharedPreferences preferences;
        FakeActivity(SharedPreferences preferences){this.preferences=preferences;}
        public SharedPreferences getSharedPreferences(String name,int mode){return preferences;}
        public FakeResolver getContentResolver(){return new FakeResolver();}
        public int checkSelfPermission(String permission){return -1;}
        public <T> T getSystemService(Class<T> service){return null;}
    }
    public static final class FakeResolver {
        public void registerContentObserver(android.net.Uri uri,boolean descendants,android.database.ContentObserver observer){}
        public void unregisterContentObserver(android.database.ContentObserver observer){}
    }
    public void dimMessages(Canvas c){}
    public void messageSaved(Canvas c,String label){message(c,label,"",0,"","");}
    public void templateTitle(Canvas c,String label,SonyEditor edit,String left,String right){editor(c,label,edit,left,right);}
    public void messageDelete(Canvas c,String subject,String question,String yes,String no){message(c,question,subject,0,yes,no);}
    public void invalidate(){}
    public void securityRows(Canvas c,String title,String[] names,int[] icons,int row,String left,String right){
        list(c,title,java.util.Arrays.asList(names),row,left,right);this.icons=icons.clone();
    }
    public void exit(){exits++;}
    public void open(String id,Bundle args){opened=id;arguments=args;}
    public String text(String english)throws IOException{return english;}
    public String label(String symbol)throws IOException{return symbol;}
    public void background(Canvas c){}
    public void editor(Canvas c,String title,SonyEditor value,String left,String right){profile="editor";heading=title;editor=value.text;this.left=left;this.right=right;}
    public void smallEditor(Canvas c,String title,String field,SonyEditor value,String left,String right,int context){editor(c,title,value,left,right);profile="smallEditor";body=field;icons=new int[]{context};}
    public int anchor,cursor;
    public char separator;
    public void messageEditor(Canvas c,SonyEditor value,String left,String right){messageEditor(c,value,left,right,-1);}
    public void messageEditor(Canvas c,SonyEditor value,String left,String right,int mark){profile="messageEditor";heading="";editor=value.text;this.left=left;this.right=right;anchor=mark;cursor=value.cursor;separator=0;}
    public void separatorPreview(Canvas c,char selected,boolean extended){separator=selected;}
    public void messageReview(Canvas c,String recipient,String left,String right){profile="messageReview";heading="Send message";body="To: "+recipient;this.left=left;this.right=right;}
    public void messageMore(Canvas c,List<String> rows,int selected,String left,String right){list(c,"",rows,selected,left,right);profile="messageMore";}
    public void messageExit(Canvas c,int selected,String left,String right){list(c,"You are about to exit",java.util.Arrays.asList("Save message","Don't save","Continue writing"),selected,left,right);profile="messageExit";}
    public void symbolPalette(Canvas c,int selected,String left,String right){profile="symbolPalette";heading="Add symbol";this.selected=selected;this.left=left;this.right=right;}
    public void list(Canvas c,String title,List<String> rows,int selected,String left,String right){profile="list";heading=title;this.rows=new ArrayList<>(rows);this.selected=selected;this.left=left;this.right=right;}
    public void popup(Canvas c,String title,List<String> rows,int selected,int[] icons,String left,String right){list(c,title,rows,selected,left,right);profile="popup";this.icons=icons==null?null:icons.clone();}
    public void message(Canvas c,String title,String body,int scroll,String left,String right){profile="message";heading=title;this.body=body;this.left=left;this.right=right;}
}
