package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

public final class NestedSettingsTest {
    private static final String VOICE="Menu_VoiceControl_Id", MANAGE="Calls_ManageCalls_Id";
    private static final List<String> MENUS=Arrays.asList(VOICE,MANAGE,
            "Menu_Calls_ManageCalls_CallBarring_Id","Menu_Calls_ManageCalls_ClosedGroups_Id",
            "Menu_DivertCalls_Id","Menu_DivertCalls_SpeachCalls_Id","Menu_DivertCalls_VideoCalls_Id");
    private static final List<String> HELP=Arrays.asList("VoiceControl_VoiceDial_Id",
            "VoiceControl_AnswerCalls_Id","VoiceControl_CallerIdPlayBack_Id","VoiceControl_MagicWord_Id",
            "UINW_SS_CALL_WAITING","UINW_SS_BARRING","UICUG_CLOSED_GROUPS");
    private final OriginalMenu menu;
    private final NativeNavigation nav;
    private final NativeLauncherView view;

    private NestedSettingsTest(Path sony,byte[] source)throws Exception {
        menu=OriginalMenu.parse(source);
        nav=new NativeNavigation(menu);
        view=new NativeLauncherView(sony,nav);
    }

    private void open(String id) {
        assert nav.focusEntry(menu.uniqueMenu(id).entries().get(0).xml.path):id;
        assert NestedSettingsView.supports(nav);
    }

    private Canvas draw(boolean empty,MenuMotion animator)throws Exception {
        Canvas c=new Canvas();
        NestedSettingsView.draw(c,nav,view,animator,empty);
        c.finish();
        assert view.heading.equals(view.title())&&!view.heading.isEmpty();
        assert (view.pixels.color>>>24)==255&&(view.text.color>>>24)==255;
        if(animator==null) {
            int y=64+Math.min(6,nav.selectedIndex())*31;
            assert c.lcd.getRGB(200,y+3)!=0xff000000;
            assert c.lcd.getRGB(14,y+3)==0xff000000&&c.lcd.getRGB(215,y+3)==0xff000000;
        }
        assert c.keys.equals(view.original("Select")+"/"+(HELP.contains(nav.selectedEntry().id())
                ?view.original("Info"):null)):c.keys;
        return c;
    }

    private static void divider(BufferedImage lcd,int y) {
        for(int x=0;x<240;x++)
            assert (lcd.getRGB(x,y)==0xffffffff)==(x>=57&&x<175):x+" "+y;
    }

    private void menus()throws Exception {
        assert !NestedSettingsView.supports(nav)&&!NestedSettingsView.info(nav);
        nav.openMain();
        assert !NestedSettingsView.supports(nav);
        assert nav.focusEntry(menu.uniqueMenu("Menu_Security_Id").entries().get(0).xml.path);
        assert !NestedSettingsView.supports(nav)&&!NestedSettingsView.info(nav);
        int frames=0,help=0;
        for(String id:MENUS) {
            open(id);
            int count=nav.entries().size();
            for(int i=0;i<count;i++) {
                nav.selectIndex(i);
                OriginalMenu.Entry entry=nav.selectedEntry();
                assert entry.icons().isEmpty();
                assert NestedSettingsView.info(nav)==HELP.contains(entry.id());
                if(NestedSettingsView.info(nav))help++;
                assert NestedSettingsView.disabled(nav,true)==entry.id().equals("VoiceControl_EraseAll_Id");
                assert !NestedSettingsView.disabled(nav,false);
                Canvas c=draw(true,null);
                assert c.text.size()==count;
                for(int r=0;r<count;r++)assert c.text.get(r).equals(view.entryName(nav.entries().get(r)));
                if(count<7)divider(c.lcd,80+31*count);
                if(i==0) {
                    if(id.equals(VOICE))assert c.text.equals(Arrays.asList("Voice dialling","Voice answer",
                            "Play caller name","Magic word","Delete all")):c.text;
                    if(id.equals(MANAGE))assert c.text.equals(Arrays.asList("Call waiting","Accept calls",
                            "Restrict calls","Closed groups")):c.text;
                }
                frames++;
            }
        }
        assert help==7;
        System.out.println("PASS "+frames+" selections across seven nested menus, seven help labels");
    }

    private static int brightest(BufferedImage image,int top) {
        int max=0;
        for(int y=top;y<top+31;y++)for(int x=4;x<110;x++)max=Math.max(max,image.getRGB(x,y)&255);
        return max;
    }

    private void motion()throws Exception {
        open(VOICE);
        assert brightest(draw(true,null).lcd,188)==96;
        assert brightest(draw(false,null).lcd,188)==255;
        MenuMotion motion=new MenuMotion();
        motion.begin(0);
        assert draw(true,motion).text.size()==1;
        motion.begin(500);
        Canvas settled=draw(true,motion);
        assert settled.text.size()==5;
        divider(settled.lcd,235);
        nav.selectIndex(1);
        motion.begin(600);draw(true,motion);
        motion.begin(695);draw(true,motion);
        assert motion.list.y>64&&motion.list.y<95&&motion.animating();
        motion.begin(800);draw(true,motion);
        assert motion.list.y==95;
        int overflow=0;
        for(String tag:Arrays.asList("ar","az","en","ru","tr","uk")) {
            view.locale(tag);
            for(String id:MENUS) {
                open(id);
                for(int i=0;i<nav.entries().size();i++) {
                    nav.selectIndex(i);
                    String label=view.entryName(nav.selectedEntry());
                    int extra=(int)Math.ceil(view.text.measureText(label))-211;
                    if(extra<=0)continue;
                    motion.reset();
                    motion.begin(0);draw(false,motion);
                    motion.begin(600);Canvas start=draw(false,motion);
                    // Lower rows start their pan clock on the first frame with nonzero alpha.
                    motion.begin(1600+extra*20L);Canvas end=draw(false,motion);
                    int changed=0,y=64+31*i;
                    for(int x=0;x<240;x++)for(int dy=0;dy<31;dy++) {
                        if(start.lcd.getRGB(x,y+dy)==end.lcd.getRGB(x,y+dy))continue;
                        assert x>=4&&x<215;
                        changed++;
                    }
                    assert changed>0:tag+" "+label;
                    overflow++;
                }
            }
        }
        assert overflow>0;
        System.out.println("PASS empty/filled Delete all, reveal, focus travel, "+overflow+" overflows in six packs");
    }

    private static void originals(Path third)throws Exception {
        BufferedImage voice=ImageIO.read(third.resolve("081-voice-control.png").toFile());
        BufferedImage security=ImageIO.read(third.resolve("050-security.png").toFile());
        BufferedImage manage=ImageIO.read(third.resolve("../../native-offline-exhaustive/settings-deep-b/step-533.png").toFile());
        divider(voice,235);
        divider(manage,204);
        for(int y=63;y<=96;y++)for(int x=160;x<=217;x++) {
            int rgb=voice.getRGB(x,y);
            boolean bright=((rgb>>>8)&255)>201;
            if(x<213&&y!=64)assert bright==(y>=65&&y<=95):x+" "+y;
            if(x>=215)assert !bright;
        }
        int samples=0,error=0;
        for(int y=195;y<=211;y++)for(int x=4;x<107;x++) {
            int fg=voice.getRGB(x,y),bg=security.getRGB(x,y);
            if(((fg>>>8)&255)<141)continue;
            for(int shift=0;shift<=16;shift+=8) {
                error+=Math.abs(((fg>>>shift)&255)-(((bg>>>shift)&255)+192)/2);
                samples++;
            }
        }
        assert samples>1000&&error<5*samples:error+" / "+samples;
        System.out.println("PASS original bar, dividers and dim ink, mean channel error "+(double)error/samples);
    }

    public static void main(String[] args)throws Exception {
        Path sony=Paths.get(args[0]);
        byte[] source=Files.readAllBytes(sony.resolve("fs/tpa/preset/system/menu/menu.ml"));
        NestedSettingsTest test=new NestedSettingsTest(sony,source);
        test.menus();
        test.motion();
        if(args.length>1)originals(Paths.get(args[1]));
        // All seven real menus fit. Add three duplicate rows only in this in-memory fixture.
        String first=test.menu.uniqueMenu(VOICE).entries().get(0).xml.xml();
        String xml=new String(source,StandardCharsets.UTF_8);
        int at=xml.indexOf("<element id=\"VoiceControl_VoiceDial_Id\"");
        NestedSettingsTest longer=new NestedSettingsTest(sony,(xml.substring(0,at)+first+first+first+
                xml.substring(at)).getBytes(StandardCharsets.UTF_8));
        longer.open(VOICE);
        Canvas top=longer.draw(true,null);
        longer.nav.selectIndex(7);
        Canvas bottom=longer.draw(true,null);
        assert top.text.size()==7&&bottom.text.size()==7&&bottom.text.get(6).equals("Delete all");
        assert top.lcd.getRGB(233,65)!=bottom.lcd.getRGB(233,65);
        assert top.lcd.getRGB(233,288)!=bottom.lcd.getRGB(233,288);
        System.out.println("PASS synthetic eight-row scroll");
    }
}
