package dev.k770.nativeui.media;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;

/** Private player settings. The five stored values are Sony bar heights, not device band indices. */
final class MusicSound {
    final int preset;
    final int[] levels;
    final boolean manual,stereo;
    private static final String KEY="music-effects-v1";

    MusicSound(int preset,int[] levels,boolean manual,boolean stereo){
        this.preset=preset;
        this.levels=levels.clone();
        this.manual=manual;
        this.stereo=stereo;
    }
    boolean equalized(){return !Arrays.equals(levels,EqualizerView.preset(0));}
    int[] gains(){
        int[] values=new int[5];
        // One visual step maps to one dB. The engine clips to the active effect's supported range.
        for(int i=0;i<5;i++)values[i]=(levels[i]-8)*100;
        return values;
    }
    static SharedPreferences prefs(Context context){
        return context.getSharedPreferences("sony-native-music-v1",Context.MODE_PRIVATE);
    }
    static MusicSound read(Context context){
        try{
            String[] parts=prefs(context).getString(KEY,"").split(",",-1);
            if(parts.length==8){
                int preset=Integer.parseInt(parts[0]);
                boolean manual="1".equals(parts[1]);
                boolean stereo="1".equals(parts[2]);
                if(preset<0||preset>3||!parts[1].matches("[01]")||!parts[2].matches("[01]"))throw new IllegalArgumentException();
                int[] levels=EqualizerView.preset(preset);
                if(manual)for(int i=0;i<5;i++){
                    int value=Integer.parseInt(parts[3+i]);
                    if(value<0||value>EqualizerView.MAX)throw new IllegalArgumentException();
                    levels[i]=value;
                }
                return new MusicSound(preset,levels,manual,stereo);
            }
        }catch(ClassCastException|IllegalArgumentException corrupt){/* Recover to flat, effects off. */}
        return new MusicSound(0,EqualizerView.preset(0),false,false);
    }
    void save(Context context){
        StringBuilder text=new StringBuilder().append(preset).append(manual?",1":",0").append(stereo?",1":",0");
        for(int level:levels)text.append(',').append(level);
        prefs(context).edit().putString(KEY,text.toString()).apply();
    }
}
