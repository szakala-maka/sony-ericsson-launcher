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
    public interface Backdrop{void draw(Canvas canvas)throws IOException;}
    public final Activity activity;
    public final NativeArtwork artwork;
    public final NativeChrome chrome;
    private final Runnable redraw,exit;
    private final Router router;
    private final Backdrop menuBackdrop;
    private final Handler main=new Handler(Looper.getMainLooper());
    MenuMotion motion;
    private final Paint font=new Paint(),pixels=new Paint();
    private int sizedRevision;
    private static final class Scaled {
        final Bitmap image;
        int sourceGeneration;
        Scaled(int width,int height){
            image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            image.setDensity(Bitmap.DENSITY_NONE);
        }
    }
    private final Map<String,Scaled> firmwareSized=new HashMap<>();
    private int[] originalPixels=new int[0],scaledPixels=new int[0];
    public SonyUi(Activity activity,NativeArtwork artwork,NativeChrome chrome,Runnable redraw,Runnable exit,Router router){
        this(activity,artwork,chrome,redraw,exit,router,c->{});
    }
    public SonyUi(Activity activity,NativeArtwork artwork,NativeChrome chrome,Runnable redraw,Runnable exit,Router router,Backdrop menuBackdrop){
        this.activity=activity;this.artwork=artwork;this.chrome=chrome;this.redraw=redraw;this.exit=exit;this.router=router;
        this.menuBackdrop=menuBackdrop;
        font.setTypeface(artwork.regular);font.setAntiAlias(true);font.setSubpixelText(false);font.setDither(false);font.setFontFeatureSettings("kern=0,liga=0");pixels.setFilterBitmap(false);
    }
    /** Negative for a settled frame, including disabled Android animation. */
    public long motionTime(){return motion==null?-1:motion.time();}
    public long animationTime(){
        return motion==null?android.os.SystemClock.uptimeMillis():Math.max(0,motion.time());
    }
    public String selectedSignature(){return dev.k770.nativeui.signature.SignatureStore.selectedText(activity);}
    public void invalidate(){main.post(redraw);}
    public void exit(){main.post(exit);}
    public void open(String id,Bundle arguments){main.post(()->router.open(id,arguments));}
    public String text(String originalEnglish)throws IOException{return chrome.text(originalEnglish);}
    public String label(String originalSymbol)throws IOException{return artwork.language.title(originalSymbol);}
    public void background(Canvas c)throws IOException{c.drawBitmap(artwork.themeImage("Background_image"),0,0,pixels);}
    public void title(Canvas c,String title){chrome.drawMenuTitle(c,title);}
    public void softkeys(Canvas c,String left,String right){
        // A popup can remove labels previously drawn by its menu backdrop.
        try{int save=c.save();c.clipRect(0,290,240,320);c.drawBitmap(artwork.themeImage("Background_image"),0,0,pixels);c.restoreToCount(save);}
        catch(IOException missing){throw new IllegalStateException("Original softkey background unavailable",missing);}
        artwork.overlay(c,"Softkey_image",0,290);
        chrome.drawSoftkeys(c,left,null,right);
    }
    public void text(Canvas c,String text,float x,float baseline,int size,int color){font.setTextSize(size);font.setColor(color);font.setTextAlign(Paint.Align.LEFT);c.drawText(text==null?"":text,x,baseline,font);}
    public void centered(Canvas c,String text,float baseline,int size,int color){font.setTextSize(size);font.setColor(color);font.setTextAlign(Paint.Align.CENTER);c.drawText(text==null?"":text,120,baseline,font);}
    private MenuMotion.Rows highlight(Canvas c,String title,int selected,int first,int count,int inset)throws IOException{
        if(selected<first||selected>=count)return null;
        int y=64+31*(selected-first);
        MenuMotion.Rows fx=motion!=null&&motion.enabled()?motion.list:null;
        if(fx!=null){
            fx.sample(title==null?"":title,0,1,y,Math.min(7,count-first));
            y=fx.y;
        }
        Bitmap bar=artwork.themeImage("Highlight_small_image");
        pixels.setAlpha(fx==null?255:fx.alpha(selected-first));
        if(inset==0)c.drawBitmap(bar,null,new Rect(0,y,231,y+32),pixels);
        else c.drawBitmap(firmwareSized("Highlight_small_image",200,33),inset,y,pixels);
        pixels.setAlpha(255);
        return fx;
    }
    private static int beginRow(Canvas c,MenuMotion.Rows fx,int row,int y){
        int alpha=fx==null?255:fx.alpha(row);
        if(alpha==255)return c.save();
        int saved=c.saveLayerAlpha(0,y-10,240,y+33,alpha);
        c.translate(0,-fx.rise(row));
        return saved;
    }
    public int movingPanelY(String owner,int y){return panelY(owner,y);}
    private int panelY(String owner,int y){
        if(motion==null||!motion.enabled())return y;
        motion.panel.sample(owner,0,1,y,0);
        return motion.panel.y;
    }
    public void list(Canvas c,String title,List<String> rows,int selected,String left,String right)throws IOException{
        title(c,title);int first=Math.max(0,selected-6),saved=c.save();c.clipRect(0,62,240,290);
        MenuMotion.Rows fx=highlight(c,title,selected,first,rows.size(),0);
        for(int row=0;row<7&&row+first<rows.size();row++){
            int index=first+row,y=64+row*31;
            int clip=beginRow(c,fx,row,y);c.clipRect(3,y,231,y+32);
            String label=rows.get(index);font.setTextSize(22);
            int pan=fx!=null&&index==selected&&label!=null?fx.pan(index,label,font.measureText(label)-228):0;
            text(c,label,3-pan,y+24,22,artwork.color(index==selected?"Highlight_text":"Text"));c.restoreToCount(clip);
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
    /** Amount copied, independent of later verification or removal of the source. */
    public void transferBar(Canvas c,long bytes,long total)throws IOException{
        pixels.setColor(artwork.color("Progress_bar_outline"));c.drawRect(9,274,231,286,pixels);
        pixels.setColor(artwork.color("Progress_bar_fill"));c.drawRect(10,275,230,285,pixels);
        pixels.setColor(artwork.color("Progress_bar_slider"));
        if(total>0){
            int width=(int)Math.round(220d*Math.max(0,Math.min(bytes,total))/total);
            c.drawRect(10,275,10+width,285,pixels);
        }else if(total<0){
            long time=motionTime();
            int left=time<0?98:10+Math.abs(176-(int)(time/6%352));
            c.drawRect(left,275,left+44,285,pixels);
        }
    }

    /** Three-column Pictures grid from the Sony wallpaper and idle image picker. */
    public void pictureGrid(Canvas c,String name,int selected,int count,int first,Bitmap[] page,String right)throws IOException{
        pictureGrid(c,name,selected,count,first,page,right,true);
    }
    public void pictureGrid(Canvas c,String name,int selected,int count,int first,Bitmap[] page,String right,boolean importCell)throws IOException{
        pixels.setColor(0xffcdcbd6);c.drawRect(0,28,240,96,pixels);
        c.drawBitmap(artwork.icon(60012),3,35,null);
        text(c,artwork.language.slot(3421),33,58,22,Color.BLACK);
        if(!importCell||selected>0)c.drawBitmap(artwork.icon(60014),2,62,null);
        int caption=c.save();c.clipRect(31,60,234,96);
        text(c,name,31,83,18,Color.BLACK);c.restoreToCount(caption);
        pixels.setColor(Color.BLACK);c.drawRect(0,96,240,290,pixels);
        for(int i=0;i<page.length&&i+first<count;i++){
            int x=41+75*(i%3),y=137+57*(i/3);
            if(i+first==selected){
                pixels.setStyle(Paint.Style.STROKE);pixels.setColor(Color.WHITE);
                c.drawRect(x-37.5f,y-28.5f,x+37.5f,y+28.5f,pixels);
                pixels.setStyle(Paint.Style.FILL);
            }
            if(importCell&&i+first==0)c.drawBitmap(artwork.icon(58934),x-12,y-12,null);
            else if(page[i]==null){
                pixels.setStyle(Paint.Style.STROKE);pixels.setColor(0xff525552);
                c.drawRect(x-35.5f,y-26.5f,x+35.5f,y+26.5f,pixels);
                pixels.setStyle(Paint.Style.FILL);
            }else{
                Bitmap b=page[i];float s=Math.min(72f/b.getWidth(),54f/b.getHeight());
                int w=Math.round(b.getWidth()*s),h=Math.round(b.getHeight()*s);
                c.drawBitmap(b,null,new Rect(x-w/2,y-h/2,x-w/2+w,y-h/2+h),null);
            }
        }
        softkeys(c,artwork.language.slot(2270),right);
    }
    /** Full-height playlist input from the original Music player. */
    public void playlistEditor(Canvas c,SonyEditor editor,String left,String right)throws IOException{
        c.drawBitmap(artwork.themeImage("Input_image"),0,24,pixels);
        c.drawBitmap(artwork.icon(60318),138,32,pixels);
        drawEditorText(c,editor,11,92,218,8,21,25,26,0,284);
        softkeys(c,left,right);
    }
    public void editor(Canvas c,String title,SonyEditor editor,String left,String right)throws IOException{
        // Original Input1 is 240x266: its header starts at y24 and ends above
        // the original y290 softkey row. Preserve this image and input ink.
        c.drawBitmap(artwork.themeImage("Input_image"),0,24,pixels);
        title(c,title);drawEditorText(c,editor,6,88,226,8,21);softkeys(c,left,right);
    }
    /** Measured Note/contact-name/alarm-text Input2 profile, not a universal editor layout. */
    public void smallEditor(Canvas c,String title,String field,SonyEditor editor,String left,String right)throws IOException{
        smallEditor(c,title,field,editor,left,right,0);
    }
    public void smallEditor(Canvas c,String title,String field,SonyEditor editor,String left,String right,int originalContextIcon)throws IOException{
        c.drawBitmap(artwork.themeImage("Input_small_image"),0,64,pixels);title(c,title);
        if(originalContextIcon!=0)c.drawBitmap(artwork.icon(originalContextIcon),10,80,pixels);
        if(editor.numeric)c.drawBitmap(artwork.icon(60314),128,76,pixels);
        if(editor.sentenceCase)c.drawBitmap(artwork.icon(editor.caseIcon()),128,76,pixels);
        boolean labeled=field!=null&&!field.isEmpty();if(labeled)text(c,field,21,182,25,artwork.color("Input_text"));
        drawEditorText(c,editor,21,labeled?207:175,198,labeled?4:5,17);softkeys(c,left,right);
    }
    /** Original full SMS body panel: no title; separate small-input profiles keep their own origins. */
    public void messageEditor(Canvas c,SonyEditor editor,String left,String right)throws IOException{
        messageEditor(c,editor,left,right,-1);
    }
    /** A nonnegative anchor marks the source range between it and the moving cursor. */
    public void messageEditor(Canvas c,SonyEditor editor,String left,String right,int anchor)throws IOException{
        int save=c.save();c.clipRect(0,28,240,290);c.drawBitmap(artwork.themeImage("Input_image"),0,28,pixels);
        if(editor.sentenceCase)c.drawBitmap(artwork.icon(editor.caseIcon()),138,32,pixels);
        drawEditorText(c,editor,11,92,218,7,17,25,32,-7,290,1,anchor);c.restoreToCount(save);softkeys(c,left,right);
    }
    /** Short-# preview, sms-case-one and sms-case-three. The captured strip
     * inverts Background/Text inside the frame, unlike a grey Input_popup. */
    public void separatorPreview(Canvas c,char selected,boolean extended)throws IOException{
        if(!extended){separatorPreview(c,selected);return;}
        standardSeparators(c,selected,138,32);
    }
    public void standardSeparators(Canvas c,char selected,int left,int top)throws IOException{
        int save=c.save();c.translate(left,top-32);
        int bg=artwork.color("Background"),fg=artwork.color("Text");
        pixels.setColor(artwork.color("Input_popup_frame"));c.drawRect(0,32,92,56,pixels);
        pixels.setColor(bg);c.drawRect(1,33,91,55,pixels);
        for(int i=0;i<5;i++){
            boolean active=selected==" \n\u2029#*".charAt(i);
            int x=23+i*14;
            if(active){pixels.setColor(fg);c.drawRect(x,33,x+13,55,pixels);}
            text(c," \u21b2\u00b6#*".substring(i,i+1),x,50,21,active?bg:fg);
        }
        c.restoreToCount(save);
    }
    public void separatorPreview(Canvas c,char selected)throws IOException{
        int bg=artwork.color("Background"),fg=artwork.color("Text");
        pixels.setColor(artwork.color("Input_popup_frame"));c.drawRect(184,32,230,56,pixels);
        pixels.setColor(bg);c.drawRect(185,33,228,55,pixels);
        int left=selected==' '?190:selected=='\n'?196:213;
        int right=selected==' '?199:selected=='\n'?213:228;
        pixels.setColor(fg);c.drawRect(left,33,right,55,pixels);
        // Sony regular maps LF and U+2029 to composites of these exact glyphs.
        // Use the visible bases to avoid Android suppressing control characters.
        text(c,"\u21b2",199,50,22,selected=='\n'?bg:fg);
        text(c,"\u00b6",214,50,22,selected=='\u2029'?bg:fg);
    }
    /** Full original account-field profile observed in pim-followup-01/step-041. */
    public void emailFieldEditor(Canvas c,String label,SonyEditor editor,String left,String right,boolean secret)throws IOException{
        int save=c.save();c.clipRect(0,28,240,290);c.drawBitmap(artwork.themeImage("Input_image"),0,28,pixels);
        if(editor.sentenceCase)c.drawBitmap(artwork.icon(editor.caseIcon()),138,32,pixels);
        text(c,label,11,92,25,artwork.color("Input_text"));
        if(secret){
            // Mask at the source-codepoint boundary without replacing credential text.
            SonyEditor shown=new SonyEditor();StringBuilder mask=new StringBuilder();
            int safeCursor=Math.max(0,Math.min(editor.text.length(),editor.cursor));
            int cursorPoints=editor.text.codePointCount(0,safeCursor),count=editor.text.codePointCount(0,editor.text.length());
            for(int i=0;i<count;i++)mask.append('*');shown.set(mask.toString());shown.cursor=cursorPoints;
            drawEditorText(c,shown,11,124,218,6,17,25,32,-7,290,1);
        }else drawEditorText(c,editor,11,124,218,6,17,25,32,-7,290,1);
        c.restoreToCount(save);softkeys(c,left,right);
    }
    // The Display picker uses a narrower bar than ordinary app lists.
    public void displayChoices(Canvas c,String title,String[] labels,int[] icons,int selected)throws IOException{
        chrome.drawPickerTitle(c,title);
        displayRows(c,title,labels,icons,0,selected,labels.length);
        softkeys(c,artwork.language.slot(2270),"");
    }
    public void themeRows(Canvas c,String title,String[] labels,int first,int selected,int count)throws IOException{
        artwork.overlay(c,"Title_small_image",0,28);
        font.setTextSize(22);
        int start=artwork.language.english()?68:Math.max(3,Math.round((209-font.measureText(title))/2));
        c.drawBitmap(artwork.icon(60012),start,35,null);
        text(c,title,start+31,58,22,artwork.color("Title_text"));
        displayRows(c,title,labels,null,first,selected,count);
    }
    private void displayRows(Canvas c,String title,String[] labels,int[] icons,int first,int selected,int count)throws IOException{
        int bar=c.save();
        c.clipRect(0,64,231,289);
        MenuMotion.Rows fx=highlight(c,title+"-"+(icons==null?"themes":labels.length),selected,first,count,15);
        c.restoreToCount(bar);
        for(int i=0;i<labels.length;i++){
            int y=64+i*31,layer=beginRow(c,fx,i,y),index=first+i;
            boolean two=icons==null&&index!=0;
            c.drawBitmap(artwork.icon(icons!=null?icons[i]:two?59942:58934),4,y+4,pixels);
            if(two)c.drawBitmap(artwork.icon(59952),31,y+4,pixels);
            int x=two?58:31;
            c.clipRect(x,y,231,y+31);
            font.setTextSize(25);
            int pan=fx!=null&&index==selected?fx.pan(index,labels[i],font.measureText(labels[i])+x-231):0;
            text(c,labels[i],x-pan,y+24,25,artwork.color(index==selected?"Highlight_text":"Text"));
            c.restoreToCount(layer);
        }
        int end=80+labels.length*31;
        if(fx!=null){int line=fx.dividerY();end=line<0?-1:end+line-226;}
        if(end>0&&end<290){pixels.setColor(artwork.color("Text"));c.drawRect(57,end,175,end+1,pixels);}
        if(count>7){
            int h=Math.max(9,224*7/count),y=65+first*(224-h)/(count-7);
            pixels.setColor(artwork.color("Scrollbar_slider"));c.drawRect(232,y,239,y+h,pixels);
        }
    }

    /** Captured two-line settings rows; source scroll/disabled variants remain separate. */
    public void areaRows(Canvas c,String heading,String[] labels,int[] icons,int selected,int disabledFrom,
                         String left,String right)throws IOException{
        choiceRows(c,heading,labels,icons,selected,disabledFrom,left,right,"Local only - no radio changes");
    }
    public void choiceRows(Canvas c,String heading,String[] labels,int[] icons,int selected,int disabledFrom,
                           String left,String right,String footer)throws IOException{
        title(c,heading);
        MenuMotion.Rows fx=highlight(c,heading,selected,0,labels.length,0);
        for(int i=0;i<labels.length;i++){
            int y=64+i*31,layer=beginRow(c,fx,i,y);
            if(icons[i]!=0)c.drawBitmap(artwork.icon(icons[i]),4,y+4,pixels);
            int clip=c.save();c.clipRect(3,y,232,y+32);
            int color=disabledFrom>0&&i>=disabledFrom?0xffaaaaaa:artwork.color(i==selected?"Highlight_text":"Text");
            int x=icons[i]==0?4:31;
            font.setTextSize(25);
            int pan=fx!=null&&i==selected?fx.pan(i,labels[i],font.measureText(labels[i])+x-231):0;
            c.clipRect(x,y,232,y+32);
            text(c,labels[i],x-pan,y+24,25,color);c.restoreToCount(layer);
        }
        int end=80+labels.length*31;
        if(end<268){pixels.setColor(artwork.color("Text"));c.drawRect(57,end,175,end+1,pixels);}
        if(!footer.isEmpty())centered(c,footer,285,15,artwork.color("Text"));
        softkeys(c,left,right);
    }
    /** Security menus, radio rows and certificates use the narrower 200px selection. */
    public void securityRows(Canvas c,String title,String[] labels,int[] icons,int selected,String left,String right)throws IOException{
        title(c,title);
        int first=Math.max(0,selected-6);
        MenuMotion.Rows fx=highlight(c,title,selected,first,labels.length,15);
        for(int i=first;i<labels.length&&i<first+7;i++){
            int y=64+31*(i-first),save=beginRow(c,fx,i-first,y);
            if(icons!=null&&icons[i]!=0)c.drawBitmap(artwork.icon(icons[i]),4,y+4,pixels);
            int x=icons==null||icons[i]==0?4:31;
            font.setTextSize(25);
            // The animated selection ends at the small bar's edge. Static lists use all available width.
            int rightEdge=fx!=null&&i==selected?215:231;
            int pan=fx!=null&&i==selected&&labels[i]!=null?fx.pan(i,labels[i],font.measureText(labels[i])-(rightEdge-x)):0;
            c.clipRect(pan>0?x:3,y,rightEdge,y+32);
            text(c,labels[i],x-pan,y+24,25,artwork.color(i==selected?"Highlight_text":"Text"));
            c.restoreToCount(save);
        }
        int end=80+labels.length*31;
        if(end<290){pixels.setColor(artwork.color("Text"));c.drawRect(57,end,175,end+1,pixels);}
        if(labels.length>7){
            int h=224*7/labels.length,y=65+first*(224-h)/(labels.length-7);
            pixels.setColor(artwork.color("Scrollbar_background"));c.drawRect(231,64,240,290,pixels);
            pixels.setColor(artwork.color("Scrollbar_slider"));c.drawRect(232,y,239,y+h,pixels);
        }
        softkeys(c,left,right);
    }
    public void areaMore(Canvas c,int selected)throws IOException{
        c.drawColor(0x60ffffff);
        pixels.setColor(artwork.color("Morelist_frame"));c.drawRect(28,188,240,290,pixels);
        pixels.setColor(artwork.color("Morelist"));c.drawRect(29,189,238,289,pixels);
        String[] rows={"Info","Edit description","Delete"};
        for(int i=0;i<rows.length;i++){
            int y=194+31*i;
            if(i==selected)c.drawBitmap(firmwareSized("Morelist_highlight_image",176,33),41,y,pixels);
            text(c,rows[i],33,y+24,25,artwork.color(i==selected?"Morelist_highlight_text":"Morelist_text"));
        }
        softkeys(c,"Select","");
    }
    /** Full input panel with the title field above a 32-pixel text grid. */
    public void templateTitle(Canvas c,String label,SonyEditor editor,String left,String right)throws IOException{
        int save=c.save();c.clipRect(0,28,240,290);
        c.drawBitmap(artwork.themeImage("Input_image"),0,28,pixels);
        c.drawBitmap(artwork.icon(60318),138,32,pixels);
        text(c,label,11,92,25,artwork.color("Input_text"));
        drawEditorText(c,editor,11,124,218,6,17,25,32,-7,290,1,-1);
        c.restoreToCount(save);softkeys(c,left,right);
    }
    public void messageSaved(Canvas c,String label)throws IOException{
        dimMessages(c);c.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        centered(c,label,168,25,artwork.color("Popup_text"));softkeys(c,"","");
    }
    public void dimMessages(Canvas c){
        int saved=c.save();c.clipRect(0,28,240,290);c.drawColor(0x60ffffff);c.restoreToCount(saved);
    }
    public void messageDelete(Canvas c,String subject,String question,String yes,String no)throws IOException{
        c.drawColor(0x60ffffff);c.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        int color=artwork.color("Popup_text");
        List<String> lines=subject.isEmpty()?Collections.emptyList():wrap(subject,25,194);
        int count=Math.min(3,lines.size());
        c.drawBitmap(artwork.icon(60939),22,95-14*count,pixels);
        int save=c.save();c.clipRect(17,145,223,285);
        for(int i=0;i<count;i++)centered(c,lines.get(i),263-(count-i)*29,25,color);
        font.setTextSize(25);int size=Math.max(16,Math.min(25,(int)(5000/Math.max(1,font.measureText(question)))));
        centered(c,question,258,size,color);
        c.restoreToCount(save);softkeys(c,yes,no);
    }
    public void areaDelete(Canvas c,String name)throws IOException{
        c.drawColor(0x60ffffff);c.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        int clip=c.save();c.clipRect(19,54,221,227);
        List<String> lines=wrap(name,25,196);
        for(int i=0;i<lines.size()&&i<6;i++)centered(c,lines.get(i),151-14*(Math.min(6,lines.size())-1)+28*i,25,artwork.color("Popup_text"));
        c.restoreToCount(clip);centered(c,"Delete?",257,25,artwork.color("Popup_text"));softkeys(c,"Yes","No");
    }
    public void areaInfo(Canvas c,String number,String name,boolean marked)throws IOException{
        title(c,"Subscription info");
        pixels.setColor(Color.BLACK);c.drawRect(6,69,232,284,pixels);
        int clip=c.save();c.clipRect(7,70,230,283);c.drawColor(0xffeeecf3);
        String[] rows={"Number:",number,"Description:",name,"Reception:",marked?"On":"Off"};
        try{
            for(int i=0;i<rows.length;i++){
                font.setTypeface(i%2==0?artwork.bold:artwork.regular);
                text(c,rows[i],9,90+i*24,22,Color.BLACK);
            }
            text(c,"Local directory only",9,272,17,Color.BLACK);
        }finally{font.setTypeface(artwork.regular);c.restoreToCount(clip);}
        softkeys(c,"OK","");
    }
    public void rssFeeds(Canvas c,String heading,List<String> rows,int selected,String detail,String left,String right)throws IOException{
        title(c,heading);
        int first=Math.max(0,selected-5),y=64,save=c.save();c.clipRect(0,64,240,290);
        for(int i=first;i<rows.size()&&i<first+6;i++){
            boolean focus=i==selected;
            if(focus)c.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect(18,y,212,y+58),pixels);
            c.drawBitmap(artwork.icon(61077),4,y+4,pixels);
            int color=artwork.color(focus?"Highlight_text":"Text");
            int clip=c.save();c.clipRect(31,y,230,y+(focus?58:32));
            text(c,rows.get(i),31,y+24,25,color);
            if(focus)text(c,detail,31,y+49,22,color);
            c.restoreToCount(clip);y+=focus?58:32;
        }
        if(y+17<290){pixels.setColor(artwork.color("Text"));c.drawRect(57,y+17,175,y+18,pixels);}
        c.restoreToCount(save);softkeys(c,left,right);
    }
    public void rssNetworks(Canvas c,String heading,List<String> rows,int selected,int current,String left)throws IOException{
        title(c,heading);
        for(int i=0;i<2;i++){
            int y=64+31*i;
            if(i==selected)c.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect(0,y,231,y+32),pixels);
            c.drawBitmap(artwork.icon(i==current?58914:60983),4,y+4,pixels);
            text(c,rows.get(i),31,y+24,25,artwork.color(i==selected?"Highlight_text":"Text"));
        }
        pixels.setColor(artwork.color("Text"));c.drawRect(57,141,175,142,pixels);softkeys(c,left,"");
    }
    public void rssAddress(Canvas c,SonyEditor editor,String left,String right)throws IOException{
        c.drawColor(0x70000000);
        int clip=c.save();c.clipRect(2,237,236,290);c.drawColor(Color.WHITE);
        pixels.setColor(Color.BLACK);pixels.setAlpha(255);
        c.drawRect(2,237,236,238,pixels);c.drawRect(2,259,236,260,pixels);
        c.drawBitmap(artwork.icon(61064),6,262,pixels);
        c.clipRect(35,260,232,289);font.setTextSize(20);
        float offset=Math.max(0,font.measureText(editor.text,0,editor.cursor)-190);
        text(c,editor.text,37-offset,281,20,Color.BLACK);
        float caret=37-offset+font.measureText(editor.text,0,editor.cursor);
        c.drawRect(caret,265,caret+1,285,pixels);c.restoreToCount(clip);
        softkeys(c,left,right);
    }
    /** Email Inbox reference, settings-finish-full-shell-06/email-settings-list.png. */
    public void emailFolder(Canvas c,String heading,List<String> subjects,List<String> people,
                            List<Boolean> unread,int selected,String left,String right)throws IOException{
        title(c,heading);
        int first=Math.max(0,selected-2),save=c.save();
        c.clipRect(0,64,240,290);
        for(int i=first;i<subjects.size()&&i<first+4;i++){
            int y=64+(i-first)*61;
            if(i==selected)c.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect(18,y,212,y+58),pixels);
            if(unread.get(i))c.drawBitmap(artwork.icon(60749),4,y+4,pixels);
            int color=artwork.color(i==selected?"Highlight_text":"Text");
            int clip=c.save();c.clipRect(31,y,230,y+58);
            text(c,subjects.get(i),unread.get(i)?46:31,y+24,25,color);
            text(c,people.get(i),31,y+49,22,color);
            c.restoreToCount(clip);
        }
        if(subjects.size()<=3){
            int y=subjects.isEmpty()?150:89+subjects.size()*61;
            int clip=c.save();c.clipRect(57,y,175,y+1);c.drawColor(artwork.color("Text"));c.restoreToCount(clip);
        }
        c.restoreToCount(save);softkeys(c,left,right);
    }
    /** Scroll long selected values without retaining the displayed contact data in MenuMotion. */
    public int contactPan(int row,String value,int size,int available){
        return rowPan(row,value,size,available);
    }
    public int rowPan(int row,String value,int size,int available){
        if(motion==null||!motion.enabled()||value==null||value.isEmpty())return 0;
        font.setTextSize(size);
        float overflow=font.measureText(value)-available;
        return overflow<=0?0:motion.list.pan(row,Integer.toString(value.hashCode()),overflow);
    }
    public MenuMotion.Rows messageMotion(String key,int y,int count){
        if(motion==null||!motion.enabled())return null;
        motion.list.sample("SMS:"+key,0,1,y,count);
        return motion.list;
    }
    public MenuMotion.Rows callHistoryMotion(int tab,int focusY,int count){
        if(motion==null||!motion.enabled())return null;
        motion.list.sample("CallHistory",tab,4,focusY,count);
        return motion.list;
    }
    public MenuMotion.Rows alarmMotion(int tab,int focusY,int count){
        if(motion==null||!motion.enabled())return null;
        MenuMotion.Rows rows=motion.list;
        rows.sample(tab<0?"Alarms":"AlarmEditor",Math.max(0,tab),tab<0?1:2,focusY,count);
        return rows;
    }
    /** Calendar appointment tabs from the General and Details LCD captures. */
    public void appointmentRows(Canvas c,String heading,int tab,String[] labels,String[] values,
                                int selected,String left,String right)throws IOException{
        int first=Math.max(0,selected-1),focus=96+57*(selected-first);
        MenuMotion.Rows fx=motion!=null&&motion.enabled()?motion.list:null;
        if(fx!=null)fx.sample("Appointment",tab,2,focus,3);
        c.drawBitmap(firmwareSized("Tab_image",234,68),0,28,null);
        for(int pass=0;pass<2;pass++){
            boolean active=pass==1;
            int index=active?tab:1-tab,x=index==0?0:active?37:48;
            pixels.setAlpha(active||fx==null?255:fx.tabAlpha(1));
            c.drawBitmap(artwork.themeImage(active?"Tab_selected_image":"Tab_unselected_image"),x,28,pixels);
            c.drawBitmap(artwork.icon((index==0?58829:58827)+(active?0:1)),x+2,30,pixels);
        }
        pixels.setAlpha(255);
        int save=c.save();c.translate(0,32);chrome.drawTabTitle(c,heading);c.restoreToCount(save);
        save=c.save();c.clipRect(0,96,231,290);
        if(fx!=null)c.translate(fx.slide,0);
        pixels.setAlpha(fx==null?255:fx.alpha(selected-first));
        c.drawBitmap(firmwareSized("Highlight_small_image",194,58),18,fx==null?focus:fx.y,pixels);
        pixels.setAlpha(255);
        for(int row=0;row<3&&first+row<labels.length;row++){
            int i=first+row,y=96+57*row,layer=beginRow(c,fx,row,y);
            c.clipRect(4,y,230,y+57);
            int color=artwork.color(i==selected?"Highlight_text":"Text");
            text(c,labels[i]+":",4,y+24,25,color);
            font.setTextSize(22);
            int pan=fx!=null&&i==selected?fx.pan(row,values[i],font.measureText(values[i])-226):0;
            text(c,values[i],4-pan,y+49,22,color);
            c.restoreToCount(layer);
        }
        c.restoreToCount(save);
        pixels.setColor(artwork.color("Scrollbar_background"));c.drawRect(231,97,240,290,pixels);
        int h=191*3/labels.length,y=98+Math.min(first,labels.length-3)*(191-h)/(labels.length-3);
        pixels.setColor(artwork.color("Scrollbar_slider"));c.drawRect(232,y,239,y+h,pixels);
        if(first+2==labels.length){
            pixels.setColor(artwork.color("Text"));c.drawRect(57,239,175,240,pixels);
        }
        softkeys(c,left,right);
    }

    public void settingsPairs(Canvas c,String heading,List<String> labels,List<String> values,int selected,String left,String right)throws IOException{
        if(labels.size()!=values.size())throw new IllegalArgumentException("Setting labels/values must pair");
        title(c,heading);int first=Math.max(0,selected-3),save=c.save();c.clipRect(0,64,240,290);
        for(int i=first;i<labels.size()&&i<first+4;i++){
            int y=64+(i-first)*61;if(i==selected)c.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect(18,y,212,y+58),pixels);
            int color=artwork.color(i==selected?"Highlight_text":"Text"),clip=c.save();c.clipRect(4,y,230,y+61);
            text(c,labels.get(i),4,y+24,25,color);text(c,values.get(i),4,y+49,22,color);c.restoreToCount(clip);
        }c.restoreToCount(save);softkeys(c,left,right);
    }
    public void messageReview(Canvas c,String recipient,String left,String right)throws IOException{
        c.drawBitmap(artwork.themeImage("Input_small_image"),0,64,pixels);title(c,text("Send message"));
        c.drawBitmap(artwork.icon(60816),10,80,pixels);
        String prefix=text("To:")+" ";font.setTypeface(artwork.bold);text(c,prefix,21,178,20,artwork.color("Input_text"));float x=21+font.measureText(prefix);font.setTypeface(artwork.regular);
        int save=c.save();c.clipRect(21,153,224,184);text(c,recipient,x,178,20,artwork.color("Input_text"));c.restoreToCount(save);softkeys(c,left,right);
    }
    public void messageExit(Canvas c,int selected,String left,String right)throws IOException{
        c.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        List<String> prompt=wrap(text("You are about to exit"),25,194);for(int i=0;i<prompt.size();i++)centered(c,prompt.get(i),84+i*28,25,artwork.color("Popup_text"));
        String[] rows={text("Save message"),text("Don't save"),text("Continue writing")};int save=c.save();c.clipRect(17,176,223,272);
        for(int i=0;i<rows.length;i++){int y=176+i*31;if(i==selected)c.drawBitmap(firmwareSized("Popup_highlight_image",176,33),27,y,pixels);text(c,rows[i],18,201+i*31,25,artwork.color(i==selected?"Popup_highlight_text":"Popup_text"));}
        c.restoreToCount(save);softkeys(c,left,right);
    }
    /** Exact first visible symbol page. Private pictograms retain their original bank art. */
    public void symbolPalette(Canvas c,int selected,String left,String right)throws IOException{
        pixels.setColor(artwork.color("Popup_frame"));c.drawRect(13,44,228,272,pixels);
        pixels.setColor(artwork.color("Popup"));c.drawRect(14,45,227,271,pixels);
        c.drawBitmap(firmwareSized("Popup_title_image",195,36),21,45,pixels);centered(c,text("Add symbol"),70,22,artwork.color("Popup_title_text"));
        int save=c.save();c.clipRect(14,82,218,271);
        for(int i=0;i<OriginalSymbolPalette.SIZE;i++){
            int col=i%7,row=i/7,x=21+27*col,y=85+26*row;
            if(i==selected){pixels.setColor(artwork.color("Input_popup"));c.drawRect(x,y,x+28,y+28,pixels);pixels.setColor(artwork.color("Popup_highlight"));c.drawRect(x+1,y+1,x+27,y+27,pixels);}
            int icon=OriginalSymbolPalette.iconId(i),cp=OriginalSymbolPalette.codePoint(i);
            if(icon!=0)c.drawBitmap(artwork.icon(icon),23+27*col,86+26*row,pixels);
            else if(cp!=10&&cp!=0x2029){font.setTextSize(25);float origin=x+14-font.measureText(String.valueOf((char)cp))/2;text(c,String.valueOf((char)cp),origin,107+26*row,25,artwork.color("Popup_text"));}
        }
        c.restoreToCount(save);softkeys(c,left,right);
    }
    /** Three File manager tabs, with a six-row body below the fixed title. */
    public void storageRows(Canvas c,String heading,int tab,List<String> labels,int[] icons,
                            int selected,String left,String right)throws IOException{
        MenuMotion.Rows fx=motion!=null&&motion.enabled()?motion.list:null;
        int first=Math.max(0,selected-5),focus=96+31*(selected-first);
        if(fx!=null)fx.sample("FileManager",tab,3,focus,Math.min(6,labels.size()));
        c.drawBitmap(artwork.themeImage("Tab_image"),0,28,null);
        for(int j=0;j<=3;j++){
            int i=j==3?tab:j;
            if(j<3&&i==tab)continue;
            boolean current=j==3;
            int x=current?Math.max(0,48*i-11):48*i;
            Bitmap bg=artwork.themeImage(current?"Tab_selected_image":"Tab_unselected_image");
            Bitmap icon=artwork.icon(59963+2*i+(current?0:1));
            pixels.setAlpha(current||fx==null?255:fx.tabAlpha(Math.abs(i-tab)));
            c.drawBitmap(bg,x,28,pixels);c.drawBitmap(icon,x+(bg.getWidth()-icon.getWidth())/2,30,pixels);
        }
        pixels.setAlpha(255);
        int save=c.save();c.translate(0,32);chrome.drawTabTitle(c,heading);c.restoreToCount(save);
        save=c.save();c.clipRect(0,96,240,290);
        if(fx!=null)c.translate(fx.slide,0);
        if(!labels.isEmpty()){
            pixels.setAlpha(fx==null?255:fx.alpha(selected-first));
            c.drawBitmap(firmwareSized("Highlight_small_image",197,33),18,fx==null?focus:fx.y,pixels);
            pixels.setAlpha(255);
        }
        for(int i=first;i<Math.min(first+6,labels.size());i++){
            int row=i-first,y=97+31*row,layer=beginRow(c,fx,row,y);
            int icon=icons[i],x=icon==0?6:31;
            if(icon!=0)c.drawBitmap(artwork.icon(icon),4,y+3,null);
            c.clipRect(x,y,231,y+31);
            String label=labels.get(i);font.setTextSize(25);
            int pan=fx!=null&&i==selected?fx.pan(i,label,font.measureText(label)+x-231):0;
            text(c,label,x-pan,y+23,25,artwork.color(i==selected?"Highlight_text":"Text"));
            c.restoreToCount(layer);
        }
        if(labels.size()>6){
            pixels.setColor(artwork.color("Scrollbar_background"));c.drawRect(231,97,240,290,pixels);
            int h=Math.max(10,193*6/labels.size()),y=97+(193-h)*first/(labels.size()-6);
            pixels.setColor(artwork.color("Scrollbar_slider"));c.drawRect(232,y,239,y+h,pixels);
        }
        c.restoreToCount(save);softkeys(c,left,right);
    }

    /** Original editor More side panel; caller first draws the editor it overlays. */
    public void messageMore(Canvas c,List<String> rows,int selected,String left,String right)throws IOException{
        messageMore(c,rows,selected,left,right,0);
    }
    public void messageMore(Canvas c,List<String> rows,int selected,String left,String right,int arrowMask)throws IOException{
        messageMore(c,rows,selected,left,right,arrowMask,0);
    }
    public void messageMore(Canvas c,List<String> rows,int selected,String left,String right,int arrowMask,int disabled)throws IOException{
        sideMenu(c,rows,selected,left,right,arrowMask,disabled,45);
    }
    public void contactMore(Canvas c,List<String> rows,int selected,String left,int arrowMask,int disabled)throws IOException{
        // Contacts LCD 900 starts text twelve pixels left of Messaging.
        sideMenu(c,rows,selected,left,"",arrowMask,disabled,33);
    }
    private void sideMenu(Canvas c,List<String> rows,int selected,String left,String right,int arrowMask,int disabled,int textX)throws IOException{
        // Original three-row panel starts at 188, six-row at 95. Keep the final row fixed.
        int box=c.save();
        if(motion!=null&&motion.enabled()){
            float scale=motion.more.scale();
            c.scale(scale,scale,240,289);
        }
        int top=95+31*Math.max(0,6-rows.size());
        pixels.setColor(artwork.color("Morelist_frame"));c.drawRect(28,top,240,289,pixels);
        pixels.setColor(artwork.color("Morelist"));c.drawRect(29,top+1,238,288,pixels);
        if(artwork.optional("Morelist_image")!=null)
            c.drawBitmap(firmwareSized("Morelist_image",212,288-top),28,top,pixels);
        int first=Math.max(0,selected-5),save=c.save();c.clipRect(29,top+1,231,288);
        if(selected>=0&&selected<rows.size())c.drawBitmap(firmwareSized("Morelist_highlight_image",176,33),
                41,panelY("more"+top,top+6+(selected-first)*31),pixels);
        for(int i=first;i<rows.size()&&i<first+6;i++){
            int y=top+6+(i-first)*31;
            font.setTextSize(25);
            float width=font.measureText(rows.get(i));
            if(width>213-textX)font.setTextScaleX((213-textX)/width);
            int ink=artwork.color(i==selected?"Morelist_highlight_text":"Morelist_text");
            if(i<32&&(disabled&(1<<i))!=0)ink=(ink&0xffffff)|0x80000000;
            text(c,rows.get(i),textX,y+24,25,ink);
            font.setTextScaleX(1);
            if(i<32&&(arrowMask&(1<<i))!=0){
                pixels.setColor(0xff777777);
                for(int dx=0;dx<8;dx++)c.drawRect(217+dx,y+11+dx/2,218+dx,y+21-dx/2,pixels);
            }
        }c.restoreToCount(save);
        if(rows.size()>6){pixels.setColor(artwork.color("Morelist_scrollbar_background"));c.drawRect(231,97,239,288,pixels);int height=Math.max(10,191*6/rows.size()),slider=97+(191-height)*first/(rows.size()-6);pixels.setColor(artwork.color("Morelist_scrollbar_slider"));c.drawRect(232,slider,238,slider+height,pixels);}
        c.restoreToCount(box);
        softkeys(c,left,right);
    }
    /** Recovered Write-new popup profile. Rows may omit icons (numeric ID 0). */
    public void popup(Canvas c,String title,List<String> rows,int selected,int[] originalIconIds,String left,String right)throws IOException{
        background(c);
        if(menuBackdrop!=null)menuBackdrop.draw(c);
        c.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        c.drawBitmap(firmwareSized("Popup_title_image",195,36),23,44,pixels);
        centered(c,title,69,22,artwork.color("Popup_title_text"));
        int first=Math.max(0,selected-5),save=c.save();c.clipRect(16,85,223,258);
        if(selected>=0&&selected<rows.size())c.drawBitmap(firmwareSized("Popup_highlight_image",176,33),
                27,panelY("popup"+title,86+31*(selected-first)),pixels);
        if(rows.size()==3&&originalIconIds!=null&&originalIconIds.length==3&&originalIconIds[0]==60504){
            pixels.setColor(artwork.color("Popup_text"));c.drawRect(64,195,168,196,pixels);
        }
        if(rows.size()==4&&originalIconIds!=null){
            int divider=motion!=null&&motion.enabled()?motion.panel.dividerY():226;
            pixels.setColor(artwork.color("Popup_text"));
            if(divider>=0){
                pixels.setAlpha(50+(divider-213)*205/13);
                c.drawRect(64,divider,168,divider+1,pixels);
                pixels.setAlpha(255);
            }
        }
        for(int i=first;i<rows.size()&&i<first+6;i++){
            int row=i-first,y=86+31*row;
            if(originalIconIds!=null&&i<originalIconIds.length&&originalIconIds[i]!=0)c.drawBitmap(artwork.icon(originalIconIds[i]),18,90+31*row,pixels);
            int x=originalIconIds==null?18:45,clip=c.save();c.clipRect(x,y,222,y+33);
            text(c,rows.get(i),x,y+24,25,artwork.color(i==selected?"Popup_highlight_text":"Popup_text"));c.restoreToCount(clip);
        }
        c.restoreToCount(save);softkeys(c,left,right);
    }
    public Bitmap firmwareSized(String property,int width,int height)throws IOException{
        if(sizedRevision!=artwork.revision()){firmwareSized.clear();sizedRevision=artwork.revision();}
        String key=property+":"+width+":"+height;
        Bitmap source=artwork.themeImage(property);
        Scaled result=firmwareSized.get(key);
        int generation=source.getGenerationId();
        if(result==null||result.sourceGeneration!=generation){
            if(result==null){result=new Scaled(width,height);firmwareSized.put(key,result);}
            int sw=source.getWidth(),sh=source.getHeight();
            if(originalPixels.length<sw*sh)originalPixels=new int[sw*sh];
            if(scaledPixels.length<width*height)scaledPixels=new int[width*height];
            source.getPixels(originalPixels,0,sw,0,0,sw,sh);
            // Original popup probes support edge-anchored nearest sampling, not Skia's centre sampling.
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)scaledPixels[y*width+x]=originalPixels[(y*sh/height)*sw+x*sw/width];
            result.image.setPixels(scaledPixels,0,width,0,0,width,height);
            result.sourceGeneration=generation;
        }
        return result.image;
    }
    private void drawEditorText(Canvas c,SonyEditor editor,int originX,int firstBaseline,int width,int rows,int caretHeight)throws IOException{
        drawEditorText(c,editor,originX,firstBaseline,width,rows,caretHeight,22,24,0,283);
    }
    private void drawEditorText(Canvas c,SonyEditor editor,int originX,int firstBaseline,int width,int rows,int caretHeight,int size,int pitch,int caretOffset,int bottom)throws IOException{
        drawEditorText(c,editor,originX,firstBaseline,width,rows,caretHeight,size,pitch,caretOffset,bottom,0);
    }
    private void drawEditorText(Canvas c,SonyEditor editor,int originX,int firstBaseline,int width,int rows,int caretHeight,int size,int pitch,int caretOffset,int bottom,int textInset)throws IOException{
        drawEditorText(c,editor,originX,firstBaseline,width,rows,caretHeight,size,pitch,caretOffset,bottom,textInset,-1);
    }
    private void drawEditorText(Canvas c,SonyEditor editor,int originX,int firstBaseline,int width,int rows,int caretHeight,int size,int pitch,int caretOffset,int bottom,int textInset,int anchor)throws IOException{
        font.setTextSize(size);
        // Keep source offsets and whitespace, so moving within a wrapped body
        // never jumps to a different character or hides the editing caret.
        List<Integer> starts=new ArrayList<>(),ends=new ArrayList<>();String value=editor.text;int start=0;
        while(true){
            int newline=value.indexOf('\n',start),paragraph=value.indexOf('\u2029',start);if(paragraph>=0&&(newline<0||paragraph<newline))newline=paragraph;int end=newline<0?value.length():newline;
            if(start==end){starts.add(start);ends.add(end);}
            while(start<end){
                int count=font.breakText(value,start,end,true,width,null);
                if(count>0&&start+count<end&&Character.isHighSurrogate(value.charAt(start+count-1))&&Character.isLowSurrogate(value.charAt(start+count)))count--;
                if(count<1)count=Character.charCount(value.codePointAt(start));
                if(start+count<end){int space=value.lastIndexOf(' ',start+count-1);if(space>=start)count=space-start+1;}
                starts.add(start);ends.add(start+count);start+=count;
            }
            if(newline<0)break;start=newline+1;
        }
        int[] firsts=new int[starts.size()],lasts=new int[ends.size()];for(int i=0;i<firsts.length;i++){firsts[i]=starts.get(i);lasts[i]=ends.get(i);}
        editor.visualLines(firsts,lasts);int first=editor.visibleFirstLine(rows),caret=editor.cursorLine();
        int ink=artwork.color("Input_text");
        int selectionStart=anchor<0?editor.cursor:Math.min(anchor,editor.cursor);
        int selectionEnd=Math.max(anchor,editor.cursor);
        int saved=c.save();c.clipRect(originX,firstBaseline-pitch,originX+width+1,bottom);
        for(int i=first;i<first+rows&&i<firsts.length;i++){
            float baseline=firstBaseline+(i-first)*pitch,top=baseline+caretOffset-caretHeight;
            String line=value.substring(firsts[i],lasts[i]);
            boolean rtl=!line.isEmpty()&&new java.text.Bidi(line,java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).isRightToLeft();
            float edge=originX+width;
            float left=rtl?edge-font.measureText(line):originX+textInset;
            text(c,line,left,baseline,size,ink);
            int from=Math.max(firsts[i],selectionStart),to=Math.min(lasts[i],selectionEnd);
            if(from<to){
                // Frame 589: full row pitch in normal ink, marked ink over it.
                // Clip a second pass of the same shaped line to preserve glyph advances.
                float x1=originX+font.measureText(value,firsts[i],from);
                float x2=originX+font.measureText(value,firsts[i],to);
                if(rtl){
                    x1=edge-font.getRunAdvance(line,0,line.length(),0,line.length(),true,to-firsts[i]);
                    x2=edge-font.getRunAdvance(line,0,line.length(),0,line.length(),true,from-firsts[i]);
                }
                int span=c.save();c.clipRect(x1,top,x2,top+pitch);
                c.drawColor(ink);
                text(c,line,left,baseline,size,artwork.color("Input_marked_text"));
                c.restoreToCount(span);
            }
            if(i==caret&&selectionStart==selectionEnd){
                float x=originX+font.measureText(value,firsts[i],Math.min(editor.cursor,lasts[i]));
                if(rtl)x=edge-font.getRunAdvance(line,0,line.length(),0,line.length(),true,Math.min(editor.cursor,lasts[i])-firsts[i]);
                pixels.setColor(ink);c.drawRect(x,top,x+1,baseline+caretOffset,pixels);
            }
        }
        c.restoreToCount(saved);
    }
}
