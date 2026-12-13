package dev.k770.nativeui.imaging;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

import static android.hardware.camera2.CameraMetadata.*;

public final class CameraViewTest {
    private static final int PREVIEW=0xff4d6961;
    private static final BufferedImage sheet=new BufferedImage(4*244,2*266,BufferedImage.TYPE_INT_RGB);
    private final SonyUi ui;
    private final CameraView view;
    private final CameraConfig cfg=new CameraConfig();
    private final CameraConfig.Caps caps=new CameraConfig.Caps();

    private CameraViewTest(String source)throws Exception{
        ui=new SonyUi(Paths.get(source));
        view=new CameraView(ui);
    }

    private Canvas frame(){
        Canvas c=new Canvas();
        Paint paint=new Paint();
        paint.setColor(PREVIEW);
        c.drawRect(0,0,240,320,paint);
        return c;
    }

    private void verify(Canvas c,int index,String keys){
        assert keys.equals(c.keys):c.keys;
        for(int y=0;y<320;y++)if(y<28||y>=290)for(int x=0;x<240;x++){
            assert c.lcd.getRGB(x,y)==PREVIEW:"chrome overwritten";
            c.lcd.setRGB(x,y,0);
        }
        c.finish();
        if(index>=0){
            Graphics2D g=sheet.createGraphics();
            g.drawImage(c.lcd.getSubimage(0,28,240,262),2+244*(index%4),2+266*(index/4),null);
            g.dispose();
        }
    }

    private void original(Canvas c,int id,int left,int top)throws Exception{
        BufferedImage icon=ui.icon(id).image;
        int n=0;
        for(int y=0;y<icon.getHeight();y++)for(int x=0;x<icon.getWidth();x++){
            int p=icon.getRGB(x,y);
            if((p>>>24)!=255)continue;
            assert p==c.lcd.getRGB(left+x,top+y):id+" overwritten at "+x+","+y;
            n++;
        }
        assert n>35;
    }

    private void photo()throws Exception{
        Canvas c=frame();
        view.finder(c,cfg,caps,true,false,0,0,"","Capture","More");
        verify(c,0,"Capture/More");
        original(c,60372,2,29);
        original(c,60412,188,33);
        original(c,60349,110,149);
        assert c.text.containsAll(Arrays.asList("1.0x","Main","0"));
        for(int y=60;y<260;y++)for(int x=0;x<240;x++)
            if(x<110||x>=130||y<149||y>=169)assert c.lcd.getRGB(x,y)==PREVIEW;
        assert !c.text.contains("7")&&!c.icons.contains(58884);
        caps.focus=caps.flash=true;
        caps.maxZoom=4;caps.minExposure=-6;caps.maxExposure=6;
        caps.width=1024;caps.height=768;
        cfg.size=1;cfg.zoom=2.25f;cfg.exposure=3;cfg.grid=true;cfg.flash=1;
        cfg.timer=10;cfg.whiteBalance=CONTROL_AWB_MODE_DAYLIGHT;
        c=frame();
        view.finder(c,cfg,caps,true,false,0,0,"Focus","Capture","More");
        verify(c,1,"Capture/More");
        original(c,60347,103,142);
        assert c.icons.containsAll(Arrays.asList(60407,60425,60341,60429,58884));
        original(c,58884,157,265);
        original(c,58885,228,265);
        assert !c.icons.contains(60346);
        assert c.text.containsAll(Arrays.asList("A","7","9","2.25x","+3","1024x768","Focus"));
        assert c.lcd.getRGB(80,100)!=PREVIEW&&c.lcd.getRGB(81,100)==PREVIEW;
        cfg.size=0;cfg.flash=0;cfg.exposure=-2;cfg.grid=false;
        c=frame();
        view.finder(c,cfg,caps,true,false,0,2,"","Cancel","");
        verify(c,2,"Cancel/");
        assert c.icons.containsAll(Arrays.asList(60416,60339))&&!c.icons.contains(60347);
        assert c.text.containsAll(Arrays.asList("2","-2"));
        assert c.lcd.getRGB(120,159)!=PREVIEW;
    }

    private void video()throws Exception{
        cfg.front=cfg.video=true;
        cfg.zoom=1;cfg.exposure=0;
        caps.width=1280;caps.height=720;
        for(boolean mic:new boolean[]{false,true}){
            cfg.audio=mic;
            Canvas c=frame();
            view.finder(c,cfg,caps,true,true,3723999,0,"","Stop","Back");
            verify(c,mic?4:3,"Stop/Back");
            original(c,60364,2,29);
            original(c,mic?58895:60428,mic?161:177,32);
            assert c.text.containsAll(Arrays.asList("REC","01:02:03",mic?"On":"Off","Front"));
            assert !c.icons.contains(60339)&&!c.icons.contains(60416)&&!c.icons.contains(60425);
            assert !c.text.contains("7")&&!c.icons.contains(58884);
        }
        Canvas c=frame();
        view.finder(c,cfg,caps,true,false,999999,0,"","Record","More");
        verify(c,-1,"Record/More");
        assert !c.text.contains("REC")&&c.text.contains("00:00:00");
    }

    private void panels()throws Exception{
        Canvas c=frame();
        view.finder(c,cfg,caps,false,false,0,0,"Camera permission required","Allow","Back");
        verify(c,5,"Allow/Back");
        original(c,60420,70,55);
        original(c,60418,18,128);
        assert String.join(" ",c.text).equals("Camera permission required");
        c=frame();
        view.finder(c,cfg,caps,false,false,0,0,"","Back","");
        assert c.text.contains("Please wait");
        verify(c,-1,"Back/");
        c=frame();
        String help="Zoom\nVolume or 7 / 9\nBrightness\nLeft and right\nTake picture\nCentre key\nPhoto / Video\nUp and down";
        view.finder(c,cfg,caps,false,false,0,0,help,"OK","");
        verify(c,6,"OK/");
        assert help.equals(String.join("\n",c.text));
        List<String> options=Arrays.asList("Mode","Camera","Quality","Flash","Effects","White balance",
                "Switch to still camera and return to the viewfinder","Camera album","Shortcuts","Reset");
        c=frame();
        view.menu(c,"Settings",options,6,"Select","Back");
        verify(c,7,"Select/Back");
        assert !c.text.contains("Mode")&&c.text.contains("Shortcuts");
        assert String.join(" ",c.text).contains(options.get(6)):c.text;
        original(c,60355,2,62+3*38);
        c=frame();
        view.menu(c,"Settings",options,9,"Select","Back");
        verify(c,-1,"Select/Back");
        assert c.text.contains("Reset")&&c.lcd.getRGB(235,288)==0xff00dfff;
    }

    public static void main(String[] args)throws Exception{
        CameraViewTest test=new CameraViewTest(args[0]);
        assert test.ui.slot(650).contains("focus is set when the dot and frame are green");
        assert test.ui.slot(7324).contains("navigation keys left/right");
        assert test.ui.slot(7341).contains("picture and video mode");
        assert test.ui.slot(7353).contains("volume buttons");
        test.photo();
        test.video();
        test.panels();
        if(args.length>1)ImageIO.write(sheet,"png",new File(args[1]));
        System.out.println("PASS camera bank pixels, preview, grid, countdown, clock, mic, help, menu and key labels");
    }
}
