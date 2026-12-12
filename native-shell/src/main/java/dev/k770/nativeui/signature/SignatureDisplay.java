package dev.k770.nativeui.signature;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;
import static dev.k770.nativeui.signature.SonySignatureApp.Page;

final class SignatureDisplay {
    private static final String[] ROWS={"New signature","No signature","My signature"};
    private static final String[] MORE={"Edit signature","Delete signature","Preview"};
    private static final String[] EDIT_MORE={"Preview","Cancel"};
    private static final int[] TOOLS={62151,62157,62153,62149,62155,62160};

    static List<String> lines(SonyUi ui,String text){
        return ui.wrap(text.replace('\u2029','\n'),22,232);
    }

    static void draw(SonyUi ui,Canvas c,Page page,int row,int choice,int scroll,
                     String value,boolean enabled,SonyEditor editor)throws IOException{
        Paint paint=new Paint();
        if(page==Page.PREVIEW || page==Page.DRAFT_PREVIEW){
            c.drawColor(Color.WHITE);
            paint.setColor(0xffbebec3);
            c.drawRect(0,0,240,28,paint);
            paint.setColor(0xff490044);
            c.drawRect(31,9,237,19,paint);
            ui.text(c,"\u25b6",6,20,19,0xff448800);
            List<String> lines=lines(ui,page==Page.PREVIEW?value:editor.text);
            int first=Math.min(scroll,Math.max(0,lines.size()-10));
            for(int i=first;i<lines.size() && i<first+10;i++)
                ui.centered(c,lines.get(i),51+(i-first)*25,22,Color.BLACK);
            ui.softkeys(c,"Stop","");
            return;
        }
        if(page==Page.EDIT || page==Page.EDIT_MORE){
            edit(ui,c,paint,editor);
            if(page==Page.EDIT_MORE)more(ui,c,paint,EDIT_MORE,choice);
            return;
        }

        ui.title(c,"Signature");
        int count=value.isEmpty()?2:3;
        for(int i=0;i<count;i++){
            int y=64+31*i;
            if(i==row)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(15,y,215,y+32),paint);
            if(i>0)c.drawBitmap(ui.artwork.icon(i==(enabled?2:1)?58914:60983),4,y+4,paint);
            int color=ui.artwork.color(i==row?"Highlight_text":"Text");
            if(i==0 && count==3)color=row==0?0xff777180:0xffaaaaaa;
            ui.text(c,ROWS[i],i==0?4:31,y+24,25,color);
        }
        paint.setColor(ui.artwork.color("Text"));
        int end=80+31*count;
        c.drawRect(57,end,175,end+1,paint);
        ui.softkeys(c,row==0?"Add":"Select",row==2?"More":"");
        if(row==0 && count==3){
            int saved=c.save();
            c.clipRect(0,290,90,320);
            c.drawBitmap(ui.artwork.themeImage("Background_image"),0,0,paint);
            ui.text(c,"Add",4,313,25,0xff82778e);
            c.restoreToCount(saved);
        }
        if(page==Page.MORE)more(ui,c,paint,MORE,choice);
        if(page==Page.DELETE){
            c.drawColor(0x60ffffff);
            c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,paint);
            c.drawBitmap(ui.artwork.icon(60939),22,95,paint);
            ui.centered(c,"Delete signature?",257,25,ui.artwork.color("Popup_text"));
            ui.softkeys(c,"Yes","No");
        }
    }

    private static void more(SonyUi ui,Canvas c,Paint p,String[] rows,int choice)throws IOException{
        int top=281-31*rows.length;
        c.drawColor(0x60ffffff);
        p.setColor(ui.artwork.color("Morelist_frame"));c.drawRect(28,top,240,290,p);
        p.setColor(ui.artwork.color("Morelist"));c.drawRect(29,top+1,238,289,p);
        for(int i=0;i<rows.length;i++){
            int y=top+6+31*i;
            if(i==choice)c.drawBitmap(ui.artwork.themeImage("Morelist_highlight_image"),null,new Rect(41,y,217,y+33),p);
            ui.text(c,rows[i],33,y+24,25,ui.artwork.color(i==choice?"Morelist_highlight_text":"Morelist_text"));
        }
        ui.softkeys(c,"Select","");
    }

    private static void edit(SonyUi ui,Canvas c,Paint p,SonyEditor editor)throws IOException{
        p.setTypeface(ui.artwork.regular);
        p.setTextSize(25);
        if(editor.text.indexOf('\n')>=0 || editor.text.indexOf('\u2029')>=0 || p.measureText(editor.text)>212){
            ui.messageEditor(c,editor,"Save","More");
            return;
        }
        p.setColor(0xffbcbcc1);c.drawRect(0,29,240,290,p);
        ui.centered(c,"1 / 1",48,18,Color.WHITE);
        ui.text(c,"1 KB",203,48,18,Color.WHITE);
        p.setColor(0xffeeeeee);c.drawRect(0,56,231,253,p);
        p.setColor(Color.BLACK);c.drawRect(5,85,226,247,p);
        p.setColor(Color.WHITE);c.drawRect(6,86,225,246,p);
        c.drawBitmap(ui.artwork.icon(editor.uppercaseNext()?60323:60318),133,64,p);
        ui.text(c,editor.text,9,110,25,Color.BLACK);
        float x=9+p.measureText(editor.text,0,editor.cursor);
        p.setColor(Color.BLACK);c.drawRect(x,99,x+1,116,p);
        for(int i=0;i<TOOLS.length;i++)c.drawBitmap(ui.artwork.icon(TOOLS[i]),5+i*40,256,p);
        ui.softkeys(c,"Save","More");
    }
}
