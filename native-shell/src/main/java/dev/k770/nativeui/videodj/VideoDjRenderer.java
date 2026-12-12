package dev.k770.nativeui.videodj;

import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import java.io.*;
import java.util.*;

/** Worker-confined silent visual compositor. A single video decoder is kept open at a time. */
public final class VideoDjRenderer implements AutoCloseable {
    private final VideoDjStore store;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap canvasBitmap=Bitmap.createBitmap(VideoDjTimeline.WIDTH,VideoDjTimeline.HEIGHT,Bitmap.Config.ARGB_8888);
    private final Canvas canvas=new Canvas(canvasBitmap);
    private String imageToken="",videoToken="";
    private Bitmap image;
    private MediaMetadataRetriever video;
    public VideoDjRenderer(VideoDjStore store,Typeface font){this.store=store;paint.setTypeface(font);}
    public Bitmap frame(VideoDjTimeline timeline,int frame)throws IOException{
        int index=timeline.clipAt(frame);VideoDjTimeline.Clip clip=timeline.clips().get(index);long local=VideoDjTimeline.timestampUs(frame-timeline.firstFrame(index));canvas.drawColor(clip.colour);
        if(clip.kind==VideoDjTimeline.Kind.PICTURE)picture(clip.source);
        else if(clip.kind==VideoDjTimeline.Kind.VIDEO)video(clip.source,local);
        else{
            if(clip.background==VideoDjTimeline.Background.PICTURE)picture(clip.backgroundPicture);
            else if(clip.background==VideoDjTimeline.Background.PREVIOUS_VIDEO||clip.background==VideoDjTimeline.Background.NEXT_VIDEO){
                int neighbor=index+(clip.background==VideoDjTimeline.Background.PREVIOUS_VIDEO?-1:1);
                if(neighbor>=0&&neighbor<timeline.size()&&timeline.clips().get(neighbor).kind==VideoDjTimeline.Kind.VIDEO){VideoDjTimeline.Clip other=timeline.clips().get(neighbor);video(other.source,clip.background==VideoDjTimeline.Background.PREVIOUS_VIDEO?Math.max(0,VideoDjTimeline.timestampUs(other.frames-1)):0);}
            }
            text(clip.text,clip.foreground);
        }
        return canvasBitmap;
    }
    private void draw(Bitmap value){int[] fit=VideoDjTimeline.fit(value.getWidth(),value.getHeight(),176,144);canvas.drawBitmap(value,null,new Rect(fit[0],fit[1],fit[2],fit[3]),paint);}
    private void picture(String token)throws IOException{
        if(!token.equals(imageToken)){
            if(image!=null){image.recycle();image=null;}imageToken="";File source=store.source(token);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(source.getAbsolutePath(),bounds);
            if(bounds.outWidth<1||bounds.outHeight<1)throw new IOException("Picture cannot be decoded");bounds.inSampleSize=1;while(bounds.outWidth/bounds.inSampleSize>512||bounds.outHeight/bounds.inSampleSize>512)bounds.inSampleSize*=2;
            bounds.inJustDecodeBounds=false;image=BitmapFactory.decodeFile(source.getAbsolutePath(),bounds);if(image==null)throw new IOException("Picture cannot be decoded");imageToken=token;
        }draw(image);
    }
    private void video(String token,long microseconds)throws IOException{
        try{
            if(!token.equals(videoToken)){if(video!=null)video.release();video=null;videoToken="";video=new MediaMetadataRetriever();video.setDataSource(store.source(token).getAbsolutePath());videoToken=token;}
            Bitmap value=Build.VERSION.SDK_INT>=27?video.getScaledFrameAtTime(microseconds,MediaMetadataRetriever.OPTION_CLOSEST,176,144):video.getFrameAtTime(microseconds,MediaMetadataRetriever.OPTION_CLOSEST);
            if(value==null)throw new IOException("Video frame cannot be decoded");try{draw(value);}finally{value.recycle();}
        }catch(RuntimeException ex){throw new IOException("Video frame cannot be decoded",ex);}
    }
    private void text(String text,int colour){
        paint.setColor(colour);paint.setTextSize(17);paint.setTextAlign(Paint.Align.CENTER);List<String> lines=new ArrayList<>();
        for(String paragraph:text.split("\n",-1)){if(paragraph.isEmpty())lines.add("");while(!paragraph.isEmpty()&&lines.size()<7){int count=paint.breakText(paragraph,true,164,null);if(count<1)count=Character.charCount(paragraph.codePointAt(0));if(count<paragraph.length()&&Character.isHighSurrogate(paragraph.charAt(count-1)))count--;lines.add(paragraph.substring(0,count));paragraph=paragraph.substring(count);}}
        float baseline=72-(lines.size()-1)*10-(paint.ascent()+paint.descent())/2;for(String line:lines){canvas.drawText(line,88,baseline,paint);baseline+=20;}
        paint.setTextAlign(Paint.Align.LEFT);
    }
    @Override public void close(){if(image!=null)image.recycle();image=null;if(video!=null)try{video.release();}catch(Exception ignored){}video=null;canvasBitmap.recycle();}
}
