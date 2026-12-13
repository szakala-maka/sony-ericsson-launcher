package dev.k770.nativeui.mms;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Host-only independent wire vectors + malformed inputs + durable fixture transport. */
public final class MmsNativeTest {
    private static int checks;
    private static void ok(boolean v,String name){checks++;if(!v)throw new AssertionError(name);}
    private interface Checked {void run()throws Exception;}
    private static void rejects(Checked op,String name)throws Exception{boolean rejected=false;try{op.run();}catch(IOException expected){rejected=true;}ok(rejected,name);}
    private static byte[] hex(String s){String[] parts=s.trim().split(" +");byte[] b=new byte[parts.length];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(parts[i],16);return b;}
    private static byte[] append(byte[] a,byte[] b){byte[] out=Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,out,a.length,b.length);return out;}
    private static byte[] wire(String headers,String location){return append(hex(headers),(location+"\0").getBytes(StandardCharsets.US_ASCII));}
    private static MmsMessage draft(){MmsMessage m=new MmsMessage();m.recipient="+15550000000";MmsMessage.Slide s=new MmsMessage.Slide();s.text="Hello €\nsecond line";m.slides.add(s);return m;}
    public static void main(String[] args)throws Exception{
        attachments();
        MmsPicture off=new MmsPicture(1200,900,0);
        ok(!off.resize&&off.width==1200&&off.height==900,"Off preserves source");
        ok(off.decision(0)==MmsPicture.Decision.ACCEPT&&off.decision(1)==MmsPicture.Decision.CONFIRM
                &&off.decision(2)==MmsPicture.Decision.BLOCK,"creation policy for large pictures");
        ok(MmsPicture.scaling(4)==0&&MmsPicture.creation(-1)==1,"invalid settings fall back to Off and Alert");
        ok(MmsPicture.sourceLimit(0)==MmsMessage.MAX_BYTES&&MmsPicture.sourceLimit(2)>MmsMessage.MAX_BYTES,"larger input only for scaling");
        for(int mode=1;mode<=3;mode++){
            int width=640>>(mode-1);
            MmsPicture landscape=new MmsPicture(4000,3000,mode);
            ok(landscape.resize&&landscape.width==width&&landscape.height==width*3/4,"4:3 preset "+mode);
            ok(4000/landscape.sample>=width&&3000/landscape.sample>=landscape.height,"decode retains detail");
            ok(landscape.decision(2)==MmsPicture.Decision.ACCEPT,"Limited evaluates final size");
            MmsPicture small=new MmsPicture(99,80,mode);
            ok(!small.resize&&small.width==99&&small.height==80,"no upscale or recompression");
        }
        MmsPicture portrait=new MmsPicture(900,1200,2);
        ok(portrait.width==180&&portrait.height==240,"portrait fits selected bounds");
        MmsPicture panorama=new MmsPicture(12000,1,3);
        ok(panorama.width==160&&panorama.height==1,"panorama remains nonempty");
        rejects(()->new MmsPicture(0,20,1),"invalid image");
        rejects(()->new MmsPicture(8000,6000,2),"source pixel budget");
        MmsMessage original=draft();original.slides.get(0).textTop=true;
        original.slides.get(0).media=hex("12 34");original.slides.get(0).mime="image/png";
        rejects(()->MmsPicture.attach(original,0,"image/jpeg",new byte[100],100),"combined text and image checked");
        MmsMessage replacement=MmsPicture.attach(original,0,"image/jpeg",hex("ff d8"),100);
        ok(Arrays.equals(original.slides.get(0).media,hex("12 34"))&&original.slides.get(0).mime.equals("image/png")
                &&replacement.slides.get(0).textTop&&replacement.slides.get(0).text.equals(original.slides.get(0).text)
                &&replacement.slides.get(0).mime.equals("image/jpeg"),"staged replacement preserves draft and layout");
        // Literal OMA header vectors, independent of encoder: notification, send-confirm,
        // retrieve-conf with one WSP part: text/plain (0x83), Content-Location t.txt.
        byte[] notification=wire("8c 82 98 54 31 00 8d 92 89 03 80 61 00 8e 02 04 00 88 03 81 01 01 83","http://mmsc.carrier.invalid/message/1");
        MmsPdu.Decoded n=MmsPdu.decode(notification);ok(n.type==130&&n.size==1024&&n.from.equals("a")&&n.transaction.equals("T1"),"golden notification fields");
        ok(n.location.equals("http://mmsc.carrier.invalid/message/1"),"golden notification location");
        byte[] conf=hex("8c 81 98 54 31 00 8d 92 92 80 8b 4d 31 00");ok(MmsPdu.decode(conf).response==128,"golden successful send-confirm");
        byte[] denied=conf.clone();denied[9]=(byte)0x83;ok(MmsPdu.decode(denied).response==131,"golden MMSC refusal");
        byte[] retrieve=hex("8c 84 8d 92 84 a3 01 08 05 83 8e 74 2e 74 78 74 00 48 65 6c 6c 6f");
        MmsPdu.Decoded r=MmsPdu.decode(retrieve);ok(r.parts.size()==1&&r.parts.get(0).mime.equals("text/plain")&&new String(r.parts.get(0).data,StandardCharsets.UTF_8).equals("Hello"),"independent multipart retrieve");
        MmsMessage received=new MmsMessage();MmsPdu.presentation(r,received);ok(received.slides.get(0).text.equals("Hello"),"golden reader text");
        for(int i=0;i<notification.length;i++){final byte[] cut=Arrays.copyOf(notification,i);rejects(()->MmsPdu.decode(cut),"truncated notification "+i);}
        for(int i=0;i<retrieve.length;i++){final byte[] cut=Arrays.copyOf(retrieve,i);rejects(()->MmsPdu.decode(cut),"truncated multipart "+i);}
        rejects(()->MmsPdu.decode(append(retrieve,new byte[]{1})),"trailing payload rejected");
        rejects(()->MmsPdu.decode(hex("8c 84 8d 92 84 a3 ff ff ff ff ff 7f")),"uint overflow rejected");
        rejects(()->MmsPdu.decode(hex("8c 84 8d 92 84 a3 41")),"part-count bound");
        rejects(()->MmsPdu.decode(new byte[MmsMessage.MAX_BYTES+1]),"PDU byte cap");
        MmsMessage m=draft();MmsMessage.Slide image=new MmsMessage.Slide();image.mime="image/jpeg";image.media=hex("ff d8 ff d9");image.text="Slide 2";image.textTop=true;image.seconds=5;m.slides.add(image);
        byte[] encoded=MmsPdu.send(m,"T-independent");MmsPdu.Decoded decoded=MmsPdu.decode(encoded);ok(decoded.type==128&&decoded.to.equals("+15550000000/TYPE=PLMN")&&decoded.parts.size()==4,"send required headers and parts");
        MmsMessage copy=new MmsMessage();MmsPdu.presentation(decoded,copy);ok(copy.slides.size()==2&&copy.slides.get(0).text.equals(m.slides.get(0).text)&&copy.slides.get(1).seconds==5&&copy.slides.get(1).textTop,"SMIL two-slide text/top/duration retained");
        String smil=new String(decoded.parts.get(0).data,StandardCharsets.UTF_8);ok(smil.contains("<img")&&smil.contains("BottomImage")&&smil.contains("<text"),"multipart slide references");
        MmsPdu.Decoded evil=new MmsPdu.Decoded();MmsPdu.Part p=new MmsPdu.Part();p.mime="application/smil";p.data="<!DOCTYPE smil [<!ENTITY x SYSTEM 'file:///private'>]><smil>&x;</smil>".getBytes(StandardCharsets.UTF_8);evil.parts.add(p);rejects(()->MmsPdu.presentation(evil,new MmsMessage()),"DTD and external entity refused");
        p.data="<smil><body><par><img src='http://attacker.invalid/x'/></par></body></smil>".getBytes(StandardCharsets.UTF_8);rejects(()->MmsPdu.presentation(evil,new MmsMessage()),"external SMIL source never fetched");
        for(String url:new String[]{"file:///x","content://x","http://127.0.0.1/a","http://localhost/x","http://169.254.169.254/x","http://[::1]/x","http://2130706433/","http://u:p@host/x","https://host/x#frag","http://host/x\r\nX: bad"})rejects(()->MmsLocation.check(url),"unsafe location "+url.split(":")[0]);
        ok(MmsLocation.check("http://10.2.3.4/mms?id=1").equals("http://10.2.3.4/mms?id=1"),"private carrier MMSC supported");
        Path root=Files.createTempDirectory("sony-mms-fixtures-");MmsStore store=new MmsStore(root.toFile());store.save(m);String id=m.id;MmsMessage reopened=new MmsStore(root.toFile()).load(id);ok(reopened.slides.size()==2&&!reopened.slides.get(0).textTop&&reopened.slides.get(1).textTop&&Arrays.equals(reopened.slides.get(1).media,image.media),"atomic private blobs reopen");
        Files.write(root.resolve(id+".mms.new"),new byte[]{0});ok(store.load(id).recipient.equals(m.recipient),"interrupted replacement does not replace committed record");
        rejects(()->store.load("../bad"),"path traversal refused");rejects(()->store.load("C:/bad"),"absolute path refused");
        ok(store.folder(true).size()==1&&store.folder(false).isEmpty(),"draft is isolated from inbox");
        MmsMessage temp=draft();store.saveDraft(temp,true);
        rejects(()->store.saveDraft(temp,true),"cannot overwrite existing record as fresh");
        temp.subject="Updated";store.saveDraft(temp,false);
        ok(store.load(temp.id).subject.equals("Updated"),"editable draft saved");
        store.delete(temp.id);rejects(()->store.saveDraft(temp,false),"pause cannot recreate deleted draft");
        final int[] sends={0},downloads={0};MmsOperations.Transport fixture=new MmsOperations.Transport(){public void send(MmsMessage value,byte[] payload)throws IOException{sends[0]++;ok(value.pending&&!value.token.isEmpty()&&store.load(value.id).pending,"pending persisted before send seam");ok(MmsPdu.decode(payload).type==128,"fixture gets actual encoded PDU");}public void download(MmsMessage value,String url){downloads[0]++;}};
        MmsOperations ops=new MmsOperations(store,fixture);ops.send(id);String token=store.load(id).token;ok(sends[0]==1,"one explicit dispatch");rejects(()->new MmsOperations(new MmsStore(root.toFile()),fixture).send(id),"restart does not replay pending send");
        rejects(()->store.saveDraft(reopened,false),"late draft cannot overwrite pending transport");
        ok(store.folder(false).size()==1&&store.folder(true).isEmpty(),"pending record leaves drafts");
        ok(!ops.complete(id,UUID.randomUUID().toString(),true,new byte[0],-1),"wrong callback token rejected");ok(store.load(id).pending,"wrong callback preserves pending");
        ok(ops.complete(id,token,true,new byte[0],-1),"correct callback accepted");ok(!ops.complete(id,token,true,new byte[0],-1),"duplicate callback rejected");ok(store.load(id).status.equals("Sent to MMSC"),"MMSC acceptance distinguished from delivery");rejects(()->ops.send(id),"completed send cannot replay");
        MmsMessage inbound=new MmsMessage();inbound.incoming=true;inbound.status="Download available";inbound.location=n.location;inbound.declaredSize=n.size;inbound.raw=notification;store.save(inbound);ok(downloads[0]==0,"receipt storage has zero transport calls");ops.download(inbound.id);String downloadToken=store.load(inbound.id).token;ok(downloads[0]==1,"explicit download only");ok(ops.complete(inbound.id,downloadToken,true,retrieve,-1),"retrieve callback accepted");ok(store.load(inbound.id).status.equals("Received")&&store.load(inbound.id).slides.get(0).text.equals("Hello"),"retrieved bytes become native inbox presentation");
        MmsMessage oversized=new MmsMessage();oversized.incoming=true;oversized.status="Download available";oversized.location=n.location;oversized.declaredSize=MmsMessage.MAX_BYTES+1;store.save(oversized);rejects(()->ops.download(oversized.id),"declared oversized notification cannot download");ok(downloads[0]==1,"rejection never invokes transport");
        MmsMessage unknown=draft();store.save(unknown);MmsOperations failing=new MmsOperations(store,new MmsOperations.Transport(){public void send(MmsMessage v,byte[] bytes)throws IOException{throw new IOException("fixture unknown");}public void download(MmsMessage v,String url){}});rejects(()->failing.send(unknown.id),"transport exception surfaced");ok(store.load(unknown.id).pending&&store.load(unknown.id).status.equals("Send result unknown"),"transport throw remains unknown and nonreplayable");ops.abandon(unknown.id);ok(!store.load(unknown.id).pending&&store.load(unknown.id).status.contains("unknown"),"explicit close retains unknown outcome");rejects(()->ops.send(unknown.id),"closing tracking does not arm resend");
        MmsMessage malformed=draft();store.save(malformed);ops.send(malformed.id);String badToken=store.load(malformed.id).token;ops.complete(malformed.id,badToken,true,conf,-1);ok(store.load(malformed.id).status.equals("Send result unknown")&&Arrays.equals(store.load(malformed.id).raw,conf),"transaction mismatch preserved as unknown with original bytes");
        rejects(()->MmsStore.bounded(new ByteArrayInputStream(new byte[101]),100),"stream byte bound");
        byte[] saved=Files.readAllBytes(root.resolve(id+".mms"));Files.write(root.resolve(id+".mms"),Arrays.copyOf(saved,saved.length-1));rejects(()->store.load(id),"truncated private record rejected");ok(Files.size(root.resolve(id+".mms"))==saved.length-1,"corrupt record preserved");
        System.out.println("PASS "+checks+" MMS protocol/storage/one-shot fixture checks; zero modem/network/device actions");System.out.println("Private synthetic fixture directory: "+root);
    }
    private static void attachments()throws Exception{
        MmsMessage legacy=draft();
        MmsMessage.Slide old=legacy.slides.get(0);
        old.media=hex("23 21 41 4d 52");old.mime="audio/amr";old.name="first.amr";
        old.extraMillis=500;old.background=0xffa7b601;old.foreground=0xffffffff;
        byte[] image=hex("ff d8 ff d9");
        MmsMessage pair=MmsPicture.attach(legacy,0,"image/jpeg",image,100);
        MmsMessage.Slide s=pair.slides.get(0);
        ok(MmsPicture.hasPicture(s)&&Arrays.equals(s.media,image)&&Arrays.equals(s.audio,old.media)
                &&s.audioMime.equals("audio/amr")&&s.audioName.equals("first.amr")
                &&s.name.isEmpty()&&old.audio.length==0,"image promotes legacy sound without changing source");
        ok(s.durationMs()==4500&&s.background==old.background&&s.foreground==old.foreground,"timing and colors survive attachment");
        rejects(()->MmsPicture.attach(legacy,0,"image/jpeg",image,pair.payloadBytes()-1),"sound counted against picture limit");
        rejects(()->MmsPicture.attach(pair,0,"audio/amr",new byte[8],pair.payloadBytes()),"picture counted against sound limit");
        s.name="original.jpg";
        MmsMessage changed=MmsPicture.attach(pair,0,"audio/mpeg",hex("aa bb"),100);
        MmsMessage.Slide replaced=changed.slides.get(0);
        ok(replaced.name.equals("original.jpg")&&Arrays.equals(replaced.media,image)
                &&replaced.audioName.isEmpty()&&replaced.audioMime.equals("audio/mpeg")
                &&Arrays.equals(MmsPicture.sound(replaced),hex("aa bb")),"replace only audio and its metadata");
        MmsMessage.Slide replacedPicture=MmsPicture.attach(pair,0,"image/png",hex("89 50"),100).slides.get(0);
        ok(replacedPicture.name.isEmpty()&&replacedPicture.audioName.equals("first.amr")
                &&Arrays.equals(replacedPicture.audio,old.media),"replace only picture and its metadata");
        MmsPicture.removeSound(replaced);
        ok(MmsPicture.hasPicture(replaced)&&replaced.audio.length==0&&replaced.audioName.isEmpty()
                &&replaced.audioMime.isEmpty(),"clear sound metadata independently");
        MmsPicture.removePicture(s);
        ok(s.media.length==0&&s.mime.isEmpty()&&s.name.isEmpty()&&Arrays.equals(MmsPicture.sound(s),old.media),
                "remove picture preserves sound");
        pair.validateSlides();
        MmsPicture.removeSound(old);
        ok(old.media.length==0&&old.mime.isEmpty()&&old.name.isEmpty()&&MmsPicture.sound(old).length==0,
                "clear legacy sound metadata");
        MmsPicture.duration(s,5);
        ok(s.durationMs()==5000&&s.extraMillis==0,"explicit whole seconds discard fractional remainder");
        MmsMessage audioFirst=MmsPicture.attach(draft(),0,"audio/amr",hex("aa bb"),100);
        ok(Arrays.equals(MmsPicture.sound(MmsPicture.attach(audioFirst,0,"image/jpeg",image,100).slides.get(0)),
                hex("aa bb")),"standalone sound survives adding a picture");
    }
}
