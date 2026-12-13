package dev.k770.nativeui.mms;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;

/** A take stays out of the draft until the address step, Use or Save. */
final class VoicePanel {
    interface Host {
        void use(byte[] clip,boolean saveOnly);
        void leave();
    }
    interface Access {
        boolean allowed();
        boolean busy();
        void request();
    }
    static Access microphone(SonyUi ui){
        return new Access(){
            public boolean allowed(){
                return ui.activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
            }
            public boolean busy(){
                AudioManager audio=ui.activity.getSystemService(AudioManager.class);
                return audio!=null&&audio.getMode()!=AudioManager.MODE_NORMAL;
            }
            public void request(){
                ui.activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},0x564d);
            }
        };
    }

    private enum State { READY, STARTING, RECORDING, STOPPING, REVIEW, PLAYING, MORE, DISCARD }
    private final SonyUi ui;
    private final VoiceView view;
    private final VoiceLabels labels;
    private final VoiceCapture recorder;
    private final MmsPreview playback;
    private final Host host;
    private final Access access;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable tick=this::advance;
    private State state=State.READY;
    private int generation,amplitude,limit,duration,row;
    private long start;
    private byte[] take;
    private String notice="";
    private boolean visible,direct;

    VoicePanel(SonyUi ui,VoiceCapture recorder,Access access,boolean mute,Host host){
        this.ui=ui;this.recorder=recorder;this.access=access;this.host=host;
        playback=new MmsPreview(ui,mute);
        view=new VoiceView(ui);labels=new VoiceLabels(ui);
    }
    private String t(String key){return labels.text(key);}
    void open(boolean standalone,int bytes){
        reset();direct=standalone;limit=bytes;visible=true;
        ui.invalidate();
    }
    private void idle(){
        main.removeCallbacks(tick);
        amplitude=0;
        state=take==null?State.READY:State.REVIEW;
        ui.invalidate();
    }
    private boolean capturing(){
        return state==State.STARTING||state==State.RECORDING||state==State.STOPPING;
    }
    void interrupt(){
        if(capturing()){
            generation++;recorder.cancel();notice=t("Recording cancelled");idle();
        }else if(state==State.PLAYING){
            generation++;playback.stop();idle();
        }
    }
    void reset(){
        generation++;visible=false;
        main.removeCallbacks(tick);
        if(capturing())recorder.cancel();
        playback.stop();take=null;duration=amplitude=row=0;notice="";state=State.READY;
    }
    void destroy(){reset();recorder.close();}
    private void advance(){
        if(!visible)return;
        long elapsed=SystemClock.elapsedRealtime()-start;
        if(state==State.RECORDING){
            if(!access.allowed()||access.busy()){interrupt();return;}
            if(elapsed>=60000){stop();return;}
        }else if(state==State.PLAYING){
            if(elapsed>=duration+1000L){interrupt();return;}
        }else return;
        ui.invalidate();main.postDelayed(tick,75);
    }
    private void record(){
        notice="";
        if(limit<1606){notice=t("Cannot add sound. Message will be too large.");return;}
        if(!access.allowed()){
            try{access.request();}catch(RuntimeException denied){notice="Microphone unavailable";}
            return;
        }
        if(access.busy()){notice=t("Could not create voice message during active call");return;}
        final int token=++generation;
        state=State.STARTING;
        recorder.start(limit,new VoiceCapture.Listener(){
            private boolean current(){return visible&&generation==token&&capturing();}
            public void started(){
                if(!current()||state!=State.STARTING)return;
                start=SystemClock.elapsedRealtime();state=State.RECORDING;advance();
            }
            public void level(int value){
                if(current()&&state==State.RECORDING)amplitude=Math.max(0,Math.min(32767,value));
            }
            public void ready(byte[] amr){
                if(!current())return;
                try{
                    int time=VoiceClip.duration(amr);
                    if(amr.length>limit){notice=t("Cannot add sound. Message will be too large.");}
                    else{take=amr.clone();duration=time;notice="";}
                }catch(IOException invalid){notice=t("Recording failed");}
                idle();
            }
            public void failed(String reason){
                if(!current())return;
                notice=reason==null||reason.isEmpty()?t("Recording failed"):t(reason);
                idle();
            }
        });
    }
    private void stop(){
        main.removeCallbacks(tick);state=State.STOPPING;recorder.stop();
    }
    private void listen(){
        int token=++generation;
        state=State.PLAYING;notice="";start=SystemClock.elapsedRealtime();
        playback.play(take,()->{
            if(token==generation){playback.stop();notice=t("Playback unavailable");idle();}
        },()->{if(token==generation)idle();});
        if(state==State.PLAYING)advance();
    }
    private void leave(){
        reset();host.leave();
    }
    private void use(boolean saveOnly){
        if(take==null)return;
        host.use(take.clone(),saveOnly);
    }
    private List<String> options(){
        List<String> rows=new ArrayList<>();
        rows.add(t("Play"));rows.add(t("Record new"));
        if(direct)rows.add(t("Save message"));
        rows.add(t("Delete"));
        return rows;
    }
    void key(int key,int repeat){
        if(!visible||repeat!=0&&key!=UP&&key!=DOWN)return;
        boolean back=key==BACK||key==END||key==CLEAR;
        boolean ok=key==LSK||key==SELECT;
        switch(state){
            case READY:
                if(back||key==RSK)leave();else if(ok)record();
                break;
            case STARTING:case STOPPING:
                if(back||key==RSK)interrupt();
                break;
            case RECORDING:
                if(back||key==RSK)interrupt();else if(ok)stop();
                break;
            case PLAYING:
                if(ok||back||key==RSK)interrupt();
                break;
            case REVIEW:
                if(key==LSK)use(false);
                else if(key==SELECT)listen();
                else if(key==RSK)record();
                else if(key==DOWN||key==UP||key==MENU){row=0;state=State.MORE;}
                else if(back)state=State.DISCARD;
                break;
            case MORE:
                if(key==UP||key==DOWN)row=Math.floorMod(row+(key==UP?-1:1),options().size());
                else if(back||key==RSK)state=State.REVIEW;
                else if(ok){
                    state=State.REVIEW;
                    if(row==0)listen();
                    else if(row==1)record();
                    else if(direct&&row==2)use(true);
                    else state=State.DISCARD;
                }
                break;
            case DISCARD:
                if(key==LSK)leave();
                else if(back||key==RSK||key==SELECT)state=State.REVIEW;
                break;
        }
        ui.invalidate();
    }
    void draw(Canvas c)throws IOException{
        boolean recording=state==State.RECORDING,playing=state==State.PLAYING;
        long elapsed=recording||playing?Math.max(0,SystemClock.elapsedRealtime()-start):0;
        int maximum=recording?Math.min(60000,(limit-6)/32*20):duration;
        String status=notice,left="",right="Cancel";
        switch(state){
            case READY:
                left=access.allowed()?"Record":"Allow";
                if(status.isEmpty())status=access.allowed()?t("Ready"):"Allow microphone access";
                break;
            case STARTING:case STOPPING:status=t("Please wait");break;
            case RECORDING:left="Stop";status=t("Recording");break;
            case PLAYING:left="Stop";right="Back";status=t("Playing");break;
            default:
                left=direct?"Send":"Use";right="Record new";
                if(status.isEmpty())status=t("OK")+"  "+t("Play")+"     \u2193  "+t("More");
        }
        view.draw(c,t(direct?"Voice message":"Record sound"),status,recording,playing,
                Math.min(elapsed,maximum),maximum,amplitude,t(left),t(right));
        if(state==State.MORE){
            ui.dimMessages(c);ui.messageMore(c,options(),row,t("Select"),t("Back"));
        }else if(state==State.DISCARD){
            ui.dimMessages(c);ui.messageDelete(c,t("Sound"),t("Delete sound?"),t("Yes"),t("No"));
        }
    }
}
