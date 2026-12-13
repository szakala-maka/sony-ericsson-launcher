package dev.k770.nativeui.media;

import java.io.*;
import java.util.Base64;

/** Bounded versioned private-state codec. Malformed input is never partly trusted. */
final class MediaStateCodec {
    static final int MAX_TRACKS=2000,MAX_LISTS=64,MAX_ENCODED=4*1024*1024;
    static DataInputStream input(String value,int magic)throws IOException{
        if(value==null||value.length()>MAX_ENCODED)throw new IOException("Invalid state size");
        byte[] bytes;
        try{bytes=Base64.getDecoder().decode(value);}catch(IllegalArgumentException invalid){throw new IOException("Invalid state",invalid);}
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));
        if(in.readInt()!=magic||in.readInt()!=1)throw new IOException("Unknown state version");return in;
    }
    static int count(DataInputStream in,int max)throws IOException{int count=in.readInt();if(count<0||count>max)throw new IOException("Invalid count");return count;}
    static String string(DataInputStream in,int max)throws IOException{String value=in.readUTF();if(value.length()>max)throw new IOException("Invalid string");return value;}
    static void end(DataInputStream in)throws IOException{if(in.read()!=-1)throw new IOException("Trailing state");}
    static void track(DataOutputStream out,TrackRef t)throws IOException{track(out,t,512);}
    static void track(DataOutputStream out,TrackRef t,int hintLimit)throws IOException{
        out.writeUTF(t.uri);
        out.writeUTF(hint(t.title,hintLimit));
        out.writeUTF(hint(t.artist,hintLimit));
        out.writeUTF(hint(t.album,hintLimit));
        out.writeLong(t.duration);
        if(out.size()>MAX_ENCODED/4*3)throw new IllegalArgumentException("Too much media state");
    }
    private static String hint(String value,int limit){
        if(value.length()<=limit)return value;
        return value.substring(0,Character.isHighSurrogate(value.charAt(limit-1))?limit-1:limit);
    }
    static TrackRef track(DataInputStream in)throws IOException{return new TrackRef(string(in,4096),string(in,512),string(in,512),string(in,512),in.readLong());}
    static String encoded(ByteArrayOutputStream bytes){if(bytes.size()>MAX_ENCODED/4*3)throw new IllegalArgumentException("Too much media state");return Base64.getEncoder().encodeToString(bytes.toByteArray());}
    private MediaStateCodec(){}
}
