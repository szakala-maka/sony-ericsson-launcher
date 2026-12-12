package dev.k770.nativeui.media;

import java.io.*;
import java.util.*;

/** Android-free named playlists. Editing references never deletes source media. */
public final class PlaylistModel {
    private static final int MAGIC=0x53504c31;
    public static final class Playlist {
        public final String id,name;
        public final List<TrackRef> tracks;
        private Playlist(String id,String name,List<TrackRef> tracks){this.id=id;this.name=name;this.tracks=Collections.unmodifiableList(new ArrayList<>(tracks));}
    }
    private final LinkedHashMap<String,Playlist> lists=new LinkedHashMap<>();
    private String selected="";
    public boolean malformed;
    public List<Playlist> playlists(){return Collections.unmodifiableList(new ArrayList<>(lists.values()));}
    public Playlist get(String id){return lists.get(id);}
    public String selected(){return selected;}
    public void select(String id){selected=lists.containsKey(id)?id:"";}
    private static String name(String value){
        String text=value==null?"":value.trim();
        if(text.isEmpty()||text.length()>80||text.chars().anyMatch(c->Character.isISOControl(c)))throw new IllegalArgumentException("Enter a playlist name (1-80 characters)");return text;
    }
    private void unique(String text,String except){for(Playlist p:lists.values())if(!p.id.equals(except)&&p.name.equalsIgnoreCase(text))throw new IllegalArgumentException("A playlist with that name already exists");}
    public String create(String value){String text=name(value);unique(text,"");if(lists.size()>=MediaStateCodec.MAX_LISTS)throw new IllegalArgumentException("Playlist limit reached");String id=UUID.randomUUID().toString();lists.put(id,new Playlist(id,text,Collections.emptyList()));selected=id;return id;}
    public void rename(String id,String value){Playlist p=require(id);String text=name(value);unique(text,id);lists.put(id,new Playlist(id,text,p.tracks));}
    public boolean delete(String id,boolean confirmed){if(!confirmed)return false;boolean removed=lists.remove(id)!=null;if(id.equals(selected))selected="";return removed;}
    private Playlist require(String id){Playlist p=lists.get(id);if(p==null)throw new IllegalArgumentException("Playlist unavailable");return p;}
    public boolean add(String id,TrackRef track){Playlist p=require(id);for(TrackRef t:p.tracks)if(t.uri.equals(track.uri))return false;if(p.tracks.size()>=MediaStateCodec.MAX_TRACKS)throw new IllegalArgumentException("Track limit reached");List<TrackRef> rows=new ArrayList<>(p.tracks);rows.add(track);lists.put(id,new Playlist(id,p.name,rows));return true;}
    public void remove(String id,int index){Playlist p=require(id);List<TrackRef> rows=new ArrayList<>(p.tracks);rows.remove(index);lists.put(id,new Playlist(id,p.name,rows));}
    public void move(String id,int from,int to){Playlist p=require(id);if(from<0||to<0||from>=p.tracks.size()||to>=p.tracks.size())return;List<TrackRef> rows=new ArrayList<>(p.tracks);rows.add(to,rows.remove(from));lists.put(id,new Playlist(id,p.name,rows));}
    public void sortByTitle(String id){Playlist p=require(id);List<TrackRef> rows=new ArrayList<>(p.tracks);rows.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(a.title,b.title));lists.put(id,new Playlist(id,p.name,rows));}
    public void sortByArtist(String id){Playlist p=require(id);List<TrackRef> rows=new ArrayList<>(p.tracks);rows.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(a.artist,b.artist));lists.put(id,new Playlist(id,p.name,rows));}
    public String encode(){try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeInt(MAGIC);out.writeInt(1);out.writeUTF(selected);out.writeInt(lists.size());for(Playlist p:lists.values()){out.writeUTF(p.id);out.writeUTF(p.name);out.writeInt(p.tracks.size());for(TrackRef t:p.tracks)MediaStateCodec.track(out,t);}out.flush();return MediaStateCodec.encoded(bytes);}catch(IOException impossible){throw new IllegalStateException(impossible);}}
    public static PlaylistModel decode(String value){
        PlaylistModel model=new PlaylistModel();if(value==null||value.isEmpty())return model;
        try{DataInputStream in=MediaStateCodec.input(value,MAGIC);String selected=MediaStateCodec.string(in,64);int count=MediaStateCodec.count(in,MediaStateCodec.MAX_LISTS);
            for(int i=0;i<count;i++){String id=MediaStateCodec.string(in,64),text=name(MediaStateCodec.string(in,80));if(id.isEmpty()||model.lists.containsKey(id))throw new IOException("Duplicate playlist");model.unique(text,id);int size=MediaStateCodec.count(in,MediaStateCodec.MAX_TRACKS);List<TrackRef> rows=new ArrayList<>();Set<String> seen=new HashSet<>();for(int j=0;j<size;j++){TrackRef t=MediaStateCodec.track(in);if(!seen.add(t.uri))throw new IOException("Duplicate track");rows.add(t);}model.lists.put(id,new Playlist(id,text,rows));}
            MediaStateCodec.end(in);model.select(selected);return model;
        }catch(IOException|IllegalArgumentException invalid){PlaylistModel empty=new PlaylistModel();empty.malformed=true;return empty;}
    }
}
