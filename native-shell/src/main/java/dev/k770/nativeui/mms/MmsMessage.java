package dev.k770.nativeui.mms;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Private local MMS record. No external URI is retained in a composed message. */
public final class MmsMessage {
    public static final int MAX_BYTES=600*1024, MAX_SLIDES=20, MAX_PARTS=64, MAX_TEXT=16000;
    public String id=UUID.randomUUID().toString(), recipient="", sender="", subject="", location="", transaction="", status="Draft", token="", error="";
    public long created=System.currentTimeMillis(), declaredSize;
    public int subscription=-1;
    public boolean incoming, pending, voice;
    public final List<Slide> slides=new ArrayList<>();
    public byte[] raw=new byte[0];
    public static final class Slide {
        public String text="", mime="", name="";
        public byte[] media=new byte[0];
        public int seconds=4;
        public boolean textTop;
    }
    public static boolean validId(String id){return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    public static boolean recipient(String value){return value!=null&&value.matches("\\+?[0-9]{1,20}");}
    public int payloadBytes(){long n=0;for(Slide s:slides)n+=s.media.length+s.text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;return (int)Math.min(Integer.MAX_VALUE,n);}
    public MmsMessage copy(){MmsMessage m=new MmsMessage();m.id=id;m.recipient=recipient;m.sender=sender;m.subject=subject;m.location=location;m.transaction=transaction;m.status=status;m.token=token;m.error=error;m.created=created;m.declaredSize=declaredSize;m.subscription=subscription;m.incoming=incoming;m.pending=pending;m.voice=voice;m.raw=raw.clone();for(Slide s:slides){Slide d=new Slide();d.text=s.text;d.mime=s.mime;d.name=s.name;d.media=s.media.clone();d.seconds=s.seconds;d.textTop=s.textTop;m.slides.add(d);}return m;}
}
