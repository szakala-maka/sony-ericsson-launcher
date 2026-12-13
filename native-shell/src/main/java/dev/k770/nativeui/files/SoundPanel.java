package dev.k770.nativeui.files;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.AudioManager;
import android.os.Build;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.media.NowPlayingView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static dev.k770.nativeui.SonyApp.*;

/** A foreground file preview. Only the current, already sorted and filtered folder is navigable. */
final class SoundPanel implements SoundEngine.Listener {
    interface Host {
        void select(int row);
        void exit(String action);
    }
    private final SonyUi ui;
    private final Host host;
    private final NowPlayingView view;
    private final FileOptionsView options;
    private final List<Info> files=new ArrayList<>();
    private final List<Integer> rows=new ArrayList<>();
    private final BroadcastReceiver unplug=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!closed&&AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))host.exit("");
        }
    };
    private SoundEngine engine;
    private SoundEngine.State state=SoundEngine.LOADING;
    private int index,menu=-1,previousStream;
    private boolean registered,closed,all,loop;

    SoundPanel(SonyUi ui,List<Info> entries,int selected,Host host){
        this.ui=ui;this.host=host;
        view=new NowPlayingView(ui);options=new FileOptionsView(ui);
        for(int i=0;i<entries.size();i++){
            Info entry=entries.get(i);
            if(!SoundSource.supports(entry))continue;
            if(selected==i)index=files.size();
            files.add(entry);rows.add(i);
        }
    }
    void open(){
        previousStream=ui.activity.getVolumeControlStream();
        try{
            IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33)ui.activity.registerReceiver(unplug,filter,Context.RECEIVER_NOT_EXPORTED);
            else ui.activity.registerReceiver(unplug,filter);
            registered=true;
            ui.activity.setVolumeControlStream(AudioManager.STREAM_MUSIC);
            play(index);
        }catch(RuntimeException unavailable){
            host.exit("");
        }
    }
    void close(){
        if(closed)return;
        closed=true;
        if(engine!=null)engine.close();
        engine=null;
        if(registered){
            try{ui.activity.unregisterReceiver(unplug);}catch(RuntimeException ignored){}
            ui.activity.setVolumeControlStream(previousStream);
        }
    }
    boolean playing(){return state.playing;}
    boolean loading(){return state.loading;}
    boolean failed(){return !state.error.isEmpty();}
    int position(){return state.position;}
    int duration(){return state.duration;}
    private String t(String key){return SoundLabels.text(ui,key);}
    private void play(int next){
        if(closed)return;
        if(engine!=null)engine.close();
        index=Math.floorMod(next,files.size());
        host.select(rows.get(index));
        state=SoundEngine.LOADING;
        engine=new SoundEngine(ui.activity,files.get(index),this);
        ui.invalidate();
    }
    @Override public void changed(SoundEngine source,SoundEngine.State update){
        if(source!=engine||closed)return;
        state=update;
        if(state.ended&&menu<0){
            if(all&&(index+1<files.size()||loop)){play(index+1);return;}
            if(loop){play(index);return;}
        }
        ui.invalidate();
    }

    private List<String> options(){
        List<String> list=new ArrayList<>();
        list.add(t("Replay"));
        list.add(t(all?"Stop":"Play all"));
        list.add(t(loop?"Loop off":"Loop on"));
        list.add(t("Information"));
        list.add(t("Send"));
        list.add(t("Open with"));
        return list;
    }
    void draw(Canvas canvas)throws IOException{
        Info item=files.get(index);
        String name=item.name;
        if(name.length()>512)name=name.substring(0,Character.isHighSurrogate(name.charAt(511))?511:512);
        int dot=name.lastIndexOf('.');
        String format=dot>0&&name.length()-dot<=8?name.substring(dot+1).toUpperCase(Locale.ROOT):"";
        String status=failed()?t(state.error):state.loading?t("Loading"):all?t("Play all"):"";
        view.draw(canvas,PictureBrowser.caption(name),format,"",null,index,files.size(),position(),duration(),
                playing(),loading(),false,loop?(all?1:2):0,false,status);
        Bitmap notes=ui.artwork.icon(59984);
        canvas.drawBitmap(notes,(240-notes.getWidth())/2,81-notes.getHeight()/2,null);
        if(menu>=0){
            canvas.drawColor(0x60000000);
            options.draw(canvas,options(),menu,new int[0],false);
        }
    }
    void key(int key,int repeat){
        if(closed||repeat>0&&key!=UP&&key!=DOWN)return;
        if(menu>=0){
            if(key==BACK||key==RSK||key==LEFT)menu=-1;
            else if(key==UP||key==DOWN)menu=Math.floorMod(menu+(key==UP?-1:1),6);
            else if(key==SELECT||key==LSK){
                int action=menu;menu=-1;
                switch(action){
                    case 0:play(index);break;
                    case 1:
                        if(all){host.exit("");return;}
                        all=true;play(0);break;
                    case 2:loop=!loop;break;
                    case 3:host.exit("Information");return;
                    case 4:host.exit("Send");return;
                    case 5:host.exit("Open with");return;
                    default:break;
                }
            }
        }else if(key==BACK||key==CLEAR)host.exit("");
        else if(key==RSK||key==MENU)menu=0;
        else if(key==LEFT||key==RIGHT)play(index+(key==LEFT?-1:1));
        else if(key==UP||key==DOWN)engine.seek(key==UP?5000:-5000);
        else if(key==SELECT||key==LSK){
            if(failed()||state.ended)play(index);
            else if(!loading())engine.toggle();
        }
        ui.invalidate();
    }
}
