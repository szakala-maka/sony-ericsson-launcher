package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.Font;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Only the renderer and chrome are host substitutes. Decode the real bank and LNG. */
public final class SonyUi {
    public final SonyUi artwork=this, language=this;
    public final Font regular, bold;
    private final Path sony;
    private final OriginalLanguage english;

    public SonyUi(Path sony)throws Exception{
        this.sony=sony;
        Path system=sony.resolve("fs/tpa/preset/system");
        english=OriginalLanguage.parse(Files.readAllBytes(system.resolve("language/en.lng")));
        regular=Font.createFont(Font.TRUETYPE_FONT,system.resolve("fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        bold=Font.createFont(Font.TRUETYPE_FONT,system.resolve("fonts/Sans-Serif_Europe_Bd.ttf").toFile());
    }

    public Bitmap icon(int id)throws IOException{
        OriginalIcon icon=OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/"+id+".icn")));
        int[] pixels=icon.copyArgb();
        for(int i=0;i<pixels.length;i++){
            int p=pixels[i];
            pixels[i]=(p&0xff00ff00)|((p>>>16)&255)|((p&255)<<16);
        }
        return new Bitmap(id,icon.width,icon.height,pixels);
    }

    public String slot(int id)throws IOException{return english.slot(id).text;}
    public void softkeys(Canvas c,String left,String right){c.keys=left+"/"+right;}

    public List<String> wrap(String value,int size,int width){
        Paint p=new Paint();
        p.setTypeface(regular);
        p.setTextSize(size);
        List<String> lines=new ArrayList<>();
        for(String paragraph:value.split("\n",-1)){
            String rest=paragraph;
            while(p.measureText(rest)>width){
                int n=1;
                while(n<rest.length()&&p.measureText(rest.substring(0,n+1))<=width)n++;
                int space=rest.lastIndexOf(' ',n);
                if(space>0)n=space;
                lines.add(rest.substring(0,n));
                rest=rest.substring(n).trim();
            }
            lines.add(rest);
        }
        return lines;
    }
}
