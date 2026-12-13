package dev.k770.nativeui.files;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

/** File manager List and Thumbnail list on the 240 x 320 LCD (files-final-b 61/63, 95/97, 117/119). */
final class FileListView {
    private static final int TOP=64, RIGHT=231, BOTTOM=290;
    private static final int PICTURE=59920, VIDEO=59944, DOCUMENT=59919, THEME=59942;
    private final SonyUi ui;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleDateFormat modified=new SimpleDateFormat("dd-MMM-yyyy HH:mm",Locale.ENGLISH);

    FileListView(SonyUi ui){
        this.ui=ui;
        paint.setTypeface(ui.artwork.regular);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    void draw(Canvas c,FilesSession session,int selected,String title,String left,String right,
              boolean thumbnails,Set<String> marks) throws IOException {
        draw(c,session,selected,title,left,right,thumbnails,marks,0);
    }

    void draw(Canvas c,FilesSession session,int selected,String title,String left,String right,
              boolean thumbnails,Set<String> marks,int tab) throws IOException {
        heading(c,title,tab);
        int size=session.entries.size(),capacity=thumbnails?3:7,pitch=thumbnails?64:31;
        int first=Math.max(0,Math.min(selected,size-1)-capacity+1);
        int count=Math.min(capacity,size-first);
        Bitmap[] frames=thumbnails&&count>0?session.thumbnails(first,count):null;
        int memory=storageIcon(session);
        for(int row=0;row<count;row++){
            int index=first+row,y=TOP+row*pitch;
            Info entry=session.entries.get(index);
            boolean focus=index==selected,marking=marks!=null&&entry.regular;
            if(focus){
                if(thumbnails)c.drawBitmap(ui.firmwareSized("Highlight_image",194,58),18,y,null);
                else c.drawBitmap(ui.firmwareSized("Highlight_small_image",200,32),15,y,null);
            }
            int ink=ui.artwork.color(focus?"Highlight_text":"Text");
            int type=typeIcon(entry),x;
            if(thumbnails){
                Bitmap frame=frames[row];
                if(focus&&type==PICTURE&&ui.motionTime()>=0){
                    Bitmap animated=session.animatedThumbnail(index,ui.animationTime());
                    if(animated!=null)frame=animated;
                }
                thumbnail(c,entry,type,frame,y);
                x=66;
                if(type==VIDEO){
                    c.drawBitmap(ui.artwork.icon(VIDEO),66,y+4,null);
                    x=97;
                }
            }else{
                c.drawBitmap(ui.artwork.icon(type),4,y+4,null);
                if(!entry.directory&&tab==0)c.drawBitmap(ui.artwork.icon(memory),31,y+4,null);
                x=entry.directory||tab!=0?31:58;
            }
            if(marking)c.drawBitmap(ui.artwork.icon(marks.contains(entry.uri)?58916:58912),202,y+4,null);
            // Only the label loses a recognized suffix. Information and actions use the original Info.
            String label=entry.directory||type==DOCUMENT?entry.name:PictureBrowser.caption(entry.name);
            int edge=marking?201:RIGHT;
            int pan=focus?ui.rowPan(index,label,25,edge-x):0;
            line(c,label,x,y+24,edge,25,ink,pan);
            if(thumbnails&&!entry.directory&&entry.modified>0)
                line(c,modified.format(new Date(entry.modified)),66,y+46,RIGHT,22,ink,0);
        }
        if(size>capacity){
            rect(c,231,64,240,290,"Scrollbar_background");
            int height=Math.max(9,224*capacity/size),top=65+(224-height)*first/(size-capacity);
            rect(c,232,top,239,top+height,"Scrollbar_slider");
        }else if(count>0){
            int end=TOP+pitch*count+(thumbnails?33:16);
            if(end<BOTTOM)rect(c,57,end,175,end+1,"Text");
        }
        ui.softkeys(c,left,right);
    }

    private void heading(Canvas c,String title,int tab) throws IOException {
        ui.artwork.overlay(c,"Title_small_image",0,28);
        paint.setTextSize(22);
        int start=Math.max(3,(int)((209-paint.measureText(title))/2));
        c.drawBitmap(ui.artwork.icon(tab==2?60014:tab==1?60013:60012),start,35,null);
        line(c,title,start+31,58,237,22,ui.artwork.color("Title_text"),0);
    }

    private void line(Canvas c,String text,int x,int baseline,int edge,int size,int ink,int pan){
        // Stationary labels end at a complete character. In motion the viewport clips both edges.
        if(pan==0){
            paint.setTextSize(size);
            int end=paint.breakText(text,true,edge-x,null);
            if(end<text.length()){
                if(end>0&&Character.isHighSurrogate(text.charAt(end-1)))end--;
                text=text.substring(0,end);
            }
        }
        int save=c.save();
        c.clipRect(x,baseline-size,edge,baseline+7);
        ui.text(c,text,x-pan,baseline,size,ink);
        c.restoreToCount(save);
    }

    private void thumbnail(Canvas c,Info entry,int type,Bitmap frame,int y) throws IOException {
        if(entry.directory)c.drawBitmap(ui.artwork.icon(59975),13,y+13,null);
        else if(frame!=null){
            // A 176 x 144 frame fills 55 x 45, a 240 x 320 portrait fills 33 x 45.
            int w=frame.getWidth(),h=frame.getHeight();
            int width=Math.max(1,Math.min(60,w*45/h)),height=Math.max(1,Math.min(45,h*60/w));
            int x=4+(60-width)/2,top=y+7+(45-height)/2;
            c.drawBitmap(frame,null,new Rect(x,top,x+width,top+height),null);
        }else{
            int fallback=type==PICTURE?59982:type==VIDEO?60008:type;
            Bitmap icon=ui.artwork.icon(fallback);
            c.drawBitmap(icon,34-icon.getWidth()/2,y+29-icon.getHeight()/2,null);
        }
    }

    private static int storageIcon(FilesSession session){
        for(StorageLocations.Place place:session.places)
            if(place.path.equals(session.tree))return place.root.primary?59952:59917;
        return 59952;
    }

    private static int typeIcon(Info item){
        if(item.directory)return "Ringtones".equalsIgnoreCase(item.name)||"VideoDJ".equalsIgnoreCase(item.name)
                ||"VideoDJ\u2122".equalsIgnoreCase(item.name)?59954:59911;
        if(PictureBrowser.isPicture(item))return PICTURE;
        if(PictureBrowser.isVideo(item))return VIDEO;
        String name=item.name.toLowerCase(Locale.ROOT);
        if(name.endsWith(".thm"))return THEME;
        if(name.endsWith(".jar")||name.endsWith(".jad"))return 59914;
        if(name.endsWith(".mid")||name.endsWith(".midi"))return 59932;
        if(name.endsWith(".m4a"))return 59930;
        if(name.endsWith(".mp3"))return 59933;
        if(name.endsWith(".aac"))return 59924;
        if(name.endsWith(".wav"))return 59938;
        if(name.endsWith(".wma"))return 59939;
        if(item.mime.startsWith("audio/")||LocalFiles.mime(name).startsWith("audio/"))return 59928;
        return DOCUMENT;
    }

    private void rect(Canvas c,int x,int y,int right,int bottom,String color) throws IOException {
        paint.setColor(ui.artwork.color(color));
        c.drawRect(x,y,right,bottom,paint);
    }
}
