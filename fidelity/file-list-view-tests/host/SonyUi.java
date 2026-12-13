package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.Font;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SonyUi {
    public final SonyUi artwork=this;
    public final Font regular;
    private final Path assets;
    public int pan,focused,available;
    public String label;
    public long now=-1;

    public SonyUi(Path assets) throws Exception {
        this.assets=assets;
        regular=Font.createFont(Font.TRUETYPE_FONT,assets.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
    }
    public OriginalIcon original(int id) throws IOException {
        return OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/"+id+".icn")));
    }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon icon=original(id);
        return new Bitmap("icon"+id,icon.width,icon.height);
    }
    public Bitmap firmwareSized(String key,int w,int h){return new Bitmap(key+" "+w+"x"+h,w,h);}
    public void overlay(Canvas c,String key,int x,int y){c.events.add(key+" "+x+" "+y);}
    public int color(String key){return "Highlight_text".equals(key)?1:0;}
    public int rowPan(int row,String name,int size,int width){
        assert size==25;
        focused=row;label=name;available=width;
        return pan;
    }
    public void text(Canvas c,String text,int x,int y,int size,int ink){
        c.events.add(text+" "+x+" "+y+" "+size+" "+ink);
    }
    public void softkeys(Canvas c,String left,String right){c.events.add("keys "+left+" "+right);}
    public long motionTime(){return now;}
    public long animationTime(){return now;}
}
