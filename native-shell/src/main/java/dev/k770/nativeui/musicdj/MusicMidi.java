package dev.k770.nativeui.musicdj;

import java.io.*;
import java.util.*;

/** Bounded SMF parser/writer, including original SEM0/SEM1 chunks; no synthesised notes. */
public final class MusicMidi {
    public static final int PPQ=192, BAR=768, MAX_BYTES=4*1024*1024;
    public static final class Event {
        public final long tick;
        public final int status,type;
        private final byte[] body;
        Event(long tick,int status,int type,byte[] body){this.tick=tick;this.status=status;this.type=type;this.body=body.clone();}
        public byte[] data(){return body.clone();}
        Event at(long time){return new Event(time,status,type,body);}
        public boolean end(){return status==255&&type==47;}
    }
    public static final class File {
        public final int format,division;
        public final List<List<Event>> tracks;
        private final byte[] sem0,sem1;
        File(int format,int division,List<List<Event>> tracks,byte[] a,byte[] b){this.format=format;this.division=division;this.tracks=Collections.unmodifiableList(tracks);sem0=a;sem1=b;}
        public byte[] sem0(){return sem0==null?null:sem0.clone();}
        public byte[] sem1(){return sem1==null?null:sem1.clone();}
        public int tempo()throws IOException{Integer result=null;for(List<Event> track:tracks)for(Event e:track)if(e.status==255&&e.type==81){if(e.body.length!=3||e.tick!=0)throw new IOException("Changing tempo is not a MusicDJ composition");int us=(e.body[0]&255)<<16|(e.body[1]&255)<<8|(e.body[2]&255);if(us==0)throw new IOException("Invalid MIDI tempo");int bpm=(60000000+us/2)/us;if(result!=null&&result!=bpm)throw new IOException("Conflicting MIDI tempo");result=bpm;}if(result==null)throw new IOException("MusicDJ tempo missing");return result;}
    }
    private MusicMidi(){}
    private static void require(boolean good,String text)throws IOException{if(!good)throw new IOException(text);}
    public static byte[] read(InputStream input,int limit)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1){if(n==0){int b=input.read();if(b<0)break;if(out.size()>=limit)throw new IOException("Melody too large");out.write(b);continue;}if(n>limit-out.size())throw new IOException("Melody too large");out.write(buffer,0,n);}return out.toByteArray();}
    public static File parse(byte[] data)throws IOException{
        require(data!=null&&data.length>=14&&data.length<=MAX_BYTES,"Invalid MIDI length");Reader r=new Reader(data);require(r.id().equals("MThd")&&r.u32()==6,"Invalid MIDI header");int format=r.u16(),count=r.u16(),division=r.u16();require(format<=1&&count>0&&count<=512&&division>0&&division<0x8000&&(format!=0||count==1),"Unsupported MIDI header");
        byte[] sem0=null,sem1=null;List<List<Event>> tracks=new ArrayList<>();int chunks=0;
        while(r.left()>0){require(++chunks<=520&&r.left()>=8,"Invalid MIDI chunks");String id=r.id();long size=r.u32();require(size<=r.left(),"Truncated MIDI chunk");byte[] body=r.bytes((int)size);
            if(id.equals("MTrk")){require(tracks.size()<count,"Extra MIDI track");tracks.add(Collections.unmodifiableList(parseTrack(body)));}
            else if(id.equals("SEM0")){require(sem0==null,"Duplicate SEM0");sem0=body;}
            else if(id.equals("SEM1")){require(sem1==null,"Duplicate SEM1");sem1=body;}
        }require(tracks.size()==count,"MIDI track count mismatch");return new File(format,division,tracks,sem0,sem1);
    }
    private static List<Event> parseTrack(byte[] data)throws IOException{
        Reader r=new Reader(data);List<Event> events=new ArrayList<>();int running=0;long tick=0;boolean end=false;
        while(r.left()>0){require(!end&&events.size()<250000,"Invalid MIDI track extent");tick+=r.vlq();require(tick<=BAR*(long)MusicComposition.MAX_COLUMNS+BAR,"MIDI duration too long");int status=r.peek();if(status>=128){r.u8();}else status=running;
            if(status==255){int type=r.u8();require(type<128,"Invalid MIDI meta type");byte[] body=r.bytes(r.vlq());if(type==47){require(body.length==0&&r.left()==0,"Invalid end of track");end=true;}events.add(new Event(tick,status,type,body));}
            else if(status==240||status==247){running=0;events.add(new Event(tick,status,-1,r.bytes(r.vlq())));}
            else {require(status>=128&&status<240,"Missing or invalid MIDI running status");running=status;byte[] body=r.bytes(status>>4==12||status>>4==13?1:2);for(byte b:body)require(b>=0,"Invalid MIDI data byte");events.add(new Event(tick,status,-1,body));}
        }require(end,"MIDI end of track missing");return events;
    }
    /** Decode pattern identity metadata only; arbitrary MIDI notes are never guessed into blocks. */
    public static MusicComposition composition(File midi)throws IOException{
        require(midi.division==PPQ&&midi.sem1!=null,"This MIDI has no original MusicDJ block metadata");MusicComposition c=new MusicComposition();try{c.tempo(midi.tempo());}catch(IllegalArgumentException ex){throw new IOException(ex.getMessage(),ex);}
        Reader r=new Reader(midi.sem1);
        for(int track=0;track<4;track++){int column=0;while(true){require(r.left()>0,"Missing MusicDJ lane terminator");int code=r.u8();if(code==255)break;require(column<MusicComposition.MAX_COLUMNS&&r.left()>0,"Invalid MusicDJ lane length");int section=r.u8();require(code<=32&&(code==0?section==0:section==(code-1)/8),"Invalid MusicDJ block identity");c.place(track,column++,code);}}
        // The factory demo has two opaque trailing bytes, 89 FA. Their meaning is
        // not yet established. Accept only the observed extent; never execute it.
        require(r.left()==0||r.left()==2,"Unexpected MusicDJ metadata trailer");return c;
    }
    static byte[] identities(MusicComposition c)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(int t=0;t<4;t++){for(int col=0;col<c.length(t);col++){int code=c.get(t,col);b.write(code);b.write(code==0?0:(code-1)/8);}b.write(255);}return b.toByteArray();}
    public static byte[] export(MusicComposition c,OriginalMusicPatterns patterns)throws IOException{
        List<List<Event>> tracks=new ArrayList<>();int us=60000000/c.tempo();List<Event> conductor=new ArrayList<>();conductor.add(new Event(0,255,88,new byte[]{4,2,24,8}));conductor.add(new Event(0,255,89,new byte[]{0,0}));conductor.add(new Event(0,255,81,new byte[]{(byte)(us>>16),(byte)(us>>8),(byte)us}));tracks.add(conductor);
        // Original channel assignments are disjoint between lanes. Keep every
        // original subtrack, including detuned/chorus voices on channels 14/15.
        for(int lane=0;lane<4;lane++){
            Map<Integer,List<Event>> byChannel=new TreeMap<>();
            for(int col=0;col<c.length(lane);col++){int code=c.get(lane,col);if(code==0)continue;for(List<Event> source:patterns.pattern(lane,code).tracks){int channel=-1;for(Event e:source)if(e.status<240){channel=e.status&15;break;}require(channel>=0,"Original pattern channel missing");List<Event> target=byChannel.get(channel);if(target==null){target=new ArrayList<>();byChannel.put(channel,target);}for(Event e:source)if(!e.end()&&!(e.status==255&&(e.type==81||e.type==88||e.type==89)))target.add(e.at(e.tick+col*(long)BAR));}}
            tracks.addAll(byChannel.values());
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);ByteArrayOutputStream h=new ByteArrayOutputStream();DataOutputStream hd=new DataOutputStream(h);hd.writeShort(1);hd.writeShort(tracks.size());hd.writeShort(PPQ);chunk(out,"MThd",h.toByteArray());chunk(out,"SEM1",identities(c));
        long end=c.columns()*(long)BAR;
        for(List<Event> events:tracks){Collections.sort(events,Comparator.comparingLong(e->e.tick));ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream body=new DataOutputStream(b);long last=0;
            for(Event e:events){vlq(body,e.tick-last);last=e.tick;body.writeByte(e.status);if(e.status==255){body.writeByte(e.type);vlq(body,e.body.length);}else if(e.status==240||e.status==247)vlq(body,e.body.length);body.write(e.body);}vlq(body,Math.max(last,end)-last);body.write(new byte[]{(byte)255,47,0});chunk(out,"MTrk",b.toByteArray());}
        require(bytes.size()<=MAX_BYTES,"Export exceeds size limit");return bytes.toByteArray();
    }
    private static void chunk(DataOutputStream out,String id,byte[] data)throws IOException{out.writeBytes(id);out.writeInt(data.length);out.write(data);}
    private static void vlq(DataOutputStream out,long n)throws IOException{require(n>=0&&n<=0xfffffff,"MIDI delta overflow");int buffer=(int)n&127;while((n>>=7)>0)buffer=(buffer<<8)|((int)n&127)|128;while(true){out.writeByte(buffer);if((buffer&128)==0)break;buffer>>>=8;}}
    private static final class Reader {
        final byte[] data;int p;Reader(byte[] b){data=b;}int left(){return data.length-p;}int peek()throws IOException{require(left()>0,"Unexpected end of MIDI");return data[p]&255;}int u8()throws IOException{int b=peek();p++;return b;}int u16()throws IOException{return u8()<<8|u8();}long u32()throws IOException{return (long)u16()<<16|u16();}String id()throws IOException{return new String(bytes(4),java.nio.charset.StandardCharsets.US_ASCII);}byte[] bytes(int n)throws IOException{require(n>=0&&n<=left(),"MIDI read out of bounds");byte[] b=Arrays.copyOfRange(data,p,p+n);p+=n;return b;}int vlq()throws IOException{int n=0;for(int i=0;i<4;i++){int b=u8();n=(n<<7)|(b&127);if(b<128)return n;}throw new IOException("MIDI VLQ overflow");}
    }
}
