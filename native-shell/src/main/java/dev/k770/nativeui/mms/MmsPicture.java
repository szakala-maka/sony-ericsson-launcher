package dev.k770.nativeui.mms;

import java.io.IOException;

/** Import policy for the private composer. Dimensions describe the encoded pixel grid. */
final class MmsPicture {
    static final String[] SCALING={"Off","640 x 480","320 x 240","160 x 120"};
    static final String[] CREATION={"Unlimited","Alert","Limited"};
    static final String[] POSITION={"Bottom","Top"};
    enum Decision { ACCEPT, CONFIRM, BLOCK }
    final int width,height,sample;
    final boolean resize;

    static int scaling(int value){return value>=0&&value<SCALING.length?value:0;}
    static int creation(int value){return value>=0&&value<CREATION.length?value:1;}
    static int sourceLimit(int mode){return scaling(mode)==0?MmsMessage.MAX_BYTES:8*1024*1024;}

    MmsPicture(int w,int h,int mode)throws IOException{
        if(w<=0||h<=0||w>12000||h>12000||(long)w*h>40000000)
            throw new IOException("Image dimensions exceed safety limit");
        int choice=scaling(mode);
        int limit=choice==0?0:640>>(choice-1);
        double ratio=limit==0?1:Math.min(1,Math.min((double)limit/w,limit*0.75/h));
        width=Math.max(1,(int)Math.round(w*ratio));
        height=Math.max(1,(int)Math.round(h*ratio));
        resize=width<w||height<h;
        // Keep enough source pixels for a single filtered reduction.
        int n=1;
        while(w/(2*n)>=width&&h/(2*n)>=height)n*=2;
        sample=n;
    }

    Decision decision(int mode){
        if(width<=640&&height<=480)return Decision.ACCEPT;
        switch(creation(mode)){
            case 0:return Decision.ACCEPT;
            case 2:return Decision.BLOCK;
            default:return Decision.CONFIRM;
        }
    }

    static boolean hasPicture(MmsMessage.Slide slide){
        return slide.media.length>0&&slide.mime.startsWith("image/");
    }

    static byte[] sound(MmsMessage.Slide slide){
        return slide.mime.startsWith("audio/")?slide.media:slide.audio;
    }

    private static void clearMedia(MmsMessage.Slide slide){
        slide.media=new byte[0];slide.mime="";slide.name="";
    }

    static void removePicture(MmsMessage.Slide slide){
        if(hasPicture(slide))clearMedia(slide);
    }

    static void removeSound(MmsMessage.Slide slide){
        if(slide.mime.startsWith("audio/"))clearMedia(slide);
        slide.audio=new byte[0];slide.audioMime="";slide.audioName="";
    }

    static void duration(MmsMessage.Slide slide,int seconds){
        if(seconds<1||seconds>60)throw new IllegalArgumentException();
        slide.seconds=seconds;slide.extraMillis=0;
    }

    static MmsMessage attach(MmsMessage original,int index,String mime,byte[] data,int maximum)throws IOException{
        if(!MmsMessage.allowedMedia(mime)||data==null||data.length==0)
            throw new IOException("Attachment type or length not supported");
        MmsMessage next=original.copy();
        MmsMessage.Slide slide=next.slides.get(index);
        if(mime.startsWith("audio/")){
            removeSound(slide);
            slide.audio=data;slide.audioMime=mime;
        }else{
            // Version 1 records stored a standalone sound in the primary media slot.
            if(slide.mime.startsWith("audio/")){
                slide.audio=slide.media;slide.audioMime=slide.mime;slide.audioName=slide.name;
            }
            slide.media=data;slide.mime=mime;slide.name="";
        }
        if(next.payloadBytes()>Math.min(maximum,MmsMessage.MAX_BYTES))
            throw new IOException("Attachment exceeds selected message-size limit");
        return next;
    }
}
