package dev.k770.nativeui.files;

import dev.k770.nativeui.OriginalIcon;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Paths;
import javax.imageio.ImageIO;

/** Host-only comparison of packaged artwork to the firmware LCD, run from the project root. */
public final class PictureArtworkTest {
    private static int checked;
    private static void match(String capture,int id,int x,int y,int expected) throws Exception {
        BufferedImage lcd=ImageIO.read(Paths.get("artifacts",capture+".png").toFile());
        OriginalIcon icon=OriginalIcon.decode(Files.readAllBytes(Paths.get(
                "android-launcher/native-shell/src/main/assets/sony/bank",id+".icn")));
        int[] pixels=icon.copyArgb();
        int count=0;
        for(int i=0;i<pixels.length;i++){
            int raw=pixels[i];
            if((raw>>>24)<250)continue;
            int u=x+i%icon.width,v=y+i/icon.width;
            int actual=capture.endsWith("037")?lcd.getRGB(239-v,u):lcd.getRGB(u,v);
            // Same R/B interpretation as NativeArtwork. Allow one RGB565 quantization step.
            for(int shift=0;shift<=16;shift+=8){
                if(Math.abs(((actual>>>shift)&255)-((raw>>>(16-shift))&255))>8)
                    throw new AssertionError(capture+" icon "+id+" at "+u+","+v);
            }
            count++;
        }
        if(count!=expected)throw new AssertionError("icon "+id+" sample count "+count);
        checked+=count;
    }

    public static void main(String[] args) throws Exception {
        String steps="native-offline-exhaustive/files-deep-a/step-";
        String grid="native-offline-files/second/05-stock-pictures";
        match(grid,60012,3,35,363);
        match(grid,60014,2,62,236);
        match(steps+"100",59975,95,121,401);
        match(steps+"031",58884,62,2,41);
        match(steps+"031",58885,165,2,59);
        match(steps+"031",PictureMotion.sizeIcon(176,144),2,2,216);
        match(steps+"032",PictureMotion.sizeIcon(240,320),2,2,440);
        match(steps+"037",58884,82,3,41);
        match(steps+"037",58885,187,3,59);
        match(steps+"037",PictureMotion.sizeIcon(176,144),4,214,216);
        System.out.println("PASS "+checked+" firmware icon samples across 10 placements");
    }
}
