package dev.k770.nativeui.mms;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Private local MMS record. No external URI is retained in a composed message. */
public final class MmsMessage {
    public static final int MAX_BYTES=600*1024, MAX_SLIDES=20, MAX_PARTS=64, MAX_TEXT=16000;
    private static final List<String> MEDIA_TYPES=Arrays.asList("image/jpeg","image/png","image/gif",
            "audio/amr","audio/3gpp","audio/mp4","audio/mpeg","audio/aac");
    static boolean allowedMedia(String mime){return MEDIA_TYPES.contains(mime);}
    public String id=UUID.randomUUID().toString(), recipient="", sender="", subject="", location="", transaction="", status="Draft", token="", error="";
    public long created=System.currentTimeMillis(), declaredSize;
    public int subscription=-1;
    public boolean incoming, pending, voice;
    public final List<Slide> slides=new ArrayList<>();
    public byte[] raw=new byte[0];
    public static final class Slide {
        public String text="", mime="", name="";
        // media is an image or a legacy standalone sound. Never play two tracks.
        public byte[] media=new byte[0], audio=new byte[0];
        public String audioMime="", audioName="";
        public int seconds=4, extraMillis, background, foreground;
        public boolean textTop;

        public int durationMs(){return seconds*1000+extraMillis;}
        long payloadBytes(){return (long)media.length+audio.length+text.getBytes(StandardCharsets.UTF_8).length;}

        void validate()throws IOException{
            if(seconds<1||seconds>60||extraMillis<0||extraMillis>999||durationMs()>60000)
                throw new IOException("MMS duration out of bounds");
            if((background!=0&&background>>>24!=255)||(foreground!=0&&foreground>>>24!=255))
                throw new IOException("MMS colors must be opaque");
            if(text==null||text.length()>MAX_TEXT||media==null||mime==null||mime.length()>100||name==null||name.length()>256
                    ||audio==null||audioMime==null||audioMime.length()>100||audioName==null||audioName.length()>256)
                throw new IOException("MMS slide field bounds exceeded");
            if(audio.length==0){
                if(!audioMime.isEmpty()||!audioName.isEmpty())throw new IOException("Missing MMS audio");
            }else if(!audioMime.startsWith("audio/")||!allowedMedia(audioMime)
                    ||(media.length>0&&(!mime.startsWith("image/")||!allowedMedia(mime))))
                throw new IOException("Invalid MMS audio or picture pairing");
        }

        Slide copy(){
            Slide d=new Slide();
            d.text=text;d.mime=mime;d.name=name;d.media=media.clone();
            d.audioMime=audioMime;d.audioName=audioName;d.audio=audio.clone();
            d.seconds=seconds;d.extraMillis=extraMillis;d.textTop=textTop;
            d.background=background;d.foreground=foreground;
            return d;
        }
    }
    public static boolean validId(String id){return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    public static boolean recipient(String value){return value!=null&&value.matches("\\+?[0-9]{1,20}");}
    public int payloadBytes(){long n=0;for(Slide s:slides)n+=s.payloadBytes();return (int)Math.min(Integer.MAX_VALUE,n);}
    void validateSlides()throws IOException{
        if(slides.size()>MAX_SLIDES)throw new IOException("MMS slide count exceeded");
        long total=0;
        for(Slide s:slides){
            if(s==null)throw new IOException("Missing MMS slide");
            s.validate();
            total+=s.payloadBytes();
            if(total>MAX_BYTES)throw new IOException("MMS payload bounds exceeded");
        }
    }
    public MmsMessage copy(){MmsMessage m=new MmsMessage();m.id=id;m.recipient=recipient;m.sender=sender;m.subject=subject;m.location=location;m.transaction=transaction;m.status=status;m.token=token;m.error=error;m.created=created;m.declaredSize=declaredSize;m.subscription=subscription;m.incoming=incoming;m.pending=pending;m.voice=voice;m.raw=raw.clone();for(Slide s:slides)m.slides.add(s.copy());return m;}
}
