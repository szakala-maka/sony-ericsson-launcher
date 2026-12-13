package dev.k770.nativeui.phone;

import android.os.SystemClock;
import dev.k770.nativeui.SonyUi;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

/** Only the instrumentation APK has this Telecom and radio double. */
public final class VoiceFixture implements VoiceCall.Source,UssdPanel.Network {
    public boolean headset;
    private VoiceCall call;
    private final Object caller=new Object(),waiting=new Object();
    private UssdPanel.Reply callback;
    private SonyPhoneApp app;
    public String action="",code="";
    public int count,sent,sim;
    public SonyPhoneApp create(SonyUi ui){return app=new SonyPhoneApp(ui,null,this,this);}
    public void show(int state,boolean mute,boolean speaker,boolean second){
        boolean incoming=state==android.telecom.Call.STATE_RINGING;
        call=state<0?null:new VoiceCall(second&&incoming?waiting:caller,state,
                second&&incoming?"Withheld":"Alex Morgan",second&&incoming?"":"+1 202 555 0146",
                second?(incoming?"Alex Morgan":"Sam Taylor"):"",83,true,second&&!incoming,mute,speaker,false,headset);
        app.callsChanged();
    }
    public void age(int age){
        try{
            Field panel=SonyPhoneApp.class.getDeclaredField("inCall");panel.setAccessible(true);
            Field start=InCallPanel.class.getDeclaredField("started");start.setAccessible(true);
            start.setLong(panel.get(app),SystemClock.uptimeMillis()-age);
        }catch(Exception e){throw new AssertionError(e);}
    }
    public void volume(){app.ringerKey(android.view.KeyEvent.KEYCODE_VOLUME_UP,0);}
    @Override public VoiceCall read(){return call;}
    @Override public String endReason(){return "Call ended";}
    @Override public String perform(VoiceCall shown,VoiceCall.Action a,char tone){
        if(!shown.sameControls(call))throw new AssertionError("stale dispatch");
        action=a.name();count++;return null;
    }
    @Override public List<UssdPanel.Sim> sims(){
        return Arrays.asList(new UssdPanel.Sim(6,"SIM 1"),new UssdPanel.Sim(18,"SIM 2"));
    }
    @Override public void send(int sub,String value,UssdPanel.Reply response){
        sent++;sim=sub;code=value;callback=response;
    }
    public void respond(){callback.success("Balance: 12.50\nValid for 28 days.");}
}
