package dev.k770.nativeui.files;

import android.graphics.*;
import java.io.IOException;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Geometry from files-deep-a steps 31, 37 and 100 on the 240 x 320 LCD. */
final class PictureCanvas {
    private final Paint paint=new Paint();
    private final SonyUi ui;
    PictureCanvas(SonyUi ui){this.ui=ui;}

    void grid(Canvas canvas,FilesSession session,int selected,String heading,String left,String right) throws IOException {
        int first=PictureBrowser.page(selected);
        Bitmap[] page=session.thumbnails(first);
        Info current=session.entries.get(selected);
        paint.setColor(0xffcdcbd6);
        canvas.drawRect(0,28,234,96,paint);
        canvas.drawBitmap(ui.artwork.icon(60012),3,35,null);
        if(!current.directory)canvas.drawBitmap(ui.artwork.icon(59952),3,62,null);
        int save=canvas.save();
        canvas.clipRect(0,28,233,96);
        ui.text(canvas,heading,33,58,22,Color.BLACK);
        ui.text(canvas,PictureBrowser.isPicture(current)?PictureBrowser.caption(current.name):current.name,
                current.directory?3:31,83,18,Color.BLACK);
        canvas.restoreToCount(save);
        paint.setColor(Color.BLACK);
        canvas.drawRect(0,96,240,290,paint);
        for(int i=0;i<page.length&&first+i<session.entries.size();i++){
            Info item=session.entries.get(first+i);
            int x=41+75*(i%3),y=137+56*(i/3);
            if(item.directory)canvas.drawBitmap(ui.artwork.icon(59975),x-21,y-16,null);
            else if(page[i]!=null)fit(canvas,page[i],x,y,72,54,true);
            else{
                save=canvas.save();canvas.clipRect(x-34,y-26,x+34,y+26);
                ui.text(canvas,item.name,x-32,y+6,16,Color.LTGRAY);
                canvas.restoreToCount(save);
            }
            if(first+i==selected){
                paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);
                canvas.drawRect(x-37.5f,y-28.5f,x+37.5f,y+28.5f,paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        ui.softkeys(canvas,left,right);
    }

    private void fit(Canvas canvas,Bitmap bitmap,int x,int y,int width,int height,boolean enlarge){
        float scale=Math.min((float)width/bitmap.getWidth(),(float)height/bitmap.getHeight());
        if(!enlarge)scale=Math.min(1f,scale);
        int w=Math.max(1,Math.round(bitmap.getWidth()*scale)),h=Math.max(1,Math.round(bitmap.getHeight()*scale));
        canvas.drawBitmap(bitmap,null,new Rect(x-w/2,y-h/2,x-w/2+w,y-h/2+h),null);
    }

    void viewer(Canvas canvas,FilesSession session,int selected,boolean landscape,String left,String right){
        int save=canvas.save();
        canvas.drawColor(Color.BLACK);
        int w=landscape?320:240,h=landscape?240:320;
        if(landscape){canvas.translate(240,0);canvas.rotate(90);}
        session.advanceAnimation(android.os.SystemClock.uptimeMillis());
        fit(canvas,session.previewBitmap,w/2,h/2,w,h,false);
        // Keep the controls legible on white photographs and animated frames.
        paint.setColor(0x90000000);
        canvas.drawRect(0,h-30,w,h,paint);
        canvas.drawRect(w/2-65,0,w/2+65,23,paint);
        String counter=session.pictures.number(selected)+"/"+session.pictures.count();
        int offset=canvas.save();canvas.translate(w/2-120,0);
        ui.centered(canvas,counter,18,20,Color.WHITE);
        if(session.pictures.count()>1){
            for(int direction:new int[]{-1,1}){
                int x=120+direction*52;
                paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(x-5.5f,3.5f,x+5.5f,20.5f,2,2,paint);
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xff68ccef);
                Path arrow=new Path();arrow.moveTo(x+direction*3,12);
                arrow.lineTo(x-direction*2,7);arrow.lineTo(x-direction*2,17);arrow.close();
                canvas.drawPath(arrow,paint);
            }
        }
        canvas.restoreToCount(offset);
        ui.text(canvas,left,4,h-7,25,Color.WHITE);
        ui.text(canvas,right,w-60,h-7,25,Color.WHITE);
        canvas.restoreToCount(save);
    }
}
