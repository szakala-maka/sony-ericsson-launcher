package dev.k770.nativeui.writing;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import dev.k770.nativeui.SonyEditor;

/** LCD coordinates from the Writing language and Spell word captures. */
final class WritingPanel {
    private final SonyUi ui;
    private final Paint ink=new Paint(),bold=new Paint(Paint.ANTI_ALIAS_FLAG);
    WritingPanel(SonyUi ui){this.ui=ui;bold.setTypeface(ui.artwork.bold);bold.setTextSize(25);}
    private void fill(Canvas c,int x,int y,int w,int h,int color){
        ink.setColor(color);c.drawRect(x,y,x+w,y+h,ink);
    }
    private void scroll(Canvas c,int x,int y,int height,int first,int visible,int count,boolean input){
        if(count<=visible)return;
        int length=Math.max(9,(height-2)*visible/count);
        int start=y+1+(height-length-2)*first/(count-visible);
        String prefix=input?"Input_popup_":"Popup_";
        int track=ui.artwork.themedColor(prefix+"scrollbar_background",0xffb4b6d5);
        int face=ui.artwork.themedColor(prefix+"scrollbar_slider",0xff737173);
        fill(c,x,y,9,height,track);
        fill(c,x+1,start,7,length,0xff525052);
        fill(c,x+1,start,6,length-1,0xffc5c6c5);
        fill(c,x+2,start+1,5,length-2,face);
    }
    void menu(Canvas c,String title,List<String> rows,int selected,int radio,boolean options)throws IOException{
        int first=Math.max(0,selected-5);
        if(options)fill(c,13,44,215,228,ui.artwork.color("Popup_frame"));
        if(options){int box=c.save();c.clipRect(15,45,226,270);
            c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);c.restoreToCount(box);
        }else c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
        c.drawBitmap(ui.firmwareSized("Popup_title_image",195,36),23,44,null);
        int save=c.save();c.clipRect(18,44,222,272);
        ui.centered(c,title,69,22,ui.artwork.color("Popup_title_text"));
        c.drawBitmap(ui.firmwareSized("Popup_highlight_image",176,33),27,
                ui.movingPanelY("writing"+title,86+31*(selected-first)),null);
        for(int i=first;i<Math.min(first+6,rows.size());i++){
            int y=90+31*(i-first);
            if(radio>=0)c.drawBitmap(ui.artwork.icon(i==radio?58914:60983),18,y,null);
            ui.text(c,rows.get(i),radio>=0?45:18,y+20,25,ui.artwork.color(i==selected?"Popup_highlight_text":"Popup_text"));
        }
        if(rows.size()<6)fill(c,64,102+31*rows.size(),104,1,ui.artwork.color("Popup_text"));
        scroll(c,217,81,190,first,6,rows.size(),false);
        c.restoreToCount(save);ui.softkeys(c,ui.text("Select"),options?ui.text("Info"):"");
    }
    void candidates(Canvas c,List<String> choices,int pick,boolean small,SonyEditor editor,Locale locale,int start)throws IOException{
        int first=Math.max(0,pick-2),count=Math.min(3,choices.size());
        int top=small?114:130,width=88;
        int normal=ui.artwork.themedColor("Input_popup_text",ui.artwork.color("Input_text"));
        int selected=ui.artwork.themedColor("Input_popup_highlight_text",normal);
        for(int i=0;i<count;i++)width=Math.max(width,Math.min(220,(int)Math.ceil(bold.measureText(editor.capitalizeAt(choices.get(i+first),locale,start)))+18));
        int left=120-width/2,end=left+width-(choices.size()>3?11:1),height=count*29+3;
        fill(c,left,top,width,height,ui.artwork.color("Input_popup_frame"));
        fill(c,left+1,top+1,width-2,height-2,ui.artwork.color("Input_popup"));
        int save=c.save();c.clipRect(left+1,top+1,end,top+height-1);
        fill(c,left+1,ui.movingPanelY("words",top+1+29*(pick-first)),end-left-1,29,ui.artwork.themedColor("Input_popup_highlight",0xff949194));
        for(int i=0;i<count;i++){
            bold.setColor(first+i==pick?selected:normal);
            c.drawText(editor.capitalizeAt(choices.get(first+i),locale,start),left+2,top+23+29*i,bold);
        }
        c.restoreToCount(save);scroll(c,end,top+1,height-3,first,count,choices.size(),true);
    }
}
