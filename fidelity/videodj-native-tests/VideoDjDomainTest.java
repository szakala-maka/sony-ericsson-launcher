package dev.k770.nativeui.videodj;

import dev.k770.nativeui.OriginalIcon;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

public final class VideoDjDomainTest {
    private static int checks;
    private interface Checked {void run()throws Exception;}
    private static void check(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    private static void reject(Checked action,String label)throws Exception{boolean rejected=false;try{action.run();}catch(IOException|IllegalArgumentException|IndexOutOfBoundsException expected){rejected=true;}check(rejected,label);}
    private static String token(char c,String extension){char[] value=new char[32];Arrays.fill(value,c);return new String(value)+extension;}
    private static void checksum(byte[] bytes){CRC32 c=new CRC32();c.update(bytes,0,bytes.length-4);int value=(int)c.getValue();for(int i=0;i<4;i++)bytes[bytes.length-4+i]=(byte)(value>>>(24-i*8));}
    public static void main(String[] args)throws Exception{
        VideoDjTimeline.Clip text=VideoDjTimeline.Clip.text("0");
        VideoDjTimeline.Clip picture=VideoDjTimeline.Clip.picture(token('a',".pic"));
        VideoDjTimeline.Clip video=VideoDjTimeline.Clip.video(token('b',".vid"),5123456);
        VideoDjTimeline empty=new VideoDjTimeline();check(empty.size()==0&&empty.durationUs()==0,"empty timeline");
        VideoDjTimeline first=empty.insert(0,Arrays.asList(text,picture));check(first.frames()==120&&first.durationUs()==8000000,"original four second defaults");
        VideoDjTimeline copied=first.insert(1,Collections.singletonList(text));
        VideoDjTimeline distinct=copied.replace(1,copied.clips().get(1).withText("00").duration(5));
        check(distinct.frames()==195&&distinct.clips().get(0).text.equals("0")&&distinct.clips().get(1).text.equals("00"),"copy independent text and duration");
        check(text.frames==60&&first.size()==2,"immutable original retained");
        VideoDjTimeline moved=distinct.move(1,0);check(moved.clips().get(0).text.equals("00")&&moved.clips().get(1).text.equals("0"),"distinguishable move before");
        VideoDjTimeline deleted=moved.delete(1);check(deleted.size()==2&&deleted.clips().get(0).text.equals("00"),"delete preserves neighbor");
        check(Arrays.equals(VideoDjProjectCodec.encode(distinct),VideoDjProjectCodec.encode(distinct.move(1,1))),"move adjacent gap no-op");
        VideoDjTimeline movedEnd=distinct.move(0,3);check(movedEnd.clips().get(2).text.equals("0"),"move to final gap");
        VideoDjTimeline inserted=first.insert(0,Arrays.asList(picture,video));check(inserted.size()==4&&inserted.clips().get(0)==picture&&inserted.clips().get(1)==video,"several items insert before selected clip in picker order");
        VideoDjTimeline colour=deleted.replace(0,deleted.clips().get(0).colours(0xff00ff00,0xffff8000,VideoDjTimeline.Background.PICTURE,token('c',".pic")));
        byte[] encoded=VideoDjProjectCodec.encode(colour);
        VideoDjTimeline cold=VideoDjProjectCodec.decode(encoded);
        check(Arrays.equals(encoded,VideoDjProjectCodec.encode(cold)),"cold native recovery byte-stable roundtrip");
        check(cold.clips().get(0).foreground==0xff00ff00&&cold.clips().get(0).background==VideoDjTimeline.Background.PICTURE,"colours and picture reference retained");
        Path fresh=Files.createTempFile("sony-videodj-cold-",".vdjn");try{Files.write(fresh,encoded);VideoDjTimeline disk=VideoDjProjectCodec.decode(Files.readAllBytes(fresh));check(Arrays.equals(encoded,VideoDjProjectCodec.encode(disk)),"actual cold file reconstruction");}finally{Files.delete(fresh);}
        for(int frame=0;frame<first.frames();frame++){int index=first.clipAt(frame);check(index==(frame<60?0:1),"frame maps to correct item "+frame);check(VideoDjTimeline.timestampUs(frame)<first.durationUs(),"bounded rational timestamp "+frame);}
        check(video.frames==77,"fractional imported duration rounds up to full frame");
        for(int i=1;i<=4500;i++)check(VideoDjTimeline.timestampUs(i)>VideoDjTimeline.timestampUs(i-1),"strict increasing PTS "+i);
        check(VideoDjTimeline.timestampUs(4500)==300000000L,"five minute exact duration");
        reject(()->text.duration(0),"zero duration");reject(()->text.duration(61),"too long still duration");reject(()->video.duration(4),"video cannot masquerade as editable still");
        reject(()->VideoDjTimeline.Clip.video(token('b',".vid"),0),"empty video");reject(()->VideoDjTimeline.Clip.video(token('b',".vid"),300000001),"long video");
        reject(()->VideoDjTimeline.Clip.picture("../stock.jpg"),"path traversal");reject(()->VideoDjTimeline.Clip.video("content://foreign",1),"non-private video reference");
        reject(()->VideoDjTimeline.Clip.picture(token('a',".vid")),"wrong source type");reject(()->VideoDjTimeline.Clip.text("\ud800"),"unpaired high surrogate");reject(()->VideoDjTimeline.Clip.text("\udc00"),"unpaired low surrogate");reject(()->VideoDjTimeline.Clip.text("\u0000"),"null text");
        check(VideoDjTimeline.Clip.text("\ud83c\udfa5").text.length()==2,"valid supplementary text");
        reject(()->empty.clipAt(0),"empty frame lookup");reject(()->first.clipAt(120),"end exclusive");reject(()->first.move(0,4),"invalid gap");
        reject(()->new VideoDjTimeline(Collections.nCopies(65,text)),"clip count limit");
        reject(()->new VideoDjTimeline(Collections.nCopies(6,text.duration(60))),"total duration bound");
        for(int length=0;length<encoded.length;length++){final byte[] cut=Arrays.copyOf(encoded,length);reject(()->VideoDjProjectCodec.decode(cut),"truncation "+length);}
        for(int p=0;p<encoded.length;p++){byte[] changed=encoded.clone();changed[p]^=1;reject(()->VideoDjProjectCodec.decode(changed),"checksum "+p);}
        byte[] version=encoded.clone();version[7]=2;checksum(version);reject(()->VideoDjProjectCodec.decode(version),"unknown version with valid checksum");
        byte[] count=encoded.clone();count[11]=65;checksum(count);reject(()->VideoDjProjectCodec.decode(count),"oversize count with valid checksum");
        byte[] kind=encoded.clone();kind[12]=99;checksum(kind);reject(()->VideoDjProjectCodec.decode(kind),"unknown kind with valid checksum");
        byte[] trailing=Arrays.copyOf(encoded,encoded.length+1);checksum(trailing);reject(()->VideoDjProjectCodec.decode(trailing),"trailing body with valid checksum");
        reject(()->VideoDjProjectCodec.decode(new byte[131073]),"project allocation bound");
        check(Arrays.equals(VideoDjTimeline.fit(176,144,228,186),new int[]{0,0,227,186}),"preview keeps original 11:9 picture ratio");
        check(Arrays.equals(VideoDjTimeline.fit(400,200,176,144),new int[]{0,28,176,116}),"wide letterbox");
        check(Arrays.equals(VideoDjTimeline.fit(200,400,176,144),new int[]{52,0,124,144}),"portrait pillarbox");
        for(int width:new int[]{1,17,144,176,1920})for(int height:new int[]{1,17,144,176,1080}){int[] fit=VideoDjTimeline.fit(width,height,176,144);check(fit[0]>=0&&fit[1]>=0&&fit[2]<=176&&fit[3]<=144&&fit[2]>fit[0]&&fit[3]>fit[1],"bounded geometry");}
        reject(()->VideoDjTimeline.fit(0,1,1,1),"invalid source geometry");
        byte[] yuv=new byte[6];VideoDjYuv.planar(new int[]{0xff000000,0xff000000,0xff000000,0xff000000},2,2,yuv);check(Arrays.equals(yuv,new byte[]{16,16,16,16,(byte)128,(byte)128}),"BT601 black");
        VideoDjYuv.planar(new int[]{-1,-1,-1,-1},2,2,yuv);check(Arrays.equals(yuv,new byte[]{(byte)235,(byte)235,(byte)235,(byte)235,(byte)128,(byte)128}),"BT601 white");
        VideoDjYuv.planar(new int[]{0xffff0000,0xffff0000,0xffff0000,0xffff0000},2,2,yuv);check((yuv[0]&255)==82&&(yuv[4]&255)==90&&(yuv[5]&255)==240,"BT601 red chroma order");
        reject(()->VideoDjYuv.planar(new int[9],3,3,new byte[13]),"odd YUV size");
        if(args.length>0){Path bank=Paths.get(args[0]);int[][] expected={{62273,49,40},{62275,41,32},{62279,41,32},{62283,240,290},{62284,41,32},{62294,41,32}};for(int[] e:expected){OriginalIcon icon=OriginalIcon.decode(Files.readAllBytes(bank.resolve(e[0]+".icn")));check(icon.width==e[1]&&icon.height==e[2],"exact original resource "+e[0]);}}
        System.out.println("PASS "+checks+" VideoDJ domain/cold-codec/malformed-input/geometry/YUV/original-resource checks");
    }
}
