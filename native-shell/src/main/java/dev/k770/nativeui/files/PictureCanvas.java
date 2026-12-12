package dev.k770.nativeui.files;

import android.graphics.*;
import java.io.IOException;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Geometry from files-deep-a steps 31, 37 and 100 on the 240 x 320 LCD. */
final class PictureCanvas {
    private final Paint paint=new Paint();
    private final Paint lettering=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PictureMotion motion=new PictureMotion();
    private final SonyUi ui;
    PictureCanvas(SonyUi ui){
        this.ui=ui;
        lettering.setTypeface(ui.artwork.regular);
        lettering.setFontFeatureSettings("kern=0,liga=0");
        lettering.setStrokeWidth(2);
        lettering.setStrokeJoin(Paint.Join.ROUND);
    }

    void grid(Canvas canvas,FilesSession session,int selected,String heading,String left,String right) throws IOException {
        int first=PictureBrowser.page(selected);
        Bitmap[] page=session.thumbnails(first);
        long now=ui.motionTime();
        Info current=session.entries.get(motion.grid(session.pictures,first,selected,now));
        paint.setColor(0xffcdcbd6);
        canvas.drawRect(5,28,234,96,paint);
        canvas.drawBitmap(ui.artwork.icon(60012),3,35,null);
        if(!current.directory)canvas.drawBitmap(ui.artwork.icon(60014),2,62,null);
        int save=canvas.save();
        canvas.clipRect(0,28,233,96);
        ui.text(canvas,heading,33,58,22,0xff440044);
        ui.text(canvas,PictureBrowser.isPicture(current)?PictureBrowser.caption(current.name):current.name,
                current.directory?3:31,current.directory?77:83,18,0xff440044);
        canvas.restoreToCount(save);
        paint.setColor(Color.BLACK);
        canvas.drawRect(0,96,240,290,paint);
        int rank=0;
        for(int i=0;i<page.length&&first+i<session.entries.size();i++){
            Info item=session.entries.get(first+i);
            int x=41+75*(i%3),y=137+57*(i/3);
            if(item.directory)canvas.drawBitmap(ui.artwork.icon(59975),x-21,y-16,null);
            else if(PictureBrowser.isPicture(item)){
                boolean ready=motion.visible(first+i,rank++,now);
                Bitmap image=ready?page[i]:null;
                if(first+i==selected&&ready&&now>=0){
                    Bitmap frame=session.animatedThumbnail(selected,ui.animationTime());
                    if(frame!=null)image=frame;
                }
                if(image!=null)fit(canvas,image,x,y,72,54,true);
                else border(canvas,x-36,y-27,72,54,0xff525552);
            }
            else{
                save=canvas.save();canvas.clipRect(x-34,y-26,x+34,y+26);
                ui.text(canvas,item.name,x-32,y+6,16,Color.LTGRAY);
                canvas.restoreToCount(save);
            }
            if(first+i==selected){
                border(canvas,x-38,y-29,75,57,Color.WHITE);
                paint.setColor(0xff9c999c);
                canvas.drawRect(x+37,y-29,x+38,y+29,paint);
                canvas.drawRect(x-38,y+28,x+37,y+29,paint);
            }
        }
        ui.softkeys(canvas,left,right);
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
