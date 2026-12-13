package dev.k770.nativeui.remote;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static dev.k770.nativeui.remote.RemotePeers.*;

/** Entertainment > Remote control. Only a visible, approved session can transmit a button press. */
public final class SonyRemoteApp implements SonyApp {
    private enum Page { PROFILES, GUIDE, PRACTICE, READING, HOSTS, CONFIRM, CONNECTING, LIVE, ERROR }
    private final SonyUi ui;
    private final RemotePeers peers;
    private final RemoteView view;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Runnable timeout=()->failure("Connection timed out.");
    private Page page=Page.PROFILES;
    private int profile,row,device,generation,scroll;
    private boolean active,presented,confirmYes;
    private RemoteLink link;
    private Result result;
    private Peer selected;
    private String error="",action="";
    private int x,y,lastKey;
    private long started;

    public SonyRemoteApp(SonyUi ui){this(ui,new RemotePeers(ui.activity));}
    SonyRemoteApp(SonyUi ui,RemotePeers peers){
        this.ui=ui;this.peers=peers;view=new RemoteView(ui);
    }
    private String t(String key){return RemoteLabels.text(ui,key);}
    @Override public String appId(){return "remote";}
    @Override public boolean open(String id,Bundle args){
        if(!"MenuItem_Bt_HID".equals(id))return false;
        pause();profile=row=0;show(Page.PROFILES);return true;
    }
    private void show(Page target){
        page=target;presented=false;confirmYes=false;scroll=0;ui.invalidate();
    }
    private void close(){
        generation++;
        main.removeCallbacks(timeout);
        RemoteLink old=link;
        link=null;selected=null;result=null;device=0;
        if(old!=null)old.close();
    }
    private void failure(String reason){
        close();error=reason;show(Page.ERROR);
    }
    public void interrupt(){
        if(page==Page.GUIDE||page==Page.PROFILES||page==Page.ERROR)return;
        close();show(page==Page.PRACTICE?Page.GUIDE:Page.PROFILES);
    }
    @Override public void pause(){
        active=false;close();
        if(page!=Page.GUIDE&&page!=Page.PROFILES&&page!=Page.ERROR&&page!=Page.PRACTICE)
            page=Page.PROFILES;
        if(page==Page.PRACTICE)page=Page.GUIDE;
        presented=false;
    }
    @Override public void resume(){active=true;ui.invalidate();}
    @Override public void destroy(){pause();worker.shutdownNow();}
    @Override public Bundle save(){
        Bundle b=new Bundle();
        b.putString("page",page.name());b.putInt("profile",profile);b.putInt("row",row);
        return b;
    }
    @Override public void restore(Bundle b){
        pause();profile=row=0;page=Page.PROFILES;
        if(b==null)return;
        profile=Math.max(0,Math.min(2,b.getInt("profile")));
        row=Math.max(0,Math.min(RemoteProfile.keys(profile).length-1,b.getInt("row")));
        if("GUIDE".equals(b.getString("page"))||"PRACTICE".equals(b.getString("page")))page=Page.GUIDE;
    }
    private void read(){
        close();show(Page.READING);
        int request=generation;
        worker.execute(()->{
            Result snapshot=peers.read();
            main.post(()->{
                if(request!=generation||!active||page!=Page.READING)return;
                result=snapshot;show(Page.HOSTS);
            });
        });
    }
    private void connect(){
        if(!presented||!ui.activity.hasWindowFocus())return;
        show(Page.CONNECTING);
        final int request=++generation;
        main.postDelayed(timeout,20000);
        try{
            link=peers.link();
            link.connect(selected.address,new RemoteLink.Listener(){
                @Override public void connected(){
                    if(request!=generation||page!=Page.CONNECTING)return;
                    main.removeCallbacks(timeout);
                    if(!active||!ui.activity.hasWindowFocus()){interrupt();return;}
                    panel(Page.LIVE);
                }
                @Override public void failed(String reason){
                    if(request==generation)failure(reason);
                }
            });
        }catch(RuntimeException refused){failure(t("Bluetooth connection failed"));}
    }
    private void panel(Page target){
        x=114;y=141;lastKey=0;action="Press a key";
        started=SystemClock.uptimeMillis();show(target);
    }
    private String hostPrompt(){
        switch(result.state){
            case OLD:return "Remote control needs Android 9 or later. Try the offline guide.";
            case MISSING:return "Bluetooth unavailable. Try the offline guide.";
            case DENIED:return "Allow Nearby devices to list paired computers and connect.";
            case OFF:return "Bluetooth is off. Turn it on in Android settings.";
            case FAILED:return t("Bluetooth connection failed");
            default:return t("No paired devices added")+"\nPair a computer in Android settings.";
        }
    }
    private boolean unsupported(){return result.state==State.OLD||result.state==State.MISSING;}
    private void drawHosts(Canvas c)throws IOException{
        if(result.peers.isEmpty()){
            ui.message(c,t("Select device"),hostPrompt(),0,
                    unsupported()?t("OK"):result.state==State.DENIED?t("Allow"):t("Settings"),t("Back"));
        }else{
            List<String> names=new ArrayList<>();
            for(Peer peer:result.peers)names.add(peer.name);
            names.add(t("New device"));
            ui.list(c,t("Select device"),names,device,t("Select"),t("Back"));
        }
    }
    @Override public void draw(Canvas c)throws IOException{
        switch(page){
            case PROFILES:
                ui.list(c,t("Remote control"),Arrays.asList(t(RemoteProfile.title(0)),t(RemoteProfile.title(1)),
                        t(RemoteProfile.title(2))),profile,t("Select"),t("Help"));break;
            case GUIDE:view.guide(c,profile,row);break;
            case READING:ui.message(c,t("Remote control"),t("Please wait"),0,"",t("Cancel"));break;
            case HOSTS:drawHosts(c);break;
            case CONFIRM:{
                String body=t("Start remote control?")+"\n"+selected.name+"\n"+selected.address+"\n"
                        +t(RemoteProfile.title(profile))+"\nKeys control this device.\n"+(confirmYes?"> "+t("Yes")+"    "+t("No"):t("Yes")+"    > "+t("No"));
                int last=Math.max(0,ui.wrap(body,20,230).size()-9);
                scroll=Math.min(last,scroll);
                ui.message(c,t("Remote control"),body,scroll,scroll==last?t("Yes"):"",t("No"));
                presented=active&&scroll==last;
                return;
            }
            case CONNECTING:ui.message(c,t("Remote control"),t("Connecting remote control")+"\n"+selected.name,0,"",t("Cancel"));break;
            case LIVE:case PRACTICE:view.panel(c,profile,page==Page.LIVE?selected.name:null,x,y,lastKey,action);break;
            case ERROR:ui.message(c,t("Remote control"),error,0,t("OK"),t("Back"));break;
        }
        presented=active;
    }

    private static int move(int index,int key,int length){return (index+length+(key==UP?-1:1))%length;}
    @Override public boolean key(int key,int unicode,int repeat){
        if(!active)return true;
        boolean arrow=key==UP||key==DOWN,ok=key==LSK||key==SELECT;
        if(repeat!=0&&!arrow)return true;
        if(key==END){pause();page=Page.PROFILES;ui.exit();return true;}
        boolean cancel=key==BACK||key==RSK;
        switch(page){
            case PROFILES:
                if(key==BACK){pause();ui.exit();}
                else if(arrow){profile=move(profile,key,3);row=0;}
                else if(key==RSK)show(Page.GUIDE);
                else if(ok)read();
                break;
            case GUIDE:
                if(cancel)show(Page.PROFILES);
                else if(arrow)row=move(row,key,RemoteProfile.keys(profile).length);
                else if(ok)panel(Page.PRACTICE);
                break;
            case HOSTS:
                if(cancel){close();show(Page.PROFILES);}
                else if(arrow&&!result.peers.isEmpty()){
                    device=move(device,key,result.peers.size()+1);presented=false;
                }else if(ok&&presented){
                    if(device<result.peers.size()){
                        selected=result.peers.get(device);show(Page.CONFIRM);
                    }else{
                        boolean request=result.state==State.DENIED,unavailable=unsupported();
                        close();show(Page.PROFILES);
                        if(!unavailable&&!(request?peers.permission():peers.settings()))
                            failure("Open Bluetooth settings on your phone.");
                    }
                }
                break;
            case CONFIRM:
                if(cancel){selected=null;show(Page.HOSTS);}
                else if(arrow){scroll=Math.max(0,scroll+(key==UP?-1:1));presented=false;}
                else if(key==LEFT||key==RIGHT){confirmYes=key==LEFT;presented=false;}
                else if(key==LSK||key==SELECT&&confirmYes)connect();
                else if(key==SELECT&&presented){selected=null;show(Page.HOSTS);}
                break;
            case READING:case CONNECTING:if(cancel)interrupt();break;
            case ERROR:if(cancel||ok)show(Page.PROFILES);break;
            case PRACTICE:case LIVE:if(key==BACK||key==CLEAR)interrupt();break;
        }
        ui.invalidate();return true;
    }
    /** Called with normalized hardware events before ordinary softkey, volume and digit dispatch. */
    public boolean hardware(KeyEvent event){
        if(!active||page!=Page.LIVE&&page!=Page.PRACTICE)return false;
        int code=event.getKeyCode(),repeat=event.getRepeatCount();
        int button=0,dx=0,dy=0,key=0;
        int distance=repeat==0?4:repeat<6?8:repeat<16?14:22;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_UP:dy=-distance;break;
            case KeyEvent.KEYCODE_DPAD_DOWN:dy=distance;break;
            case KeyEvent.KEYCODE_DPAD_LEFT:dx=-distance;break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:dx=distance;break;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:case KeyEvent.KEYCODE_SOFT_LEFT:button=1;break;
            case KeyEvent.KEYCODE_SOFT_RIGHT:button=2;break;
            case KeyEvent.KEYCODE_VOLUME_UP:key=RemoteProfile.VOL_UP;break;
            case KeyEvent.KEYCODE_VOLUME_DOWN:key=RemoteProfile.VOL_DOWN;break;
            case KeyEvent.KEYCODE_STAR:key='*';break;
            case KeyEvent.KEYCODE_POUND:key='#';break;
            default:
                if(code<KeyEvent.KEYCODE_0||code>KeyEvent.KEYCODE_9)return false;
                key='0'+code-KeyEvent.KEYCODE_0;
        }
        if(key>=1000&&!RemoteProfile.mapped(profile,key))return false;
        if(!presented||event.isCanceled()||!event.hasNoModifiers()||event.getAction()!=KeyEvent.ACTION_DOWN
                ||event.getDownTime()<started||repeat!=0&&dx==0&&dy==0)return true;
        if(!ui.activity.hasWindowFocus()){interrupt();return true;}
        boolean live=page==Page.LIVE;
        boolean sent=true;
        lastKey=0;
        if(key!=0){
            if(!RemoteProfile.mapped(profile,key))action="No assignment";
            else{
                action=RemoteProfile.label(profile,key);lastKey=key;
                if(live)sent=RemoteReports.tap(link,profile,key);
            }
        }else{
            x=Math.max(7,Math.min(218,x+dx));y=Math.max(104,Math.min(179,y+dy));
            action=button==1?"Left click":button==2?"Right click":"Move pointer";
            if(live)sent=RemoteReports.pointer(link,button,dx,dy);
        }
        if(!sent&&page==Page.LIVE)failure(t("Bluetooth connection failed"));
        ui.invalidate();
        return true;
    }
}
