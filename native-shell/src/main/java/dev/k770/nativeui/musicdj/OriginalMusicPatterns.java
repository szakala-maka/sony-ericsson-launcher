package dev.k770.nativeui.musicdj;

import java.io.*;
import java.security.*;
import java.util.*;

/** Original factory MIDI banks and the SEM0 subtrack map, pinned byte for byte. */
public final class OriginalMusicPatterns {
    public interface Source {InputStream open(String path)throws IOException;}
    public static final String ROOT="sony/fs/tpa/preset/system/multimedia/midi/";
    public static final String DEMO="sony/fs/tpa/user/music/MusicDJ demo.mid";
    public static final String[] NAMES={"drums.mid","bass.mid","comp.mid","acc.mid"};
    public static final String[] HASHES={"d4561b7148dca0b05bd99933262f3b9fcc8503d693896c29e59ed4fd085702cd","306f7d4067bd0984bd6670e61700c4d451f1d69130c86f7cd22ab6c576bd6343","ca6e6a495616557702249b9163baacc423a90617c1a0920f1bd6345f2364e5cf","d9d0ba2f171b22047efe0f3a1c32eaa8b40e86244b1dc78cc49ecd8c59a93373"};
    public static final String DEMO_HASH="976b5d5a24ada4f2a255bc438d80afb5fcd403a6d7cbbf784d5f9fe21bb628c7";
    public static final class Pattern {
        public final int lane,code,section,genre;
        public final List<List<MusicMidi.Event>> tracks;
        Pattern(int lane,int code,int section,int genre,List<List<MusicMidi.Event>> tracks){this.lane=lane;this.code=code;this.section=section;this.genre=genre;this.tracks=Collections.unmodifiableList(tracks);}
    }
    private final Pattern[][] bank=new Pattern[4][32];
    public OriginalMusicPatterns(Source source)throws IOException{
        for(int lane=0;lane<4;lane++){
            byte[] data;try(InputStream in=source.open(ROOT+NAMES[lane])){data=MusicMidi.read(in,65536);}if(!sha(data).equals(HASHES[lane]))throw new IOException("Original MusicDJ bank changed: "+NAMES[lane]);MusicMidi.File midi=MusicMidi.parse(data);byte[] map=midi.sem0();if(midi.format!=1||midi.division!=192||map==null||map.length!=161||map[0]!=0)throw new IOException("Invalid original SEM0 bank");int next=1;
            for(int i=0;i<32;i++){int at=1+i*5,section=map[at]&255,count=map[at+1]&255,first=(map[at+2]&255)<<8|(map[at+3]&255),genre=map[at+4]&255;if(section!=i/8||genre!=i%8/2||count<1||count>5||first!=next||first+count>midi.tracks.size())throw new IOException("Invalid original pattern map");List<List<MusicMidi.Event>> tracks=new ArrayList<>(midi.tracks.subList(first,first+count));for(List<MusicMidi.Event> track:tracks)for(MusicMidi.Event e:track)if(e.tick>=MusicMidi.BAR)throw new IOException("Original pattern exceeds one bar");bank[lane][i]=new Pattern(lane,i+1,section,genre,tracks);next+=count;}
            if(next!=midi.tracks.size())throw new IOException("Unmapped original MIDI tracks");
        }
    }
    public Pattern pattern(int lane,int code){MusicComposition.lane(lane);MusicComposition.code(code,false);return bank[lane][code-1];}
    public static byte[] demo(Source source)throws IOException{byte[] b;try(InputStream in=source.open(DEMO)){b=MusicMidi.read(in,65536);}if(!sha(b).equals(DEMO_HASH))throw new IOException("Original MusicDJ demo changed");return b;}
    static String sha(byte[] b)throws IOException{try{StringBuilder s=new StringBuilder();for(byte v:MessageDigest.getInstance("SHA-256").digest(b))s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
}
