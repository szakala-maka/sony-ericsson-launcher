package dev.k770.nativeui.mms;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.zip.InflaterInputStream;
import javax.imageio.ImageIO;

public final class ComposerTest {
    private static final MmsComposerView view = new MmsComposerView(new SonyUi());
    private static final MmsMessage message = new MmsMessage();
    private static final MmsMessage.Slide slide = new MmsMessage.Slide();
    private static final Bitmap call = new Bitmap(0,176,144);
    private static Path launcher;
    private static Canvas lcd;

    private static void require(boolean value,String what) {
        if (!value) throw new AssertionError(what);
    }
    private static void has(String call) { require(lcd.calls.contains(call),call); }
    private static void matches(String suffix) {
        require(lcd.calls.stream().anyMatch(s->s.endsWith(suffix)),suffix);
    }
    private static void draw(int index,int tool,Bitmap picture) throws Exception {
        lcd = new Canvas();
        String left = tool<0 ? "Continue" : "Select";
        view.draw(lcd,message,index,tool,picture,left,"More");
        has("clip 0 28 240 290");
        has("icon 61109 0 56");
        has("icon 61111 0 28");
        has("keys "+left+" More");
    }

    public static void main(String[] args) throws Exception {
        if (args.length>0) launcher = Paths.get(args[0]);
        message.slides.add(slide);
        draw(0,-1,null);
        matches(" 48 18 1KB");
        matches(" 48 18 1 / 1");
        has("round 5 85 226 247 ff000000");
        has("icon 60323 133 62");
        has("icon 62158 0 253");
        has("icon 62139 74 29");
        has("icon 62137 158 29");
        slide.text="A";
        int[] normal = {62151,62157,62153,62149,62155,62160};
        String[] captions = {"Add picture","Slide","Add sound","Camera","Edit text","Preview"};
        for (int i=0;i<6;i++) {
            draw(0,i,null);
            has("icon 62158 0 237");
            has("caption 231 "+captions[i]);
            has("icon "+(normal[i]-1)+" "+(40*i)+" 243");
            for (int j=0;j<6;j++) if (i!=j) has("icon "+normal[j]+" "+(40*j+5)+" 248");
            if (i<2) compare(90+i,false);
        }

        slide.text="A\n";
        slide.media=new byte[15934];
        slide.mime="image/jpeg";
        slide.textTop=true;
        draw(0,-1,call);
        has("picture 56 149 175 245");
        has("text 9 110 25 A");
        has("round 5 85 226 142 ff000000");
        compare(109,false);

        slide.textTop=false;
        draw(0,-1,call);
        has("picture 41 63 190 184");
        has("text 9 216 25 A");
        has("round 5 191 226 247 ff000000");
        has("icon 60322 164 168");
        compare(130,false);
        MmsMessage.Slide second = new MmsMessage.Slide();
        second.text="0";
        message.slides.add(second);
        draw(0,-1,call);
        has("picture 41 64 190 185");
        has("text 9 217 25 A");
        compare(169,false);
        draw(1,-1,null);
        has("text 9 111 25 0");
        compare(141,false);
        message.slides.remove(1);
        slide.text="A\r\n01";
        draw(0,-1,call);
        matches(" 48 18 17KB");
        has("picture 41 59 190 180");
        has("text 9 212 25 A");
        has("text 9 244 25 01");
        has("icon 60318 133 164");
        compare(346,false);
        compare(23,true);
        draw(0,-2,call);
        has("picture 41 63 190 184");
        has("fill 39 61 41 62 ffffffff");
        has("fill 41 61 43 62 ff000000");
        require(lcd.calls.stream().noneMatch(s->s.startsWith("icon 603")), "Picture focus retained input badges");
        compare(25,true);
        draw(0,0,call);
        has("caption 231 Picture options");
        slide.media=new byte[17288];
        Bitmap contour = new Bitmap(0,240,320);
        draw(0,-2,contour);
        has("picture 71 63 160 183");
        matches(" 48 18 18KB");
        compare(39,true);
        draw(0,-1,contour);
        has("picture 71 60 160 180");
        compare(43,true);

        slide.audio=new byte[1024];
        draw(0,-1,contour);
        has("picture 71 60 160 180");
        has("icon 62153 5 57");
        matches(" 48 18 19KB");
        MmsMessage.Slide legacy=new MmsMessage.Slide();
        legacy.mime="audio/amr";
        legacy.media=new byte[1024];
        message.slides.add(legacy);
        draw(0,-1,contour);
        has("icon 62138 158 29");
        draw(1,-1,contour);
        has("icon 62140 74 29");
        has("icon 62153 5 57");
        matches(" 48 18 2 / 2");
        matches(" 48 18 20KB");
        require(lcd.calls.stream().noneMatch(s->s.startsWith("picture ")), "Stale picture on audio slide");
        System.out.println("PASS composer geometry, focus, six actions, slide count, size and audio");
    }

    private static byte[] inflate(byte[] raw,int offset) throws Exception {
        try (InflaterInputStream in=new InflaterInputStream(new ByteArrayInputStream(raw,offset,raw.length-offset))) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[8192];
            int n;
            while ((n=in.read(buf))!=-1) out.write(buf,0,n);
            return out.toByteArray();
        }
    }

    // Only opaque source pixels are comparable without simulating the firmware compositor.
    private static void compare(int step,boolean cold) throws Exception {
        if (launcher==null) return;
        String run="mms-local-route-"+(cold?"cold-02":"01");
        Path dir=launcher.getParent().resolve("research/offline-messaging-route/runs").resolve(run);
        byte[] frame=inflate(Files.readAllBytes(dir.resolve(String.format("step-%03d.ppm.z",step))),0);
        require(frame.length==230415,"PPM length");
        int checked=0;
        for (String op:lcd.calls) {
            if (!op.startsWith("icon ")) continue;
            String[] parts=op.split(" ");
            int id=Integer.parseInt(parts[1]), x=Integer.parseInt(parts[2]), y=Integer.parseInt(parts[3]);
            byte[] raw=Files.readAllBytes(launcher.resolve("native-shell/src/main/assets/sony/bank/"+id+".icn"));
            int w=raw[1]&255, h=raw[3]&255;
            BufferedImage png=raw[11]==(byte)0x89 ? ImageIO.read(new ByteArrayInputStream(raw,12,raw.length-12)) : null;
            byte[] rgba=png==null ? inflate(raw,12) : null;
            for (int j=0;j<h && y+j<290;j++) for (int i=0;i<w;i++) {
                // Exclude the content and text drawn over these three bank panels.
                if (id==61109 && (i>=5 || j>149) || id==61111 && i>=70 || id==62158 && j>3) continue;
                int at=4*(w*j+i);
                int argb=png!=null ? png.getRGB(i,j) : (rgba[at+3]<<24)|((rgba[at]&255)<<16)
                        |((rgba[at+1]&255)<<8)|(rgba[at+2]&255);
                if ((argb>>>24)!=255) continue;
                int pos=15+3*((y+j)*240+x+i);
                int r=(argb&255)/8*255/31, g=((argb>>>8)&255)/4*255/63, b=((argb>>>16)&255)/8*255/31;
                if ((frame[pos]&255)!=r || (frame[pos+1]&255)!=g || (frame[pos+2]&255)!=b)
                    throw new AssertionError(run+" step "+step+": "+op+" mismatch at "+i+","+j);
                checked++;
            }
        }
        require(checked>5000,"Insufficient bank pixels");
        System.out.println("PASS "+run+" step "+step+", "+checked+" opaque bank pixels");
    }
}
