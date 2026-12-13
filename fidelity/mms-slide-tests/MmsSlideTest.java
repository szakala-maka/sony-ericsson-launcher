package dev.k770.nativeui.mms;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.Arrays;
import java.util.function.Consumer;
import static java.nio.charset.StandardCharsets.*;

/** Pure host tests. No transport, UI, Android APIs or external references. */
public final class MmsSlideTest {
    private static int checks;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    private interface Checked {void run()throws IOException;}
    private static void rejects(Checked op,String label){
        try{op.run();throw new AssertionError("Accepted "+label);}
        catch(IOException expected){checks++;}
    }
    private static MmsPdu.Part part(MmsPdu.Decoded d,String name,String mime,byte[] data){
        MmsPdu.Part p=new MmsPdu.Part();
        p.name=name;p.mime=mime;p.data=data;
        d.parts.add(p);
        return p;
    }
    private static MmsMessage present(MmsPdu.Decoded d)throws IOException{
        MmsMessage m=new MmsMessage();
        MmsPdu.presentation(d,m);
        return m;
    }

    private static void stock(Path folder,int bg,int fg,int lastMs,MmsStore store)throws IOException{
        MmsPdu.Decoded d=new MmsPdu.Decoded();
        part(d,"mms.smil","application/smil",Files.readAllBytes(folder.resolve("mms.smil")));
        for(String name:new String[]{"Slide1.jpg","Slide2.jpg","Slide1.amr","Slide1.txt","Slide2.txt"}){
            byte[] data=Files.readAllBytes(folder.resolve(name));
            // The local templates use BOM-marked UTF-16. Wire text parts use UTF-8.
            if(name.endsWith(".txt"))part(d,name,"text/plain",new String(data,UTF_16).getBytes(UTF_8));
            else part(d,name,name.endsWith(".jpg")?"image/jpeg":"audio/amr",data);
        }
        MmsMessage m=present(d);
        m.recipient="+15550000000";
        check(m.slides.size()==2,"stock slide count");
        MmsMessage.Slide a=m.slides.get(0),b=m.slides.get(1);
        check(a.durationMs()==4000&&b.durationMs()==lastMs&&b.extraMillis==lastMs%1000,"stock times");
        check(a.background==bg&&b.background==bg&&a.foreground==fg&&b.foreground==fg,"stock color values");
        check(a.mime.equals("image/jpeg")&&a.audioMime.equals("audio/amr")&&a.audioName.equals("Slide1.amr")
                &&a.audio.length==12806&&b.audio.length==0,"stock simultaneous picture and sound");
        check(m.payloadBytes()==d.parts.stream().skip(1).mapToInt(p->p.data.length).sum(),"all media and captions counted");
        store.saveDraft(m,true);
        MmsMessage copy=m.copy();
        copy.slides.get(0).audio[0]^=1;copy.slides.get(0).media[0]^=1;
        check(copy.slides.get(0).audio[0]!=a.audio[0]&&copy.slides.get(0).media[0]!=a.media[0]
                &&copy.slides.get(1).durationMs()==lastMs&&copy.slides.get(0).foreground==fg
                &&copy.slides.get(0).background==bg&&copy.slides.get(0).audioName.equals(a.audioName),"deep copy");
        MmsMessage reopened=new MmsStore(store.directory).load(m.id);
        check(reopened.slides.get(0).audioName.equals(a.audioName)&&reopened.slides.get(0).name.equals(a.name),"stored local names");
        MmsPdu.Decoded req=MmsPdu.decode(MmsPdu.send(reopened,"local"));
        check(req.type==MmsPdu.SEND_REQ&&req.parts.size()==6&&!reopened.pending,"encode only");
        String xml=new String(req.parts.get(0).data,UTF_8);
        check(xml.contains("background-color=\""+String.format("#%06x",bg&0xffffff)+"\"")
                &&xml.contains("name=\"foreground-color\" value=\""+String.format("#%06x",fg&0xffffff)+"\"")
                &&xml.contains("dur=\""+lastMs+"ms\""),"SMIL template style and duration");
        check(xml.contains("<img src=\"media0.jpg\"")&&xml.contains("<audio src=\"audio0.amr\"/>")
                &&xml.contains("<text src=\"text0.txt\"")&&xml.contains("<img src=\"media1.jpg\""),"SMIL local references");
        MmsMessage decoded=present(req);
        for(int i=0;i<2;i++){
            MmsMessage.Slide x=m.slides.get(i),y=decoded.slides.get(i);
            check(x.durationMs()==y.durationMs()&&x.foreground==y.foreground&&x.background==y.background
                    &&x.text.equals(y.text)&&x.mime.equals(y.mime)&&x.audioMime.equals(y.audioMime)
                    &&Arrays.equals(x.media,y.media)&&Arrays.equals(x.audio,y.audio),"store and wire round trip "+i);
        }
    }

    private static void legacy(MmsStore store)throws IOException{
        String id="00000000-0000-0000-0000-000000000001";
        Path file=store.directory.toPath().resolve(id+".mms");
        try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(file))){
            out.writeInt(0x4d4d5301);
            for(String value:new String[]{"123","","Legacy","","","Draft","",""})out.writeUTF(value);
            out.writeLong(123);out.writeLong(0);out.writeInt(-1);
            out.writeBoolean(false);out.writeBoolean(false);out.writeBoolean(true);
            out.writeInt(0);out.writeInt(2);
            for(String mime:new String[]{"audio/amr","image/png"}){
                out.writeUTF("Old");out.writeUTF(mime);out.writeUTF("local");
                out.writeInt(5);out.writeBoolean(true);out.writeInt(1);out.writeByte(42);
            }
        }
        byte[] before=Files.readAllBytes(file);
        MmsMessage old=store.load(id);
        MmsMessage.Slide voice=old.slides.get(0);
        check(old.voice&&old.slides.size()==2&&voice.mime.equals("audio/amr")&&voice.media[0]==42
                &&voice.audio.length==0&&voice.audioMime.isEmpty()&&voice.audioName.isEmpty()
                &&voice.extraMillis==0&&voice.background==0&&voice.foreground==0,"legacy defaults");
        check(Arrays.equals(before,Files.readAllBytes(file)),"read does not migrate");
        store.saveDraft(old,false);
        MmsMessage sent=present(MmsPdu.decode(MmsPdu.send(store.load(id),"legacy")));
        check(sent.slides.get(0).media[0]==42&&sent.slides.get(0).mime.equals("audio/amr")
                &&sent.slides.get(1).textTop&&sent.slides.get(1).durationMs()==5000,"legacy resave and encoding");
    }

    private static MmsMessage draft(){
        MmsMessage m=new MmsMessage();m.recipient="123";
        MmsMessage.Slide s=new MmsMessage.Slide();m.slides.add(s);
        s.text="\u20ac";s.media=new byte[]{1};s.mime="image/jpeg";
        s.audio=new byte[]{2,3};s.audioMime="audio/amr";s.audioName="a.amr";
        s.background=0xff000001;s.foreground=0xff000000;s.seconds=59;s.extraMillis=999;
        return m;
    }
    private static void invalid(MmsStore store,Consumer<MmsMessage.Slide> change,String label){
        MmsMessage m=draft();change.accept(m.slides.get(0));
        rejects(()->store.save(m),label+" in store");
        rejects(()->MmsPdu.send(m,"invalid"),label+" in request");
    }
    private static void bounds(MmsStore store)throws IOException{
        invalid(store,s->s.extraMillis=-1,"negative milliseconds");
        invalid(store,s->s.extraMillis=1000,"noncanonical milliseconds");
        invalid(store,s->s.seconds=60,"over 60 seconds");
        invalid(store,s->s.seconds=0,"under one second");
        invalid(store,s->s.seconds=Integer.MAX_VALUE,"overflow");
        invalid(store,s->s.background=0x01000000,"transparent background");
        invalid(store,s->s.foreground=0x00ffffff,"non-opaque foreground");
        invalid(store,s->s.audioMime="image/jpeg","picture in sound slot");
        invalid(store,s->s.audioMime="audio/unknown","unrecognized audio");
        invalid(store,s->s.mime="audio/amr","second audio track");
        invalid(store,s->s.audioName=new String(new char[257]),"long audio name");
        invalid(store,s->s.audio=null,"null audio");
        invalid(store,s->s.audio=new byte[0],"dangling audio metadata");
        invalid(store,s->s.audio=new byte[MmsMessage.MAX_BYTES-3],"combined payload");
        MmsMessage m=draft();
        check(m.payloadBytes()==6,"UTF-8 length with both media");
        rejects(()->MmsPicture.attach(m,0,"image/jpeg",new byte[2],6),"picture replacement retains sound budget");
        MmsMessage.Slide s=m.slides.get(0);
        s.audio=new byte[MmsMessage.MAX_BYTES-4];
        store.save(m);
        check(store.load(m.id).payloadBytes()==MmsMessage.MAX_BYTES,"exact byte cap");
        rejects(()->MmsPdu.send(m,"bytes"),"encoded request overhead");
        s.audio=new byte[]{1,2};
        s.media=new byte[0];s.mime="";
        store.save(m);
        check(present(MmsPdu.decode(MmsPdu.send(store.load(m.id),"sound"))).slides.get(0).mime.equals("audio/amr"),
                "sound remains after picture removal");
        MmsMessage many=draft();
        while(many.slides.size()<MmsMessage.MAX_SLIDES)many.slides.add(draft().slides.get(0));
        many.slides.get(1).background=0xff010203;
        many.slides.get(2).seconds=60;many.slides.get(2).extraMillis=0;
        MmsPdu.Decoded req=MmsPdu.decode(MmsPdu.send(many,"many"));
        MmsMessage result=present(req);
        check(req.parts.size()==61&&result.slides.get(0).durationMs()==59999&&result.slides.get(2).durationMs()==60000
                &&result.slides.get(1).background==0xff010203&&result.slides.get(2).background==0xff000001,"20 slides and mixed colors");
        many.slides.add(s);
        rejects(()->store.save(many),"too many slides");
        rejects(()->MmsPdu.send(many,"many"),"too many encoded slides");
    }

    private static void corrupt(MmsStore store)throws IOException{
        MmsMessage m=draft();store.save(m);
        Path file=store.directory.toPath().resolve(m.id+".mms");
        byte[] record=Files.readAllBytes(file);
        int audioLength=record.length-2-4;
        int extension=audioLength-(2+5)-(2+9)-12; // Modified UTF names a.amr and audio/amr.
        for(byte[] bad:new byte[][]{
                Arrays.copyOf(record,record.length-1),Arrays.copyOf(record,record.length+1),
                ByteBuffer.wrap(record.clone()).putInt(0,0x4d4d5303).array(),
                ByteBuffer.wrap(record.clone()).putInt(extension,1000).array(),
                ByteBuffer.wrap(record.clone()).putInt(extension+4,0x10000000).array(),
                ByteBuffer.wrap(record.clone()).putInt(audioLength,-1).array(),
                ByteBuffer.wrap(record.clone()).putInt(audioLength,Integer.MAX_VALUE).array()}){
            Files.write(file,bad);
            rejects(()->store.load(m.id),"damaged private record");
            check(Arrays.equals(bad,Files.readAllBytes(file)),"bad record preserved");
        }
    }

    private static void smil()throws IOException{
        MmsPdu.Decoded d=new MmsPdu.Decoded();
        MmsPdu.Part xml=part(d,"smil","application/smil",new byte[0]);
        part(d,"i","image/jpeg",new byte[]{1});
        MmsPdu.Part audio=part(d,"a","audio/amr",new byte[]{2});
        String sound="<audio src='a'/>",image="<img src='i'/>";
        xml.data=("<smil><par dur='4.501s'>"+sound+image+"</par></smil>").getBytes(UTF_8);
        MmsMessage.Slide s=present(d).slides.get(0);
        check(s.durationMs()==4501&&s.media[0]==1&&s.audio[0]==2,"audio first and fractional seconds");
        MmsMessage incoming=new MmsMessage();incoming.raw=new byte[]{9};
        for(String body:new String[]{
                "<par dur='999ms'/>","<par dur='60001ms'/>","<par dur='NaNs'/>","<par dur='4ss'/>",
                "<par background-color='#01234567'/>","<par><audio src='https://invalid/'/></par>",
                "<par><audio src='i'/></par>","<par>"+image+image+"</par>","<par>"+image+sound+sound+"</par>"}){
            xml.data=("<smil>"+body+"</smil>").getBytes(UTF_8);
            rejects(()->MmsPdu.presentation(d,incoming),"bad SMIL "+body);
            check(incoming.slides.isEmpty()&&incoming.raw[0]==9,"no partial slides, raw preserved");
        }
        audio.data=new byte[MmsMessage.MAX_BYTES/2];
        String par="<par>"+image+sound+"</par>";
        xml.data=("<smil>"+par+par+"</smil>").getBytes(UTF_8);
        rejects(()->MmsPdu.presentation(d,incoming),"repeated media exceeds storage budget");
    }

    public static void main(String[] args)throws IOException{
        Path templates=Paths.get(args[0]);
        MmsStore store=new MmsStore(Files.createTempDirectory("slides").toFile());
        stock(templates.resolve("Good morning"),0xffa7b601,0xffffffff,4500,store);
        stock(templates.resolve("Good night"),0xff000000,0xfff18d52,4000,store);
        legacy(store);bounds(store);corrupt(store);smil();
        System.out.println("PASS "+checks+" MMS slide checks, no dispatch");
    }
}
