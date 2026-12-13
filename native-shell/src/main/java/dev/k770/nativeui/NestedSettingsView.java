package dev.k770.nativeui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.io.IOException;
import java.util.List;

/** Iconless Settings lists. Geometry from native-offline-settings/third/081-voice-control. */
final class NestedSettingsView {
    private static final int TOP=64, PITCH=31, ROWS=7, LEFT=4, BAR_RIGHT=215;

    private NestedSettingsView() {}

    static boolean supports(NativeNavigation nav) {
        OriginalMenu.Menu menu=nav.currentMenu();
        if(menu==null||menu.id()==null)return false;
        switch(menu.id()) {
            case "Menu_VoiceControl_Id":
            case "Calls_ManageCalls_Id":
            case "Menu_Calls_ManageCalls_CallBarring_Id":
            case "Menu_Calls_ManageCalls_ClosedGroups_Id":
            case "Menu_DivertCalls_Id":
            case "Menu_DivertCalls_SpeachCalls_Id":
            case "Menu_DivertCalls_VideoCalls_Id":
                return true;
            default:
                return false;
        }
    }

    static boolean info(NativeNavigation nav) {
        if(!supports(nav)||nav.selectedEntry()==null)return false;
        for(OriginalMenu.Label label:nav.selectedEntry().labels())
            if("helptext".equals(label.type()))return true;
        return false;
    }

    private static boolean disabled(OriginalMenu.Entry entry,boolean emptyVoice) {
        return emptyVoice&&entry!=null&&"VoiceControl_EraseAll_Id".equals(entry.id());
    }

    static boolean disabled(NativeNavigation nav,boolean emptyVoice) {
        return disabled(nav.selectedEntry(),emptyVoice);
    }

    static void draw(Canvas target,NativeNavigation nav,NativeLauncherView view,
                     MenuMotion animator,boolean emptyVoice)throws IOException {
        view.chrome.drawMenuTitle(target,view.title());
        List<OriginalMenu.Entry> entries=nav.entries();
        int selected=nav.selectedIndex(),first=Math.max(0,selected-ROWS+1);
        int visible=Math.min(ROWS,entries.size()-first),focus=TOP+(selected-first)*PITCH;
        MenuMotion.Rows fx=animator!=null&&animator.enabled()?animator.list:null;
        if(fx!=null)fx.sample(nav.currentMenu(),0,1,focus,visible);
        Paint pixels=view.pixels,text=view.text;
        int saved=target.save();
        try {
            target.clipRect(0,62,240,NativeChrome.SOFTKEY_TOP);
            if(selected>=0) {
                int y=fx==null?focus:fx.y;
                pixels.setAlpha(fx==null?255:fx.alpha(selected-first));
                target.drawBitmap(view.artwork.themeImage("Highlight_small_image"),null,
                        new Rect(15,y,BAR_RIGHT,y+32),pixels);
                pixels.setAlpha(255);
            }
            text.setTextSize(25);
            text.setTextAlign(Paint.Align.LEFT);
            text.clearShadowLayer();
            int normal=view.artwork.color("Text"),highlight=view.artwork.color("Highlight_text");
            for(int row=0;row<visible;row++) {
                int alpha=fx==null?255:fx.alpha(row);
                if(alpha==0)continue;
                int index=first+row,y=TOP+row*PITCH-(fx==null?0:fx.rise(row));
                OriginalMenu.Entry entry=entries.get(index);
                String label=view.entryName(entry);
                boolean active=index==selected;
                int ink=active?highlight:normal;
                if(disabled(entry,emptyVoice)) {
                    // LCD 081: approximately half opacity over the wallpaper with 3/4 white ink.
                    if(!active)ink=(ink&0xffffff)-((ink&0xfcfcfc)>>>2);
                    alpha/=2;
                }
                text.setColor(ink);
                text.setAlpha(alpha);
                int right=active&&fx!=null?BAR_RIGHT:231;
                int pan=active&&fx!=null?fx.pan(index,label,text.measureText(label)+LEFT-right):0;
                int clip=target.save();
                try {
                    target.clipRect(LEFT,y,right,y+32);
                    target.drawText(label,LEFT-pan,y+24,text);
                } finally { target.restoreToCount(clip); }
            }
            if(entries.size()>ROWS) {
                int height=Math.max(9,224*ROWS/entries.size());
                int y=65+first*(224-height)/(entries.size()-ROWS);
                pixels.setColor(view.artwork.color("Scrollbar_slider"));
                target.drawRect(232,y,239,y+height,pixels);
            } else if(visible>0&&visible<ROWS) {
                int line=fx==null?226:fx.dividerY();
                if(line>=0) {
                    int y=80+visible*PITCH+line-226;
                    pixels.setColor(normal);
                    target.drawRect(57,y,175,y+1,pixels);
                }
            }
        } finally {
            pixels.setAlpha(255);
            text.setAlpha(255);
            target.restoreToCount(saved);
        }
        view.chrome.drawSoftkeys(target,view.original("Select"),null,info(nav)?view.original("Info"):null);
    }
}
