package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.settings.SonyClock;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.phone.VoiceCall.Action.*;

/** K770 CallStatusInfo, including an independent post-call duration and contextual More menu. */
final class InCallPanel {
    private final SonyUi ui;
    private final VoiceCall.Source calls;
    private final Runnable accounts;
    private final InCallLabels labels;
    private final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final List<VoiceCall.Action> actions=new ArrayList<>();
    private VoiceCall shown;
    private String error="",reason="";
    private long started,volumeAt;
    private int selected,volume;
    private boolean ended;
    private final Runnable redraw=()->refresh();
    private final Runnable dismiss=()->close();

    InCallPanel(SonyUi ui,VoiceCall.Source calls,Runnable accounts){
        this.ui=ui;this.calls=calls;this.accounts=accounts;
        labels=new InCallLabels(ui);paint.setTypeface(ui.artwork.regular);
    }
    boolean visible(){return shown!=null;}
    VoiceCall forCommand(){
        return live()&&shown.ringing()&&shown.headset&&shown.second.isEmpty()
                &&actions.isEmpty()&&error.isEmpty()?shown:null;
    }
    boolean current(VoiceCall expected){
        return expected!=null&&expected.sameControls(forCommand())&&expected.sameControls(calls.read());
    }
    void respond(VoiceCall expected,boolean answer){
        if(current(expected))perform(answer?ANSWER:VoiceCall.Action.END,'\0');
    }
    boolean live(){return shown!=null&&!ended;}
    private String t(String key){return labels.t(key);}
    void reset(){
        timer.removeCallbacks(redraw);timer.removeCallbacks(dismiss);
        shown=null;ended=false;reason=error="";volume=0;actions.clear();
    }
    private void close(){reset();ui.exit();}
    void pause(){timer.removeCallbacks(redraw);timer.removeCallbacks(dismiss);volume=0;}
    void refresh(){
        VoiceCall next=calls.read();
        timer.removeCallbacks(redraw);
        long now=SystemClock.uptimeMillis();
        if(next==null){
            if(shown==null)return;
            if(!ended){
                ended=true;started=now;reason=calls.endReason();actions.clear();error="";
                // Discard the Telecom token and identity as soon as the last call leaves.
                shown=new VoiceCall(null,0,"","","",shown.seconds,false,false,false,false,false,false);
            }
            timer.removeCallbacks(dismiss);timer.postDelayed(dismiss,Math.max(0,3200-(now-started)));
        }else{
            timer.removeCallbacks(dismiss);
            if(ended||shown==null||shown.token!=next.token||shown.state!=next.state){
                started=now;error="";volume=0;
            }
            if(shown==null||!shown.sameControls(next))actions.clear();
            shown=next;ended=false;
            long period=animated()?300:1000;
            timer.postDelayed(redraw,period-(now-started)%period);
        }
        ui.invalidate();
    }
    private boolean animated(){
        return !ended&&!shown.talking()&&!shown.held()&&!shown.ending()&&!shown.choosing()
                &&android.animation.ValueAnimator.areAnimatorsEnabled();
    }
    void failure(String message){error=message;ui.invalidate();}
    private void perform(VoiceCall.Action action,char tone){
        actions.clear();
        if(!live()||!shown.sameControls(calls.read())){refresh();return;}
        if(action==ACCOUNT){accounts.run();return;}
        String result=calls.perform(shown,action,tone);
        error=result==null?"":result;
        refresh();
    }
    boolean ringerKey(int code,int repeat){
        if(!live()||!shown.ringing())return false;
        if(repeat==0){
            long now=SystemClock.uptimeMillis();
            boolean twice=volume==code&&now-volumeAt<=450;
            volume=twice?0:code;volumeAt=now;
            perform(twice?VoiceCall.Action.END:SILENCE,'\0');
        }
        return true;
    }
    private void more(){
        actions.clear();selected=0;
        if(shown.choosing())actions.add(ACCOUNT);
        if(!shown.held()&&!shown.choosing())actions.add(SPEAKER);
        if(shown.talking())actions.add(MUTE);
        if(shown.talking()&&shown.swap)actions.add(SWITCH);
        if((shown.held()||shown.talking())&&shown.hold)actions.add(HOLD);
        if(shown.postDial){actions.add(CONTINUE);actions.add(CANCEL);}
        actions.add(VoiceCall.Action.END);
    }
    private String label(VoiceCall.Action a){
        switch(a){
            case SPEAKER:return t(shown.speaker?"Speaker off":"Speaker on");
            case MUTE:return t(shown.mute?"Unmute":"Mute");
            case HOLD:return t(shown.held()?"Retrieve":"Hold");
            case SWITCH:return t("Swap");
            case ACCOUNT:return "Calling account";
            case CONTINUE:return "Send next digits";
            case CANCEL:return "Cancel next digits";
            default:return t("End call");
        }
    }
    void touch(float x,float y){
        if(actions.isEmpty())return;
        int top=101+31*Math.max(0,6-actions.size());
        if(x<29||y<top||y>=top+31*Math.min(6,actions.size()))return;
        selected=Math.max(0,selected-5)+(int)(y-top)/31;
        key(SELECT,0,0);
    }
    static boolean anyAnswer(android.content.Context context,int key,int unicode){
        return (key==UP||key==DOWN||key==LEFT||key==RIGHT||unicode=='*'||(unicode>='0'&&unicode<='9'))
                &&dev.k770.nativeui.answer.SonyAnswerApp.anyKey(context);
    }
    void key(int key,int unicode,int repeat){
        boolean ok=key==LSK||key==SELECT;
        if(ended){if(repeat==0&&(ok||key==RSK||key==BACK||key==SonyApp.END))close();return;}
        if(key==SonyApp.END&&repeat==0){perform(VoiceCall.Action.END,'\0');return;}
        if(!error.isEmpty()){
            if(ok||key==BACK||key==RSK)error="";
        }else if(!actions.isEmpty()){
            if(key==UP||key==DOWN)selected=Math.floorMod(selected+(key==UP?-1:1),actions.size());
            else if(repeat==0){
                if(key==BACK||key==RSK)actions.clear();
                else if(ok)perform(actions.get(selected),'\0');
            }
        }else if(key==CLEAR&&repeat==1&&shown.talking()){
            perform(MUTE,'\0');
        }else if(repeat==0){
            if(key==BACK)ui.exit();
            else if(shown.ringing()){
                if(ok||key==CALL)perform(ANSWER,'\0');
                else if(key==RSK)perform(VoiceCall.Action.END,'\0');
                else if(unicode=='#')perform(SILENCE,'\0');
                else if(anyAnswer(ui.activity,key,unicode))perform(ANSWER,'\0');
            }else if(!shown.ending()){
                if(key==LSK)perform(VoiceCall.Action.END,'\0');
                else if(key==SELECT&&shown.choosing())perform(ACCOUNT,'\0');
                else if(key==RSK||key==SELECT||key==CALL)more();
                else if(shown.talking()&&unicode>0&&"0123456789*#".indexOf(unicode)>=0)
                    perform(TONE,(char)unicode);
            }
        }
        ui.invalidate();
    }
    private void line(Canvas c,String value,float x,float y,int size,int width,int color,Paint.Align align){
        paint.setTextSize(size);paint.setColor(color);paint.setTextAlign(align);
        String clean=value.replace('\n',' ').replace('\r',' ');
        c.drawText(TextUtils.ellipsize(clean,paint,width,TextUtils.TruncateAt.END).toString(),x,y,paint);
    }
    private void outlined(Canvas c,String value,int x,Paint.Align align){
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);
        line(c,value,x,209,20,102,0xff303030,align);
        paint.setStyle(Paint.Style.FILL);
        line(c,value,x,209,20,102,0xffffffff,align);
    }
    private String identity(String name){
        return name.equals("Withheld")||name.equals("Unknown")?t(name):name;
    }
    void draw(Canvas c)throws IOException{
        if(shown==null)return;
        long now=System.currentTimeMillis();
        // The call window owns the clock. Keep only the network and battery strip above it.
        ui.artwork.overlay(c,"Statusbar_image",0,0);
        ui.chrome.drawStatus(c,true,now);
        if(!error.isEmpty()){ui.message(c,t("Call"),error,0,t("OK"),"");return;}
        if(shown.mute)c.drawBitmap(ui.artwork.icon(62250),164,2,null);
        if(shown.speaker)c.drawBitmap(ui.artwork.icon(60882),136,2,null);
        long age=Math.max(0,SystemClock.uptimeMillis()-started);
        boolean connected=shown.talking()||shown.held()||shown.ending();
        // General theme backdrop and the 240x196 foreground occupy the area above CallStatusCallIds.
        if(connected||ended){
            int art=ended?62233:shown.mute?(shown.speaker?62246:62247):shown.speaker?62245:shown.headset?62235:62233;
            c.drawBitmap(ui.artwork.icon(art),0,26,null);
        }else{
            int count=shown.headset?6:5;
            int index=animated()?(int)(age/300%count):count-1;
            int firstFrame=shown.headset?(shown.ringing()?62236:62251):(shown.ringing()?60308:60889);
            c.drawBitmap(ui.artwork.icon(firstFrame+index),22,64,null);
            line(c,t(shown.label()),120,185,24,228,ui.artwork.color("Text"),Paint.Align.CENTER);
        }
        // 71 px, 31 px rows and 11 px side insets from CallStatusInfo.xml.
        int clip=c.save();c.clipRect(0,219,240,290);
        c.drawBitmap(ui.artwork.icon(62234),0,24,null);
        c.restoreToCount(clip);
        String first=ended?t("Call ended"):identity(shown.name);
        String second=ended?(reason.isEmpty()||"Call ended".equals(reason)?PhoneLogic.duration(shown.seconds):reason):
                !shown.second.isEmpty()?t(shown.ringing()?"Ongoing call":"On hold")+"  "+identity(shown.second):
                shown.name.equals(shown.number)?"":shown.number;
        if(shown.held()||shown.ending()){
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);
            line(c,t(shown.label()),120,47,21,226,0xff303030,Paint.Align.CENTER);
            paint.setStyle(Paint.Style.FILL);
            line(c,t(shown.label()),120,47,21,226,0xffffffff,Paint.Align.CENTER);
        }
        if(!ended&&shown.postDial)second="More > Send next digits";
        line(c,first,11,second.isEmpty()?263:247,24,218,0xff101010,Paint.Align.LEFT);
        if(!second.isEmpty()){
            float width=paint.measureText(second);
            if(width>218)paint.setTextScaleX(Math.max(.76f,218/width));
            line(c,second,11,278,24,218,0xff101010,Paint.Align.LEFT);
            paint.setTextScaleX(1);
        }
        if(connected){
            c.drawBitmap(ui.artwork.icon(60881),5,192,null);
            outlined(c,PhoneLogic.duration(shown.seconds),29,Paint.Align.LEFT);
        }
        if(ended)c.drawBitmap(ui.artwork.icon(60883),5,192,null);
        outlined(c,SonyClock.time(ui.activity,now,true),235,Paint.Align.RIGHT);
        if(ended)ui.softkeys(c,t("OK"),"");
        else if(shown.ending())ui.softkeys(c,"","");
        else if(shown.ringing())ui.softkeys(c,t("Answer"),t("Busy"));
        else ui.softkeys(c,t("End call"),t("More"));
        if(!actions.isEmpty()){
            List<String> rows=new ArrayList<>();
            for(VoiceCall.Action a:actions)rows.add(label(a));
            ui.dimMessages(c);ui.messageMore(c,rows,selected,t("Select"),t("Back"));
        }
    }
}
