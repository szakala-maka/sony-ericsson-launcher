package dev.k770.nativeui.mms;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.media.MediaDataSource;
import android.media.MediaPlayer;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** SMIL presentation surface. An audio decoder belongs only to its current slide. */
final class MmsPreview {
    private final SonyUi ui;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final boolean mute;
    private MediaPlayer player;

    MmsPreview(SonyUi ui,boolean mute){
        this.ui=ui;
        this.mute=mute;
    }

    void draw(Canvas c,MmsMessage.Slide slide,Bitmap picture,String left,String right)throws IOException{
        int save=c.save();
        c.clipRect(0,28,240,290);
        c.drawColor(slide.background==0?Color.WHITE:slide.background);
        int ink=slide.foreground==0?Color.BLACK:slide.foreground;
        List<String> lines=slide.text.isEmpty()?Collections.emptyList():
                ui.wrap(slide.text.replace("\r\n","\n").replace('\r','\n').replace('\u2029','\n'),22,232);
        int rows=Math.min(lines.size(),picture==null?10:4);
        int caption=(262-rows*25)/2;
        if(picture!=null){
            // The stock 160 x 160 canvas reserves its first 120 rows for the image.
            int height=rows==0?262:Math.min(180,254-rows*25);
            int top=28+(262-height-rows*25-(rows==0?0:8))/2;
            caption=slide.textTop?top:top+height+8;
            if(slide.textTop&&rows!=0)top+=rows*25+8;
            float scale=Math.min(240f/picture.getWidth(),(float)height/picture.getHeight());
            int w=Math.max(1,Math.round(picture.getWidth()*scale));
            int h=Math.max(1,Math.round(picture.getHeight()*scale));
            int x=(240-w)/2,y=top+(height-h)/2;
            c.drawBitmap(picture,null,new Rect(x,y,x+w,y+h),paint);
        }else{
            caption+=28;
            if(rows==0&&MmsPicture.sound(slide).length>0)c.drawBitmap(ui.artwork.icon(62153),104,143,paint);
        }
        for(int i=0;i<rows;i++)ui.centered(c,lines.get(i),caption+20+25*i,22,ink);
        c.restoreToCount(save);
        ui.softkeys(c,left,right);
    }

    void stop(){
        MediaPlayer old=player;
        player=null;
        if(old!=null)old.release();
    }

    void play(byte[] data,Runnable failed){play(data,failed,()->{});}
    void play(byte[] data,Runnable failed,Runnable completed){
        stop();
        if(mute||data.length==0)return;
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(new MediaDataSource(){
                @Override public int readAt(long position,byte[] buffer,int offset,int size){
                    if(position<0||position>=data.length)return -1;
                    int n=Math.min(size,data.length-(int)position);
                    System.arraycopy(data,(int)position,buffer,offset,n);
                    return n;
                }
                @Override public long getSize(){return data.length;}
                @Override public void close(){}
            });
            player.setOnPreparedListener(p->{
                if(player!=p)return;
                try{p.start();}catch(RuntimeException unavailable){failed.run();}
            });
            player.setOnCompletionListener(p->{if(player==p){stop();completed.run();}});
            player.setOnErrorListener((p,what,extra)->{if(player==p)failed.run();return true;});
            player.prepareAsync();
        }catch(RuntimeException unavailable){failed.run();}
    }
}
