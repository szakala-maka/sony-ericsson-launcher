package dev.k770.nativeui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import dev.k770.nativeui.display.ThemeSkin;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Passive previews. No app is opened and the host navigation stack is untouched. */
public final class ThemePreview {
    public enum Screen { STANDBY, MENU, DISPLAY, MESSAGE, MORE, EXIT }
    private final NativeLauncherActivity host;
    private final NativeLauncherView view;
    private final NativeNavigation menu, display;
    private final SonyUi sample;
    private final SonyEditor body=new SonyEditor("Sony Ericsson",false);
    private final List<String> options=Arrays.asList("Add symbol","Add item","To picture msg",
            "Writing options","Copy & paste","Info");

    public ThemePreview(NativeLauncherActivity host) {
        this.host=host;
        view=host.originalView;
        menu=host.newShortcutPicker();
        menu.openMain();
        display=host.newShortcutPicker();
        for(NativeNavigation.ProfileDecision entry:display.profileDecisions()){
            if("Display_SetTheme_Id".equals(entry.entryId)&&display.focusEntry(entry.entryPath))break;
        }
        // Keep scaled popup images local to this candidate. No callbacks to the live editor.
        sample=new SonyUi(host,view.artwork,view.chrome,()->{},()->{},(id,args)->{});
        body.sentenceCase=true;
    }

    public void draw(Canvas canvas,ThemeSkin candidate,Screen screen,String name,long elapsed,long now)throws IOException {
        if(candidate!=null)candidate.advance(elapsed);
        view.artwork.preview(candidate,canvas,c->{
            c.drawColor(Color.BLACK,PorterDuff.Mode.SRC);
            if(screen==Screen.STANDBY){
                view.artwork.drawBackground(c,true,elapsed);
                view.chrome.drawStatus(c,true,now);
                view.drawHome(c,now);
                return;
            }
            boolean flash=screen==Screen.MENU&&candidate!=null&&candidate.desktop!=null;
            if(flash)candidate.desktop.draw(c,elapsed,menu.selectedIndex());
            else if(screen==Screen.MENU)view.artwork.drawBackground(c,false,elapsed);
            else sample.background(c);
            view.artwork.overlay(c,"Softkey_image",0,290);
            view.chrome.drawStatus(c,false,now);
            if(screen==Screen.MENU){
                view.drawDesktop(c,menu,flash);
                view.chrome.drawSoftkeys(c,"Select",null,null);
            }else if(screen==Screen.DISPLAY){
                if(!host.tabs.isTabPage(display))throw new IOException("Missing Display menu");
                host.tabs.draw(c,display,name);
            }else{
                sample.messageEditor(c,body,"Continue","More");
                if(screen==Screen.MORE)sample.messageMore(c,options,0,"Select","");
                if(screen==Screen.EXIT)sample.messageExit(c,0,"Select","");
            }
        });
    }
}
