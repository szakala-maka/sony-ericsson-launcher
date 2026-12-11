package dev.k770.nativeui;

import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.*;

/** Shared original-font/theme LCD primitives for native applications. UI-thread drawing only. */
public final class SonyUi {
    public interface Router{void open(String originalId,Bundle arguments);}
    public final Activity activity;
    public final NativeArtwork artwork;
    public final NativeChrome chrome;
    private final Runnable redraw,exit;
    private final Router router;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Paint font=new Paint(),pixels=new Paint();
    public SonyUi(Activity activity,NativeArtwork artwork,NativeChrome chrome,Runnable redraw,Runnable exit,Router router){
        this.activity=activity;this.artwork=artwork;this.chrome=chrome;this.redraw=redraw;this.exit=exit;this.router=router;
        font.setTypeface(artwork.regular);font.setAntiAlias(true);font.setSubpixelText(false);font.setDither(false);font.setFontFeatureSettings("kern=0,liga=0");pixels.setFilterBitmap(false);
    }
    public void invalidate(){main.post(redraw);}
    public void exit(){main.post(exit);}
    public void open(String id,Bundle arguments){main.post(()->router.open(id,arguments));}
    public String text(String originalEnglish)throws IOException{return chrome.text(originalEnglish);}
    public String label(String originalSymbol)throws IOException{return artwork.resources.text(originalSymbol);}
    public void background(Canvas c)throws IOException{c.drawBitmap(artwork.themeImage("Background_image"),0,0,pixels);}
    public void title(Canvas c,String title){chrome.drawTitle(c,title);}
    public void softkeys(Canvas c,String left,String right){chrome.drawSoftkeys(c,left,null,right);}
    public void text(Canvas c,String text,float x,float baseline,int size,int color){font.setTextSize(size);font.setColor(color);font.setTextAlign(Paint.Align.LEFT);c.drawText(text==null?"":text,x,baseline,font);}
    public void centered(Canvas c,String text,float baseline,int size,int color){font.setTextSize(size);font.setColor(color);font.setTextAlign(Paint.Align.CENTER);c.drawText(text==null?"":text,120,baseline,font);}
    public void list(Canvas c,String title,List<String> rows,int selected,String left,String right)throws IOException{
        title(c,title);int first=Math.max(0,selected-6),saved=c.save();c.clipRect(0,62,240,290);
        for(int row=0;row<7&&row+first<rows.size();row++){
            int index=first+row,y=63+row*32;
            if(index==selected)c.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect(0,y,231,y+32),pixels);
            int clip=c.save();c.clipRect(3,y,231,y+32);text(c,rows.get(index),3,y+24,22,artwork.color(index==selected?"Highlight_text":"Text"));c.restoreToCount(clip);
        }
        c.restoreToCount(saved);softkeys(c,left,right);
    }
    public List<String> wrap(String value,int size,int width){
        font.setTextSize(size);List<String> result=new ArrayList<>();
        for(String paragraph:(value==null?"":value).split("\n",-1)){
            String rest=paragraph;if(rest.isEmpty())result.add("");
            while(!rest.isEmpty()){int count=font.breakText(rest,true,width,null);if(count<1)count=Character.charCount(rest.codePointAt(0));if(count<rest.length()){int space=rest.lastIndexOf(' ',count);if(space>0)count=space;}
                result.add(rest.substring(0,count));rest=rest.substring(count);if(rest.startsWith(" "))rest=rest.substring(1);}
        }return result;
    }
    public void message(Canvas c,String title,String body,int scroll,String left,String right)throws IOException{
        title(c,title);List<String> lines=wrap(body,20,230);int first=Math.min(Math.max(0,scroll),Math.max(0,lines.size()-9));
        for(int row=0;row<9&&first+row<lines.size();row++)text(c,lines.get(first+row),4,84+row*23,20,artwork.color("Text"));softkeys(c,left,right);
    }
    public void editor(Canvas c,String title,SonyEditor editor,String left,String right)throws IOException{
        // Original Input1 is 240x266: its header starts at y24 and ends above
        // the original y290 softkey row. Preserve this image and input ink.
        c.drawBitmap(artwork.themeImage("Input_image"),0,24,pixels);
        title(c,title);String shown=editor.text.substring(0,editor.cursor)+"|"+editor.text.substring(editor.cursor);
        List<String> lines=wrap(shown,22,226);int first=Math.max(0,lines.size()-8);
        for(int i=first;i<lines.size();i++)text(c,lines.get(i),6,88+(i-first)*24,22,artwork.color("Input_text"));softkeys(c,left,right);
    }
}
