package dev.k770.nativeui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** Host tests: all original GIF frames against pre-existing independent decoded PNGs. */
public final class GifFormatTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    private static void reject(byte[] value, String message) throws Exception {
        boolean failed=false;
        try { OriginalGif.decode(value); } catch (IOException expected) { failed=true; }
        check(failed,message);
    }
    private static void bytes(ByteArrayOutputStream out, int... values) {
        for (int value:values) out.write(value);
    }
    private static ByteArrayOutputStream header(int width, int height) {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        bytes(out,'G','I','F','8','9','a',width,0,height,0,0x81,0,0,
                0,0,0, 255,0,0, 0,255,0, 0,0,255);
        return out;
    }
    private static void image(ByteArrayOutputStream out, int x, int y, int w, int h,
                              int control, int delay, int transparent, int flags, int... pixels) {
        bytes(out,0x21,0xf9,4,control,delay,0,transparent,0,
                0x2c,x,0,y,0,w,0,h,0,flags);
        if ((flags&128)!=0) bytes(out,0,0,0, 255,0,0, 255,255,0, 0,0,255);
        ByteArrayOutputStream compressed=new ByteArrayOutputStream();
        int buffer=0, bits=0;
        for (int i=0; i<=pixels.length*2; i++) {
            int code=i==pixels.length*2?5:i%2==0?4:pixels[i/2];
            buffer|=code<<bits; bits+=3;
            while (bits>=8) { compressed.write(buffer&255); buffer>>>=8; bits-=8; }
        }
        if (bits>0) compressed.write(buffer&255);
        bytes(out,2,compressed.size());
        byte[] data=compressed.toByteArray(); out.write(data,0,data.length); bytes(out,0);
    }
    private static byte[] finish(ByteArrayOutputStream out) { out.write(0x3b); return out.toByteArray(); }

    private static void controls() throws Exception {
        int red=0xffff0000, green=0xff00ff00, black=0xff000000, blue=0xff0000ff, yellow=0xffffff00;
        ByteArrayOutputStream out=header(3,2);
        bytes(out,0x21,0xff,11,'N','E','T','S','C','A','P','E','2','.','0',3,1,0,0,0);
        image(out,0,0,3,2,4,0,0,0,1,1,1,1,1,1);
        image(out,1,0,1,1,8,7,0,0,2);
        image(out,2,1,1,1,12,2,0,0,3);
        image(out,0,0,1,1,6,2,0,0x81,2);
        image(out,0,1,1,1,5,2,0,0,0);
        byte[] fixture=finish(out);
        OriginalGif gif=OriginalGif.decode(fixture);
        check(gif.frameCount()==5 && gif.loopCount==0,"loop/count controls");
        check(Arrays.equals(gif.copyArgb(1),new int[]{red,green,red,red,red,red}),"rectangle composition");
        check(Arrays.equals(gif.copyArgb(2),new int[]{red,black,red,red,red,blue}),"disposal2 background/offset");
        check(Arrays.equals(gif.copyArgb(3),new int[]{yellow,black,red,red,red,red}),"disposal3 restore/local palette");
        check(Arrays.equals(gif.copyArgb(4),gif.copyArgb(3)),"transparent pixel preserves canvas");
        check(gif.frame(0).delayMs==0 && gif.frame(1).delayMs==70,"raw delay values");
        check(gif.frame(3).userInput,"user-input control preserved");
        check(gif.frameIndex(-1,50)==0 && gif.frameIndex(49,50)==0
                && gif.frameIndex(50,50)==1 && gif.frameIndex(120,50)==2
                && gif.frameIndex(180,50)==0,"mixed timing/infinite loop");
        int[] copy=gif.copyArgb(0); copy[0]=0;
        check(gif.copyArgb(0)[0]==red,"immutable frame samples");
        int[] destination=new int[6]; gif.copyArgb(2,destination);
        check(Arrays.equals(destination,gif.copyArgb(2)),"allocation-free copy");
        reject(Arrays.copyOf(fixture,fixture.length-1),"missing trailer rejected");
        reject(Arrays.copyOf(fixture,fixture.length+1),"trailing bytes rejected");
        out=header(1,5); image(out,0,0,1,5,4,0,0,0x40,1,1,3,2,2);
        gif=OriginalGif.decode(finish(out));
        check(Arrays.equals(gif.copyArgb(0),new int[]{red,green,blue,green,red}),"interlaced scan passes");
        check(gif.frameIndex(9999,50)==0,"no-loop extension stops at last frame");
        out=header(1,1); image(out,0,0,1,1,5,0,0,0,0);
        check(OriginalGif.decode(finish(out)).copyArgb(0)[0]==0,"transparent initial canvas");
        out=header(1,1); image(out,1,0,1,1,4,0,0,0,1);
        reject(finish(out),"out-of-screen descriptor rejected");
        out=header(1,1); image(out,0,0,1,1,28,0,0,0,1);
        reject(finish(out),"reserved disposal rejected");
        byte[] bad=fixture.clone(); bad[0]='X'; reject(bad,"bad signature rejected");
        out=header(1,1); image(out,0,0,1,1,4,0,0,0,1,1);
        reject(finish(out),"LZW output overflow rejected");
    }

    public static void main(String[] args) throws Exception {
        Path root=Paths.get(args[0]);
        Path theme=root.resolve("android-launcher/native-shell/src/main/assets/sony/custom/Theme_Sony Ericsson_6024.1.thm");
        OriginalTheme thm;
        try (InputStream input=Files.newInputStream(theme)) { thm=OriginalTheme.read(input); }
        byte[] original=thm.image("Standby_image");
        OriginalGif gif=OriginalGif.decode(original);
        check(gif.width==240 && gif.height==320 && gif.frameCount()==51 && gif.loopCount==0,"original logical screen/count/loop");
        Path reference=root.resolve("artifacts/android-launcher/fidelity-customization/decoded/containers/tpa/preset/custom/Theme_Sony Ericsson_6024.1.thm/standby+AF8-animation.gif");
        for (int i=0; i<51; i++) {
            OriginalGif.Frame frame=gif.frame(i);
            check(frame.delayMs==0 && frame.disposal==1,"original zero delay/disposal frame "+i);
            Path png=reference.resolve(String.format(java.util.Locale.ROOT,"frame-%04d.png",i));
            OriginalPng expected=OriginalPng.decode(Files.readAllBytes(png));
            int[] actual=gif.copyArgb(i), pixels=expected.copyArgb();
            check(expected.width==240 && expected.height==320,"reference dimensions "+i);
            if (!Arrays.equals(actual,pixels)) {
                for (int p=0; p<actual.length; p++) if (actual[p]!=pixels[p])
                    throw new AssertionError("frame "+i+" x="+(p%240)+" y="+(p/240)
                            +" actual="+Integer.toHexString(actual[p])+" expected="+Integer.toHexString(pixels[p]));
            }
            check(true,"all composed pixels including bottom row frame "+i);
            check(gif.frameIndex(i*50L,50)==i,"indexed timing frame "+i);
        }
        check(gif.frameIndex(2550,50)==0 && gif.frameIndex(Long.MAX_VALUE,50)>=0,"loop/long elapsed");
        for (int cut:new int[]{0,6,12,original.length/2,original.length-1})
            reject(Arrays.copyOf(original,cut),"truncation rejected "+cut);
        controls();
        System.out.println("PASS "+checks+" GIF checks; 51 independent original frames, 3916800 composed ARGB pixels exact");
    }
}
