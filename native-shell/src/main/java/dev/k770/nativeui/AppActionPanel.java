package dev.k770.nativeui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import android.provider.Settings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Transient shortcuts for one launcher component. Never persist potentially personal labels or IDs. */
final class AppActionPanel implements SonyApp {
    private enum Page { LOADING, HOME, EMPTY, LIST, REVIEW, ERROR }
    private final SonyUi ui;
    private final Runnable exit;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private int generation, row, scroll, lastLine;
    private Page page=Page.LOADING;
    private boolean displayed;
    private String component="", title="", error="";
    private List<AppActions.Item> items=Collections.emptyList();
    private final List<String> labels=new ArrayList<>();

    AppActionPanel(SonyUi ui,Runnable exit){this.ui=ui;this.exit=exit;}
    @Override public String appId(){return "app-actions";}
    @Override public boolean open(String id,Bundle state){return false;}

    void show(NativeAndroidBridge.App app){
        component=app.componentId;
        title=app.label;
        resume();
    }
    boolean matches(String id){return component.equals(id);}

    private void page(Page next){
        page=next;
        displayed=false;
        scroll=lastLine=0;
        ui.invalidate();
    }

    @Override public void pause(){
        generation++;
        if(pending!=null)pending.cancel(true);
        pending=null;
        items=Collections.emptyList();
        labels.clear();
        row=0;
        page=Page.LOADING;
        displayed=false;
    }
    @Override public void destroy(){pause();worker.shutdownNow();}
    @Override public void resume(){
        pause();
        page(Page.LOADING);
        final int request=generation;
        final String target=component;
        pending=worker.submit(()->{
            try{
                List<AppActions.Item> loaded=AppActions.query(ui.activity,target);
                ui.activity.runOnUiThread(()->{
                    if(generation!=request)return;
                    items=loaded;
                    for(AppActions.Item item:items)labels.add(item.label);
                    page(items.isEmpty()?Page.EMPTY:Page.LIST);
                });
            }catch(SecurityException denied){
                ui.activity.runOnUiThread(()->{if(generation==request)page(Page.HOME);});
            }catch(RuntimeException unavailable){
                ui.activity.runOnUiThread(()->{if(generation==request)failure("Could not read app shortcuts.");});
            }
        });
    }
    private void failure(String message){error=message;page(Page.ERROR);}
    private String body(){
        switch(page){
            case HOME:return "Android limits app shortcuts to the Home app. Choose K770 as Home in Android settings, then return here.";
            case EMPTY:return "No shortcuts available for this app.";
            case REVIEW:
                AppActions.Item item=items.get(row);
                return item.label+"\n"+title+"\n"+component.substring(0,component.indexOf('/'))
                        +(item.detail.isEmpty()||item.detail.equals(item.label)?"":"\n\n"+item.detail);
            case ERROR:return error;
            default:return "Loading...";
        }
    }
    String description(){
        return title+", App shortcuts, "+(page==Page.LIST?labels.get(row)+", "+(row+1)+" of "+items.size():body());
    }
    @Override public void draw(Canvas c)throws IOException{
        if(page==Page.LIST)ui.list(c,title,labels,row,"Select","Back");
        else{
            String left=page==Page.REVIEW?"Open":page==Page.HOME?"Settings":
                    page==Page.ERROR||page==Page.EMPTY?"Refresh":"";
            String text=body();
            lastLine=Math.max(0,ui.wrap(text,20,230).size()-9);
            ui.message(c,page==Page.REVIEW?"App shortcut":title,text,scroll,left,"Back");
        }
        displayed=true;
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==END)return false;
        if(key==UP||key==DOWN){
            int delta=key==DOWN?1:-1;
            if(page==Page.LIST){
                row=Math.floorMod(row+delta,items.size());
                displayed=false;
            }else scroll=Math.max(0,Math.min(lastLine,scroll+delta));
            return true;
        }
        if(repeat!=0)return true;
        if(key==BACK||key==CLEAR||key==LEFT||key==RSK){
            if(page==Page.REVIEW)page(Page.LIST);
            else exit.run();
            return true;
        }
        if(!displayed||!ui.activity.hasWindowFocus())return true;
        if(page==Page.LIST&&(key==RIGHT||key==SELECT||key==LSK)){
            page(Page.REVIEW);
            return true;
        }
        if(key!=LSK&&key!=SELECT)return true;
        switch(page){
            case REVIEW:
                if(AppActions.start(ui.activity,component,items.get(row))){
                    dev.k770.nativeui.activity.RecentApps.record(ui.activity,component);
                    exit.run();
                }else failure("Shortcut changed or is no longer available.");
                break;
            case HOME:
                try{ui.activity.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}
                catch(ActivityNotFoundException|SecurityException ex){failure("Home settings unavailable.");}
                break;
            case ERROR:case EMPTY:resume();break;
            default:break;
        }
        return true;
    }
}
