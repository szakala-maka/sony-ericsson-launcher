package dev.k770.nativeui.organizer;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.idle.AlarmPictures;
import java.io.IOException;
import java.util.List;

/** Alert presentation. Personal camera and album pictures stay hidden on the lock screen. */
final class AlarmFace {
    private final AlarmPictures pictures;
    private final Paint fill=new Paint();
    AlarmFace(AlarmPictures pictures){this.pictures=pictures;}

    boolean draw(Canvas c,SonyUi ui,String title,String label,String picture,boolean locked,long elapsed,
                 String snooze,String dismiss)throws IOException{
        Bitmap image=null;
        if(!locked||!AlarmPictures.custom(picture)){
            try{image=pictures.image(picture,elapsed);}
            catch(IOException|RuntimeException missing){/* The alarm and keys must work without the image. */}
        }
        if(image==null){
            ui.message(c,title,label,0,snooze,dismiss);
            return false;
        }
        AlarmPanel.drawPhoto(c,image,290);
        List<String> lines=ui.wrap(label,23,224);
        int count=Math.min(3,lines.size());
        fill.setColor(0xb0000000);
        c.drawRect(0,282-count*26,240,290,fill);
        for(int i=0;i<count;i++)ui.centered(c,lines.get(i),278-(count-1-i)*26,23,0xffffffff);
        ui.softkeys(c,snooze,dismiss);
        return picture.endsWith(".gif");
    }
}
