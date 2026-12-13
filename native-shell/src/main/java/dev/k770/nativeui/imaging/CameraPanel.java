package dev.k770.nativeui.imaging;

import android.Manifest;
import android.content.SharedPreferences;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.imaging.CameraOption.*;

/** Key-driven finder. Only a fresh shutter press can arm the timer or start recording. */
final class CameraPanel implements CameraSession.Listener {
    interface Host {
        boolean allowed(String permission);
        void request(String permission);
        void open(CameraConfig config);
        void close();
        void update(CameraConfig config);
        void focus();
        void capture();
        void startVideo();
        void stopVideo();
        void review(Uri uri,boolean video);
        boolean action(CameraOption option,Uri uri,boolean video);
        void invalidate();
        void exit();
    }

    private enum Page { FINDER, SETTINGS, CHOOSE, HELP, REVIEW, ACTIONS }
    private enum Phase { CLOSED, OPENING, LIVE, TIMER, CAPTURING, STARTING, RECORDING, SAVING }
    private final Host host;
    private final SharedPreferences prefs;
    private final boolean mms;
    private final SonyUi ui;
    private final CameraLabels labels;
    private final CameraView view;
    private CameraConfig config;
    private CameraConfig.Caps caps=new CameraConfig.Caps();
    private Page page=Page.FINDER;
    private Phase phase=Phase.CLOSED;
    private List<CameraOption> rows;
    private List<Choice> choices;
    private CameraOption option;
    private int row,choice;
    private boolean active;
    private long deadline,started;
    private String status="";
    private Uri saved;
    private Bitmap thumbnail;

    CameraPanel(SonyUi ui,Host host,SharedPreferences prefs,boolean mms){
        this.ui=ui;this.host=host;this.prefs=prefs;this.mms=mms;
        labels=new CameraLabels(ui);view=new CameraView(ui);
        config=CameraConfig.load(prefs);
        if(mms)config.size=0;
    }
    private String t(String key){return labels.text(key);}
    boolean live(){return page==Page.FINDER&&phase!=Phase.CLOSED&&phase!=Phase.OPENING;}
    boolean ticking(){return phase==Phase.TIMER||phase==Phase.RECORDING;}
    Uri result(){return saved;}
    boolean video(){return config.video;}
    void resume(){
        if(active)return;
        active=true;
        if(saved==null)open();
        else host.invalidate();
    }
    void pause(){
        active=false;phase=Phase.CLOSED;config.audio=false;deadline=0;
        page=saved==null?Page.FINDER:Page.REVIEW;
        host.close();
    }
    private void open(){
        saved=null;thumbnail=null;page=Page.FINDER;phase=Phase.CLOSED;
        host.close();
        if(active&&host.allowed(Manifest.permission.CAMERA)){
            phase=Phase.OPENING;status=t("Camera");
            host.open(config.copy());
        }else status="Allow camera access to use the viewfinder";
        host.invalidate();
    }
    void permissionResult(){
        // Never replay the operation that requested permission.
        if(active&&saved==null&&phase==Phase.CLOSED&&host.allowed(Manifest.permission.CAMERA))open();
    }
    @Override public void ready(CameraConfig.Caps available){
        if(!active||phase!=Phase.OPENING)return;
        caps=available;config.constrain(caps);
        phase=Phase.LIVE;status="";host.invalidate();
    }
    @Override public void failed(String reason){
        if(!active||saved!=null)return;
        phase=Phase.CLOSED;page=Page.FINDER;host.close();
        config.audio=false;config.video=false;config.front=false;config.videoSize=0;
        status=reason;host.invalidate();
    }
    @Override public void recording(){
        if(!active||phase!=Phase.STARTING)return;
        phase=Phase.RECORDING;started=SystemClock.elapsedRealtime();status="";host.invalidate();
    }
    @Override public void stopped(){
        if(!active||(phase!=Phase.RECORDING&&phase!=Phase.STARTING))return;
        phase=Phase.SAVING;status=t("Saving");host.invalidate();
    }
    @Override public void saved(Uri uri){
        if(!active||(phase!=Phase.CAPTURING&&phase!=Phase.SAVING))return;
        restore(uri,config.video);
    }
    void restore(Uri uri,boolean video){
        if(uri==null||!"content".equals(uri.getScheme())||(video&&mms))return;
        phase=Phase.CLOSED;page=Page.REVIEW;host.close();
        config.audio=false;config.video=video;saved=uri;thumbnail=null;
        status=t("Saved");host.review(uri,video);host.invalidate();
    }
    void preview(Uri uri,Bitmap bitmap){
        if(!uri.equals(saved))return;
        thumbnail=bitmap;
        if(bitmap==null)status="Preview unavailable";
        host.invalidate();
    }
    void tick(long now){
        if(!active)return;
        if(phase==Phase.TIMER&&now>=deadline)shoot();
        if(ticking())host.invalidate();
    }
    private void shoot(){
        if(!host.allowed(Manifest.permission.CAMERA)){open();return;}
        if(Build.VERSION.SDK_INT<29&&!host.allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE)){
            phase=Phase.LIVE;host.request(Manifest.permission.WRITE_EXTERNAL_STORAGE);return;
        }
        if(config.video){
            if(config.audio&&!host.allowed(Manifest.permission.RECORD_AUDIO)){
                config.audio=false;status="Microphone off";apply();return;
            }
            phase=Phase.STARTING;status=t("Record");host.update(config.copy());host.startVideo();
        }else{
            phase=Phase.CAPTURING;status=t("Saving");host.capture();
        }
        host.invalidate();
    }
    private void apply(){
        config.constrain(caps);
        if(!mms)config.save(prefs);
        host.update(config.copy());host.invalidate();
    }
    private void choose(CameraOption item){
        option=item;choices=item.choices(caps);choice=0;
        for(int i=0;i<choices.size();i++)if(choices.get(i).value==item.value(config))choice=i;
        page=Page.CHOOSE;
    }
    private void selectChoice(){
        int value=choices.get(choice).value;
        page=Page.FINDER;
        if(option==RESET){
            if(value==0)return;
            config=new CameraConfig();
            if(mms)config.size=0;else config.save(prefs);
            open();return;
        }
        option.apply(config,value);
        if(option==SIZE||option==VIDEO_SIZE){if(!mms)config.save(prefs);open();}
        else apply();
    }
    private void activate(CameraOption item){
        page=Page.FINDER;status="";
        switch(item){
            case MODE:config.video=!config.video;config.audio=false;config.flash=0;open();break;
            case LENS:config.front=!config.front;config.zoom=1;config.flash=0;open();break;
            case MIC:
                if(!config.audio&&!host.allowed(Manifest.permission.RECORD_AUDIO)){
                    host.request(Manifest.permission.RECORD_AUDIO);return;
                }
                config.audio=!config.audio;apply();break;
            case GRID:config.grid=!config.grid;apply();break;
            case FOCUS:host.focus();break;
            case HELP:page=Page.HELP;break;
            case ALBUM:if(!host.action(ALBUM,null,config.video))status="Gallery unavailable";break;
            default:choose(item);break;
        }
    }
    private void shortcut(CameraOption item){
        if(menu(config,caps,true,mms).contains(item))activate(item);
        else status="Unavailable";
    }
    private void reviewAction(CameraOption item){
        page=Page.REVIEW;
        if(item==NEW){open();return;}
        if(!host.action(item,saved,config.video))status="Unavailable";
    }
    private CameraOption primary(){return mms?USE:config.video?PLAY:EDIT;}
    private void help(Canvas c)throws IOException{
        List<String> keys=new ArrayList<>(),actions=new ArrayList<>();
        if(!mms){keys.add("Up / Down");actions.add(t("Camera")+" / "+t("Video"));}
        keys.add("Left / Right");actions.add(t("Brightness"));
        keys.add("Vol, 7 / 9");actions.add(t("Zoom"));
        keys.add("1");actions.add(t(config.video?"Video size":"Picture size"));
        if(!config.video){keys.add("2");actions.add(t("Self-timer"));}
        keys.add("3");actions.add(t("Effects"));
        keys.add("4");actions.add(t("Focus"));
        keys.add("5");actions.add(t("Switch camera"));
        if(!config.video){keys.add("*");actions.add(t("Flash"));}
        keys.add("#");actions.add(t("Grid"));
        view.shortcuts(c,t("Shortcuts"),keys,actions,t("Back"));
    }
    boolean key(int key,int unicode,int repeat){
        if(!active)return true;
        if(repeat>0&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT&&unicode!='7'&&unicode!='9')return true;
        if(key==END){host.exit();return true;}
        boolean select=key==SELECT||key==LSK,back=key==BACK||key==CLEAR;
        int direction=key==UP?-1:key==DOWN?1:0;
        if(page==Page.REVIEW){
            if(back){if(mms)host.exit();else open();}
            else if(select)reviewAction(primary());
            else if(key==RSK){
                rows=mms?Arrays.asList(USE,NEW):Arrays.asList(primary(),SEND,NEW);
                page=Page.ACTIONS;row=0;
            }
        }else if(page==Page.HELP){
            if(back||key==RSK||select)page=Page.FINDER;
        }else if(page==Page.CHOOSE){
            if(back||key==RSK)page=Page.FINDER;
            else if(select)selectChoice();
            else choice=Math.floorMod(choice+direction,choices.size());
        }else if(page==Page.SETTINGS||page==Page.ACTIONS){
            if(back||key==RSK)page=page==Page.ACTIONS?Page.REVIEW:Page.FINDER;
            else if(select){if(page==Page.ACTIONS)reviewAction(rows.get(row));else activate(rows.get(row));}
            else row=Math.floorMod(row+direction,rows.size());
        }else if(phase==Phase.RECORDING){
            if(select||back){phase=Phase.SAVING;status=t("Saving");host.stopVideo();}
        }else if(phase==Phase.TIMER){
            if(back||key==RSK){phase=Phase.LIVE;deadline=0;}
        }else if(back)host.exit();
        else if(phase==Phase.CLOSED||phase==Phase.LIVE){
            if(key==RSK){
                page=Page.SETTINGS;rows=menu(config,caps,phase==Phase.LIVE,mms);row=0;
            }else if(unicode=='0')activate(HELP);
            else if(phase==Phase.CLOSED){
                if(select){if(host.allowed(Manifest.permission.CAMERA))open();else host.request(Manifest.permission.CAMERA);}
            }else if(select){
                if(!config.video&&config.timer>0){
                    status="";phase=Phase.TIMER;deadline=SystemClock.elapsedRealtime()+config.timer*1000L;
                }else shoot();
            }else{
                status="";
                if(direction!=0){if(repeat==0)shortcut(MODE);}
                else if(key==LEFT||key==RIGHT){config.exposure+=key==LEFT?-1:1;apply();}
                else switch(unicode){
                    case '1':shortcut(config.video?VIDEO_SIZE:SIZE);break;
                    case '2':shortcut(TIMER);break;
                    case '3':shortcut(EFFECT);break;
                    case '4':shortcut(FOCUS);break;
                    case '5':shortcut(LENS);break;
                    case '7':case '9':config.zoom+=unicode=='7'?-.25f:.25f;apply();break;
                    case '*':if(!config.video&&caps.flash){config.flash=(config.flash+1)%3;apply();}break;
                    case '#':shortcut(GRID);break;
                }
            }
        }
        host.invalidate();return true;
    }
    void draw(Canvas c)throws IOException{
        if(page==Page.REVIEW){
            ui.title(c,status);
            if(thumbnail!=null){
                float scale=Math.min(240f/thumbnail.getWidth(),227f/thumbnail.getHeight());
                float w=thumbnail.getWidth()*scale/2,h=thumbnail.getHeight()*scale/2;
                c.drawBitmap(thumbnail,null,new RectF(120-w,176.5f-h,120+w,176.5f+h),new Paint(Paint.FILTER_BITMAP_FLAG));
            }
            ui.softkeys(c,t(primary().label),t("More"));return;
        }
        if(page==Page.HELP){help(c);return;}
        if(page!=Page.FINDER){
            List<String> names=new ArrayList<>();
            boolean child=page==Page.CHOOSE;
            String title=child?(option==RESET?"Reset settings?":option.label):page==Page.ACTIONS?"More":"Settings";
            if(child)for(Choice item:choices)names.add(t(item.label));
            else for(CameraOption item:rows){
                String label=t(item.name(config));
                if(item==MIC)label=t(config.audio?"Turn off mic.":"Turn on mic.");
                if(item==GRID)label+="  "+t(config.grid?"On":"Off");
                names.add(label);
            }
            view.menu(c,t(title),names,child?choice:row,t("Select"),t("Back"));return;
        }
        long now=SystemClock.elapsedRealtime();
        String left="",right="";
        switch(phase){
            case CLOSED:left=host.allowed(Manifest.permission.CAMERA)?"Retry":"Allow";right="Settings";break;
            case LIVE:left=config.video?"Record":"Capture";right="Settings";break;
            case TIMER:right="Cancel";break;
            case RECORDING:left="Stop";break;
            default:break;
        }
        view.finder(c,config,caps,live(),phase==Phase.RECORDING,now-started,
                phase==Phase.TIMER?Math.max(1,(int)((deadline-now+999)/1000)):0,status,t(left),t(right));
    }
}
