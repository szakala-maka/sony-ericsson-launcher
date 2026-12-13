package dev.k770.nativeui.media;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import dev.k770.nativeui.AppSearch;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** MediaStore identities are checked both before indexing and before using a match. */
class SongLibrary {
    private static final Uri MUSIC=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
    private static final String[] COLUMNS={"_id","title","artist","album","_size","date_modified","duration"};
    final Context context;

    SongLibrary(Context context){this.context=context;}

    static final class Track {
        final MediaItem item;
        final long size,modified;
        final AppSearch search;
        Track(MediaItem item,long size,long modified){
            this.item=item;this.size=size;this.modified=modified;
            search=new AppSearch(label(),"");
        }
        String id(){return item.uri.toString();}
        String label(){return item.title+" - "+item.artist;}
        boolean matches(SongIndex.Entry e){
            return e!=null&&id().equals(e.uri)&&size==e.size&&modified==e.modified&&
                    item.title.equals(e.title)&&item.artist.equals(e.artist)&&item.album.equals(e.album);
        }
        SongIndex.Entry withPrint(byte[] print){
            return new SongIndex.Entry(id(),item.title,item.artist,item.album,size,modified,print);
        }
    }

    private static String label(String s){
        if(s==null)return "";
        StringBuilder out=new StringBuilder();
        for(int i=0;i<s.length()&&out.length()<254;){
            int cp=s.codePointAt(i);i+=Character.charCount(cp);
            if(Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||
                    Character.getType(cp)==Character.SURROGATE||cp==0x2028||cp==0x2029)continue;
            if(out.length()+Character.charCount(cp)>254)break;
            out.appendCodePoint(cp);
        }
        return out.toString().trim();
    }
    private static Track row(Cursor c){
        long id=c.getLong(0),size=c.getLong(4),modified=c.getLong(5),duration=c.getLong(6);
        if(id<=0||size<=0||modified<0||duration<3000)return null;
        return new Track(new MediaItem(ContentUris.withAppendedId(MUSIC,id),label(c.getString(1)),
                label(c.getString(2)),label(c.getString(3)),duration,0),size,modified);
    }

    List<Track> songs()throws IOException{
        ArrayList<Track> songs=new ArrayList<>();
        try(Cursor c=context.getContentResolver().query(MUSIC,COLUMNS,"is_music!=0 AND duration>=3000",
                null,"title COLLATE NOCASE ASC, _id ASC")){
            if(c==null)throw new IOException();
            while(songs.size()<4096&&c.moveToNext()){
                check();
                Track track=row(c);if(track!=null)songs.add(track);
            }
        }
        return songs;
    }
    Track current(String uri)throws IOException{
        check();
        if(!uri.matches("content://media/external/audio/media/[1-9][0-9]{0,18}"))throw new IOException();
        try(Cursor c=context.getContentResolver().query(Uri.parse(uri),COLUMNS,null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException();
            Track track=row(c);
            if(track==null||!track.id().equals(uri))throw new IOException();
            return track;
        }
    }
    static void check()throws IOException{
        if(Thread.currentThread().isInterrupted())throw new IOException();
    }
    short[] decode(Uri uri,int seconds)throws IOException{return SongDecoder.read(context,uri,seconds);}

    SongIndex.Entry index(Track song,SongIndex.Entry old)throws IOException{
        check();
        if(song.matches(old)&&current(old.uri).matches(old))return old;
        short[] pcm=decode(song.item.uri,180);
        try{
            SongIndex.Entry entry=song.withPrint(SongPrint.encode(pcm));
            if(!current(entry.uri).matches(entry))throw new IOException();
            return entry;
        }finally{Arrays.fill(pcm,(short)0);}
    }

    // Exercise the same decoder and matcher with an offset excerpt, never opening the microphone.
    MediaItem example()throws IOException{
        MediaItem stock=MediaLibrary.stock(0);
        short[] song=decode(stock.uri,18);
        try{
            if(song.length<96000)throw new IOException();
            short[] clip=Arrays.copyOfRange(song,33027,81027);
            try{
                byte[] query=SongPrint.encode(clip);
                if(SongPrint.match(query,java.util.Collections.singletonList(SongPrint.encode(song)))!=0)
                    throw new IOException();
                return stock;
            }finally{Arrays.fill(clip,(short)0);}
        }finally{Arrays.fill(song,(short)0);}
    }
}
