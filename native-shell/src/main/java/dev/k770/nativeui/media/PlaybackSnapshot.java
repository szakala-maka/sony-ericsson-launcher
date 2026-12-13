package dev.k770.nativeui.media;

import java.io.*;
import java.util.*;

/** A queue bookmark, never a request to create a player, service, or resume sound. */
public final class PlaybackSnapshot {
    private static final int MAGIC=0x53515131;
    public interface Resolver { TrackRef resolve(TrackRef track); }
    public final List<TrackRef> tracks;
    public final int index,position,repeat,missing;
    public final boolean shuffle,malformed;
    public PlaybackSnapshot(List<TrackRef> tracks,int index,int position,boolean shuffle,int repeat){this(tracks,index,position,shuffle,repeat,0,false);}
    private PlaybackSnapshot(List<TrackRef> tracks,int index,int position,boolean shuffle,int repeat,int missing,boolean malformed){
        if(tracks.size()>MediaStateCodec.MAX_TRACKS)throw new IllegalArgumentException("Queue limit reached");
        this.tracks=Collections.unmodifiableList(new ArrayList<>(tracks));this.index=tracks.isEmpty()?-1:Math.max(0,Math.min(index,tracks.size()-1));
        this.position=Math.max(0,position);this.shuffle=shuffle;this.repeat=repeat>=0&&repeat<=2?repeat:0;this.missing=missing;this.malformed=malformed;
    }
    public boolean shouldAutoPlay(){return false;}
    public static PlaybackSnapshot empty(){return new PlaybackSnapshot(Collections.emptyList(),-1,0,false,0);}
    /** Keep provider identities and source order. If the selected item vanished, use the next surviving item stopped. */
    public PlaybackSnapshot resolve(Resolver resolver){List<TrackRef> rows=new ArrayList<>();int chosen=-1,removed=0;boolean same=false;
        for(int i=0;i<tracks.size();i++){TrackRef t=resolver.resolve(tracks.get(i));if(t==null||!t.uri.equals(tracks.get(i).uri)){removed++;continue;}if(chosen<0&&i>=index){chosen=rows.size();same=i==index;}rows.add(t);}
        if(chosen<0&&!rows.isEmpty())chosen=rows.size()-1;
        return new PlaybackSnapshot(rows,chosen,same?position:0,shuffle,repeat,removed,malformed);
    }
    public String encode(){try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeInt(MAGIC);out.writeInt(1);out.writeInt(index);out.writeInt(position);out.writeBoolean(shuffle);out.writeInt(repeat);out.writeInt(tracks.size());
        // Android preferences rewrite the whole Base64 string on every bookmark.
        // Cap all three display hints to 512 KiB even for three-byte modified UTF-8.
        // Playback always resolves the complete original URI and current tags.
        int hintLimit=Math.min(512,524288/9/Math.max(1,tracks.size()));
        for(TrackRef t:tracks)MediaStateCodec.track(out,t,hintLimit);
        out.flush();return MediaStateCodec.encoded(bytes);}catch(IOException impossible){throw new IllegalStateException(impossible);}}
    public static PlaybackSnapshot decode(String value){if(value==null||value.isEmpty())return empty();try{DataInputStream in=MediaStateCodec.input(value,MAGIC);int index=in.readInt(),position=in.readInt();boolean shuffle=in.readBoolean();int repeat=in.readInt(),count=MediaStateCodec.count(in,MediaStateCodec.MAX_TRACKS);List<TrackRef> rows=new ArrayList<>();for(int i=0;i<count;i++)rows.add(MediaStateCodec.track(in));MediaStateCodec.end(in);return new PlaybackSnapshot(rows,index,position,shuffle,repeat);}catch(IOException|IllegalArgumentException invalid){return new PlaybackSnapshot(Collections.emptyList(),-1,0,false,0,0,true);}}
}
