package dev.k770.nativeui.files;

import android.graphics.*;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Grid from files-final-b 031-034, 059/065, 093/099 and 113/115. Viewer from files-deep-a. */
final class PictureCanvas {
    private final Paint paint=new Paint();
    private final Paint lettering=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PictureMotion motion=new PictureMotion();
    private int liveColumns;
    private final SonyUi ui;
    PictureCanvas(SonyUi ui){
        this.ui=ui;
        lettering.setTypeface(ui.artwork.regular);
        lettering.setFontFeatureSettings("kern=0,liga=0");
        lettering.setStrokeWidth(2);
        lettering.setStrokeJoin(Paint.Join.ROUND);
    }

    void grid(Canvas canvas,FilesSession session,int selected,String heading,String left,String right) throws IOException {
        grid(canvas,session,selected,heading,left,right,3,null);
    }

    void grid(Canvas canvas,FilesSession session,int selected,String heading,String left,String right,
              int columns,Set<String> marks) throws IOException {
        if(columns!=3&&columns!=5)throw new IllegalArgumentException("Expected 3 or 5 columns");
        boolean small=columns==5;
        int count=columns*columns,first=selected/count*count;
        int width=small?45:75,height=small?35:57,top=small?101:108;
        Bitmap[] page=session.thumbnails(first,count);
        long now=ui.motionTime();
        if(now>=0&&columns!=liveColumns){
            // Both sizes can have the same page start. Restart the reveal only on live draws.
            motion.viewer(now);
            liveColumns=columns;
        }
        Info current=session.entries.get(motion.grid(session.pictures,first,selected,now));
        paint.setColor(0xffcdcbd6);
        canvas.drawRect(5,28,234,96,paint);
        canvas.drawBitmap(ui.artwork.icon(60012),3,35,null);
        if(!current.directory)canvas.drawBitmap(ui.artwork.icon(storageIcon(session)),2,62,null);
        int save=canvas.save();
        canvas.clipRect(0,28,233,96);
        ui.text(canvas,heading,33,58,22,0xff440044);
        boolean media=PictureBrowser.isPicture(current)||PictureBrowser.isVideo(current);
        ui.text(canvas,media?PictureBrowser.caption(current.name):current.name,
                current.directory?3:31,current.directory?77:83,18,0xff440044);
        canvas.restoreToCount(save);
        paint.setColor(Color.BLACK);
        canvas.drawRect(0,96,240,290,paint);
        int rank=0;
        for(int i=0;i<page.length&&first+i<session.entries.size();i++){
            Info item=session.entries.get(first+i);
            int x=3+width*(i%columns),y=top+height*(i/columns);
            int cx=x+(width+1)/2,cy=y+(height+1)/2;
            boolean picture=PictureBrowser.isPicture(item),video=PictureBrowser.isVideo(item);
            boolean ready=!(picture||video)||motion.visible(first+i,rank++,now);
            Bitmap image=picture||video?page[i]:null;
            if(picture&&first+i==selected&&ready&&now>=0){
                Bitmap frame=session.animatedThumbnail(selected,ui.animationTime());
                if(frame!=null)image=frame;
            }
            if(!ready)border(canvas,x+2,y+2,width-3,height-3,0xff525552);
            else if(image!=null)thumbnail(canvas,image,x+2,y+2,width-3,height-3);
            else{
                Bitmap icon=ui.artwork.icon(typeIcon(item,picture,video));
                canvas.drawBitmap(icon,cx-icon.getWidth()/2,cy-icon.getHeight()/2,null);
            }
            boolean marking=marks!=null&&item.regular;
            if(video){
                // Keep the filmstrip visible beside the checkbox in marking mode.
                int badgeX=marking?x-8:x+(small?18:49);
                canvas.drawBitmap(ui.artwork.icon(60016),badgeX,y+(small?6:31),null);
            }
            if(marking){
                int check=marks.contains(item.uri)?58916:58912;
                canvas.drawBitmap(ui.artwork.icon(check),x+(small?19:49),y+(small?9:31),null);
            }
            if(first+i==selected){
                border(canvas,x,y,width,height,Color.WHITE);
                paint.setColor(0xff9c999c);
                canvas.drawRect(x+width,y,x+width+1,y+height+1,paint);
                canvas.drawRect(x,y+height,x+width,y+height+1,paint);
            }
        }
        ui.softkeys(canvas,left,right);
    }

    private static int storageIcon(FilesSession session){
        for(StorageLocations.Place place:session.places)
            if(place.path.equals(session.tree))return place.root.primary?60014:60013;
        return 60014;
    }

    private static int typeIcon(Info item,boolean picture,boolean video){
        if(item.directory)return 59975;
        if(picture)return 59982;
        if(video)return 60008;
        String name=item.name.toLowerCase(Locale.ROOT);
        if(item.mime.startsWith("audio/")||LocalFiles.mime(name).startsWith("audio/"))return 59984;
        if(name.endsWith(".thm"))return 60003;
        if(name.endsWith(".jar")||name.endsWith(".jad"))return 59976;
        if(name.endsWith(".swf"))return 59974;
        return 59919;
    }

    private void thumbnail(Canvas canvas,Bitmap bitmap,int x,int y,int width,int height){
        // The LCD truncates both the scaled size and the left/top margins.
        int w=Math.max(1,Math.min(width,bitmap.getWidth()*height/bitmap.getHeight()));
        int h=Math.max(1,Math.min(height,bitmap.getHeight()*width/bitmap.getWidth()));
        x+=(width-w)/2;
        y+=(height-h)/2;
        canvas.drawBitmap(bitmap,null,new Rect(x,y,x+w,y+h),null);
    }

    private void border(Canvas canvas,int x,int y,int w,int h,int color){
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawRect(x+.5f,y+.5f,x+w-.5f,y+h-.5f,paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void fit(Canvas canvas,Bitmap bitmap,int x,int y,int width,int height,boolean enlarge){
        float scale=Math.min((float)width/bitmap.getWidth(),(float)height/bitmap.getHeight());
        if(!enlarge)scale=Math.min(1f,scale);
        int w=Math.max(1,Math.round(bitmap.getWidth()*scale)),h=Math.max(1,Math.round(bitmap.getHeight()*scale));
        canvas.drawBitmap(bitmap,null,new Rect(x-w/2,y-h/2,x-w/2+w,y-h/2+h),null);
    }

    private void outlined(Canvas canvas,String label,int x,int baseline,int size,Paint.Align align){
        lettering.setTextSize(size);
        lettering.setTextAlign(align);
        lettering.setStyle(Paint.Style.STROKE);
        lettering.setColor(Color.BLACK);
        canvas.drawText(label,x,baseline,lettering);
        lettering.setStyle(Paint.Style.FILL);
        lettering.setColor(Color.WHITE);
        canvas.drawText(label,x,baseline,lettering);
    }

    void viewer(Canvas canvas,FilesSession session,int selected,boolean landscape,String left,String right,boolean hidden,long animationTime) throws IOException {
        motion.viewer(ui.motionTime());
        int save=canvas.save();
        canvas.drawColor(Color.BLACK);
        int w=landscape?320:240,h=landscape?240:320;
        if(landscape){canvas.translate(240,0);canvas.rotate(90);}
        session.advanceAnimation(animationTime);
        fit(canvas,session.previewBitmap,w/2,h/2,w,h,false);
        if(hidden){canvas.restoreToCount(save);return;}
        int badge=PictureMotion.sizeIcon(session.imageWidth,session.imageHeight);
        canvas.drawBitmap(ui.artwork.icon(badge),landscape?4:2,landscape?214:2,null);
        int cx=landscape?141:120,top=landscape?3:2;
        String counter=session.pictures.number(selected)+"/"+session.pictures.count();
        outlined(canvas,counter,cx,landscape?21:18,20,Paint.Align.CENTER);
        if(session.pictures.count()>1){
            canvas.drawBitmap(ui.artwork.icon(58884),landscape?82:62,top,null);
            canvas.drawBitmap(ui.artwork.icon(58885),landscape?187:165,top,null);
        }
        if(landscape){
            outlined(canvas,left,318,233,25,Paint.Align.RIGHT);
            outlined(canvas,right,318,22,25,Paint.Align.RIGHT);
        }else{
            outlined(canvas,left,4,313,25,Paint.Align.LEFT);
            outlined(canvas,right,236,313,25,Paint.Align.RIGHT);
        }
        canvas.restoreToCount(save);
    }
}
