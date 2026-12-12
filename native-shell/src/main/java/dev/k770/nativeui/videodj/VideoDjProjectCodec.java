package dev.k770.nativeui.videodj;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/** Native recovery format VDJN1; explicitly not a firmware project or 3GP file. */
public final class VideoDjProjectCodec {
    private VideoDjProjectCodec(){}
    private static final int MAGIC=0x56444a4e,MAX_BYTES=128*1024;
    public static byte[] encode(VideoDjTimeline timeline)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(MAGIC);out.writeInt(1);out.writeInt(timeline.size());
        for(VideoDjTimeline.Clip c:timeline.clips()){
            out.writeByte(c.kind.ordinal());out.writeUTF(c.source);out.writeUTF(c.text);out.writeInt(c.frames);out.writeInt(c.foreground);out.writeInt(c.colour);out.writeByte(c.background.ordinal());out.writeUTF(c.backgroundPicture);
        }
        out.flush();byte[] payload=bytes.toByteArray();CRC32 crc=new CRC32();crc.update(payload);out.writeInt((int)crc.getValue());out.flush();return bytes.toByteArray();
    }
    public static VideoDjTimeline decode(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length<16||bytes.length>MAX_BYTES)throw new IOException("Invalid native project bounds");
        CRC32 crc=new CRC32();crc.update(bytes,0,bytes.length-4);DataInputStream tail=new DataInputStream(new ByteArrayInputStream(bytes,bytes.length-4,4));
        if((int)crc.getValue()!=tail.readInt())throw new IOException("Damaged native project checksum");
        try{
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes,0,bytes.length-4));
            if(in.readInt()!=MAGIC||in.readInt()!=1)throw new IOException("Not a supported native project");
            int count=in.readInt();if(count<0||count>VideoDjTimeline.MAX_CLIPS)throw new IOException("Invalid project clip count");
            List<VideoDjTimeline.Clip> clips=new ArrayList<>();
            for(int i=0;i<count;i++){
                int kind=in.readUnsignedByte();if(kind>=VideoDjTimeline.Kind.values().length)throw new IOException("Unknown clip type");
                String source=in.readUTF(),text=in.readUTF();int frames=in.readInt(),fg=in.readInt(),bg=in.readInt(),mode=in.readUnsignedByte();
                if(mode>=VideoDjTimeline.Background.values().length)throw new IOException("Unknown background type");
                clips.add(new VideoDjTimeline.Clip(VideoDjTimeline.Kind.values()[kind],source,text,frames,fg,bg,VideoDjTimeline.Background.values()[mode],in.readUTF()));
            }
            if(in.available()!=0)throw new IOException("Trailing native project data");return new VideoDjTimeline(clips);
        }catch(IllegalArgumentException ex){throw new IOException("Invalid native project",ex);}
    }
}
