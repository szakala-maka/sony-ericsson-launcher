package dev.k770.nativeui.media;

import android.content.Context;
import android.net.Uri;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Synthetic MediaStore IDs, real local AAC decode and injected capture. */
public final class TrackIdFixture {
    public final StringBuffer timings=new StringBuffer();
    public boolean changed;
    public volatile int loads;
    public int starts,cancels;
    public short[] last;
    private short[] audio;
    private SongMic.Listener listener;
    private static final String PREFIX="content://media/external/audio/media/";

    public void prepare(Context context)throws IOException{
        long start=android.os.SystemClock.elapsedRealtime();
        audio=SongDecoder.read(context,MediaLibrary.stock(0).uri,17);
        timings.append("prepareMs=").append(android.os.SystemClock.elapsedRealtime()-start).append(" ");
    }
    public SonyMediaApp create(SonyUi ui){
        SongLibrary songs=new SongLibrary(ui.activity){
            private Track example(int id,String name){
                return new Track(new MediaItem(Uri.parse(PREFIX+id),name,"Sony Ericsson","Alarm signals",16000,0),
                        audio.length*2L,changed?102:101);
            }
            @Override List<Track> songs(){return Arrays.asList(example(1,"Bright"),example(2,"Wonderful alarm"));}
            @Override Track current(String uri)throws IOException{
                for(Track song:songs())if(song.id().equals(uri))return song;
                throw new IOException();
            }
            @Override MediaItem example()throws IOException{
                long start=android.os.SystemClock.elapsedRealtime();
                try{return super.example();}
                finally{timings.append("exampleMs=").append(android.os.SystemClock.elapsedRealtime()-start).append(" ");}
            }
            @Override short[] decode(Uri uri,int seconds)throws IOException{
                loads++;
                if(uri.equals(MediaLibrary.stock(0).uri)){
                    long start=android.os.SystemClock.elapsedRealtime();
                    try{return super.decode(uri,seconds);}
                    finally{timings.append("decodeMs=").append(android.os.SystemClock.elapsedRealtime()-start).append(" ");}
                }
                if(uri.toString().equals(PREFIX+"2"))return audio.clone();
                if(uri.toString().equals("content://fixture/sample"))return clip();
                throw new IOException();
            }
        };
        return new SonyMediaApp(ui,songs,new SongMic(ui.activity){
            @Override void start(Listener callback){starts++;listener=callback;callback.level(3140,18000);}
            @Override void cancel(){if(listener!=null)cancels++;}
        });
    }
    private short[] clip(){return Arrays.copyOfRange(audio,43123,91123);}
    public void finish(boolean silence){
        last=silence?new short[48000]:clip();
        listener.done(last);
    }
    public boolean wiped(){
        for(short v:last)if(v!=0)return false;
        return true;
    }
}
