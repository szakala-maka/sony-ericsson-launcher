package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class SonyUi {
    public final SonyUi artwork=this;
    public final Object regular=null;
    public long now=-1;
    public long motionTime(){return now;}
    public long animationTime(){return now;}
    public Bitmap icon(int id)throws IOException{
        OriginalIcon icon=OriginalIcon.decode(Files.readAllBytes(Paths.get(
                "native-shell/src/main/assets/sony/bank",id+".icn")));
        return new Bitmap(id,icon.width,icon.height,icon.copyArgb());
    }
    public void text(Canvas c,String label,int x,int y,int size,int color){c.caption=label;}
    public void softkeys(Canvas c,String left,String right){c.keys=left+"/"+right;}
}
