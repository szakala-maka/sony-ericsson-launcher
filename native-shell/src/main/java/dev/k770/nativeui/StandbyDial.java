package dev.k770.nativeui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The original standby number overlay, separate from Telecom's active call editor. */
final class StandbyDial {
    private final SonyUi ui;
    private final NativeLauncherActivity host;
    private final Paint paint=new Paint();
    private final String[] actions={"Save number","Main menu","Make video call","Send message"};
    private final String[] messages={"Text message","Picture msg","Voice message"};
    private int panel,selected;
    private String previous="";
    private List<String> lines=new ArrayList<>();

    StandbyDial(NativeLauncherActivity host,SonyUi ui){this.host=host;this.ui=ui;}
    boolean visible(){return panel!=0;}
    void close(){panel=selected=0;previous="";lines.clear();}
    void more(){panel=1;selected=0;ui.invalidate();}
    void key(int key){
        if(key==SonyApp.BACK||key==SonyApp.LEFT||key==SonyApp.RSK){
            if(panel==2){panel=1;selected=3;}else close();
        }else if(key==SonyApp.UP||key==SonyApp.DOWN){
            int count=panel==1?4:3;
            do{selected=(selected+count+(key==SonyApp.UP?-1:1))%count;}while(panel==1&&selected==2);
        }else if(key==SonyApp.SELECT||key==SonyApp.LSK||key==SonyApp.RIGHT){
            if(panel==1&&selected==3){panel=2;selected=0;}
            else if(key!=SonyApp.RIGHT){
                String number=host.number();
                if(panel==1&&selected==1){host.home();host.navigation().openMain();}
                else{
                    Bundle args=new Bundle();
                    String target;
                    if(panel==1){
                        target="NewContact";args.putString("number",number);
                    }else if(selected==0){
                        target="Msg_WriteNew";args.putString("address",number);
                    }else{
                        target="MmsCompose";args.putString("recipient",number);args.putBoolean("voice",selected==2);
                    }
                    close();
                    host.openSonyApp(target,args);
                }
            }
        }
        ui.invalidate();
    }
    void draw(Canvas c,String number)throws IOException{
        // CallInput.xml, x4 y55 w232 h172, FontE_60R. The status bar clips the topmost icon row.
        paint.setColor(Color.BLACK);
        c.drawRect(4,55,236,56,paint);c.drawRect(4,56,5,225,paint);
        c.drawRect(234,56,236,225,paint);c.drawRect(4,225,236,227,paint);
        paint.setColor(0xcfeeeeee);c.drawRect(5,56,234,225,paint);
        int clip=c.save();c.clipRect(0,28,240,290);
        c.drawBitmap(ui.artwork.icon(60185),-3,27,null);
        if(!number.equals(previous)){
            previous=number;
            lines=ui.wrap(number,60,224);
        }
        paint.setTypeface(ui.artwork.regular);paint.setTextSize(60);paint.setColor(Color.BLACK);
        for(int i=lines.size()-1;i>=Math.max(0,lines.size()-2);i--){
            int base=213-(lines.size()-1-i)*60;
            ui.text(c,lines.get(i),6,base,60,Color.BLACK);
        }
        int caret=Math.min(232,5+Math.round(paint.measureText(lines.get(lines.size()-1))));
        c.drawRect(caret,162,caret+1,222,paint);
        c.restoreToCount(clip);
        if(panel==0){
            ui.chrome.drawSoftkeys(c,ui.text("Call"),null,ui.text("*".equals(number)?"Lock keys":"More"));
            return;
        }
        clip=c.save();c.clipRect(0,28,240,290);
        c.drawColor(0x5ae1e8e2);
        drawMenu(c,false);
        if(panel==2){c.drawColor(0x54d3d5d9);drawMenu(c,true);}
        c.restoreToCount(clip);
        ui.chrome.drawSoftkeys(c,ui.text("Select"),null,null);
    }
    private void drawMenu(Canvas c,boolean nested)throws IOException{
        int x=nested?69:28,top=nested?173:157,bottom=nested?275:290;
        String[] labels=nested?messages:actions;
        int choice=nested||panel==1?selected:3;
        paint.setColor(ui.artwork.color("Morelist_frame"));c.drawRect(x,top,240,bottom,paint);
        paint.setColor(ui.artwork.color("Morelist"));c.drawRect(x+1,top+1,239,bottom-2,paint);
        int y=top+6+choice*31;
        if(ui.motion!=null&&ui.motion.enabled()&&(panel==2)==nested){
            ui.motion.panel.sample(nested?"dial-send":"dial-more",0,1,y,labels.length);
            y=ui.motion.panel.y;
        }
        c.drawBitmap(ui.firmwareSized("Morelist_highlight_image",176,33),x+(nested?3:13),y,null);
        for(int i=0;i<labels.length;i++){
            int ink=ui.artwork.color(i==choice?"Morelist_highlight_text":"Morelist_text");
            if(!nested&&i==2)ink=(ink&0xffffff)|0x74000000;
            ui.text(c,ui.text(labels[i]),x+5,top+30+31*i,25,ink);
        }
        if(!nested)c.drawBitmap(ui.artwork.icon(60220),215,260,null);
    }
}
