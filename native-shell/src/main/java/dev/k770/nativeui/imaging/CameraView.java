package dev.k770.nativeui.imaging;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

import static android.hardware.camera2.CameraMetadata.*;

/** Portrait composition of K770 camera resources. The activity owns preview clearing and status. */
final class CameraView {
    private static final int WHITE=0xffffffff, BLACK=0xff000000, DIM=0xffa4a8aa, CYAN=0xff00dfff;
    private static final int HUD=0xbb000000, ROWS=6, PITCH=38;
    private final SonyUi ui;
    private final Paint ink=new Paint(), fill=new Paint();

    CameraView(SonyUi ui){
        this.ui=ui;
        ink.setAntiAlias(true);
        ink.setFontFeatureSettings("kern=0,liga=0");
    }

    private void icon(Canvas c,int id,int x,int y)throws IOException{
        c.drawBitmap(ui.artwork.icon(id),x,y,null);
    }

    private void rect(Canvas c,int l,int t,int r,int b,int color){
        fill.setColor(color);
        c.drawRect(l,t,r,b,fill);
    }

    private void label(Canvas c,String s,int l,int r,int baseline,int size,int color,boolean bold,boolean center){
        ink.setTypeface(bold?ui.artwork.bold:ui.artwork.regular);
        ink.setTextSize(size);
        ink.setColor(color);
        ink.setTextScaleX(1);
        float width=ink.measureText(s);
        if(width>r-l)ink.setTextScaleX((r-l)/width);
        c.drawText(s,center?l+Math.max(0,r-l-width)/2:l,baseline,ink);
    }

    void finder(Canvas c,CameraConfig config,CameraConfig.Caps caps,boolean live,boolean recording,
                long elapsedMs,int seconds,String status,String left,String right)throws IOException{
        int save=c.save();
        try{
            c.clipRect(0,28,240,290);
            if(!live)splash(c,status);
            else{
                if(config.grid){
                    for(int x=80;x<240;x+=80)rect(c,x,28,x+1,290,0x88ffffff);
                    rect(c,0,115,240,116,0x88ffffff);
                    rect(c,0,203,240,204,0x88ffffff);
                }
                indicators(c,config,caps,recording,elapsedMs);
                // AF availability is not a focus-lock notification. Reserve green for a confirmed lock.
                if(seconds>0){
                    rect(c,87,130,153,188,0xc0000000);
                    label(c,Integer.toString(seconds),89,151,176,46,WHITE,true,true);
                }else if(caps.focus)icon(c,60347,103,142);
                else icon(c,60349,110,149);
                controls(c,config,caps,!recording&&seconds<=0);
                if(status!=null&&!status.isEmpty()){
                    List<String> lines=ui.wrap(status,17,226);
                    int n=Math.min(3,lines.size());
                    rect(c,0,254-20*n,240,260,0xc8000000);
                    lines(c,lines,n,251-20*(n-1),20,17);
                }
            }
        }finally{c.restoreToCount(save);}
        ui.softkeys(c,left,right);
    }

    private void indicators(Canvas c,CameraConfig config,CameraConfig.Caps caps,boolean recording,
                            long elapsedMs)throws IOException{
        rect(c,0,28,240,60,HUD);
        icon(c,config.video?60364:60372,2,29);
        label(c,config.front?"Front":"Main",34,75,50,17,WHITE,false,false);
        if(config.video){
            if(recording)label(c,"REC",77,106,50,15,0xffff5353,true,true);
            long s=recording?Math.max(0,elapsedMs/1000):0;
            String clock=String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60);
            label(c,clock,108,173,50,17,WHITE,false,true);
            icon(c,config.audio?58895:60428,config.audio?161:177,32);
            label(c,ui.artwork.language.slot(config.audio?2244:2242),202,238,50,17,WHITE,false,true);
            return;
        }
        // Badge denotes the selected cap. The actual stream dimensions are shown below.
        icon(c,config.size==0?60416:config.size==1?60407:60412,188,33);
        if(config.timer>0){
            icon(c,60425,141,33);
            label(c,Integer.toString(config.timer),165,185,50,17,WHITE,false,true);
        }
        if(caps.flash){
            icon(c,config.flash==0?60339:60341,114,33);
            if(config.flash==1)label(c,"A",102,114,50,15,WHITE,true,true);
        }
        int wb=0;
        switch(config.whiteBalance){
            case CONTROL_AWB_MODE_DAYLIGHT:wb=60429;break;
            case CONTROL_AWB_MODE_CLOUDY_DAYLIGHT:wb=60430;break;
            case CONTROL_AWB_MODE_FLUORESCENT:wb=60431;break;
            case CONTROL_AWB_MODE_INCANDESCENT:wb=60432;break;
        }
        if(wb!=0)icon(c,wb,77,33);
    }

    private void controls(Canvas c,CameraConfig config,CameraConfig.Caps caps,boolean enabled)throws IOException{
        rect(c,0,260,240,290,HUD);
        boolean zoomable=enabled&&caps.maxZoom>1;
        if(zoomable){
            label(c,"7",1,12,280,15,CYAN,true,true);
            label(c,"9",72,83,280,15,CYAN,true,true);
        }
        icon(c,60435,13,263);
        String zoom=String.format(Locale.ROOT,"%.2f",config.zoom);
        if(zoom.endsWith("0"))zoom=zoom.substring(0,zoom.length()-1);
        label(c,zoom+"x",14,50,281,16,zoomable?WHITE:DIM,false,true);
        if(caps.width>0&&caps.height>0)
            label(c,caps.width+"x"+caps.height,85,155,280,15,WHITE,false,true);
        boolean adjustable=enabled&&caps.maxExposure>caps.minExposure;
        if(adjustable){
            icon(c,58884,157,265);
            icon(c,58885,228,265);
        }
        icon(c,60336,169,263);
        String steps=(config.exposure>0?"+":"")+config.exposure;
        label(c,steps,170,205,281,18,adjustable?WHITE:DIM,false,true);
    }

    private void splash(Canvas c,String status)throws IOException{
        rect(c,0,28,240,290,BLACK);
        if(status==null||status.isEmpty())status=ui.artwork.language.slot(774);
        List<String> message=ui.wrap(status,18,224);
        if(message.size()<=5){
            icon(c,60420,70,55);
            icon(c,60418,18,128);
            lines(c,message,message.size(),194,21,18);
        }else{
            icon(c,60418,18,30);
            message=ui.wrap(status,16,226);
            lines(c,message,Math.min(11,message.size()),86,19,16);
        }
    }

    // Keep trailing values and instructions visible when a translation exceeds the available rows.
    private void lines(Canvas c,List<String> lines,int count,int baseline,int step,int size){
        for(int i=0;i<count;i++){
            String line=lines.get(i);
            if(i==count-1&&lines.size()>count)line=String.join(" ",lines.subList(i,lines.size()));
            label(c,line,6,234,baseline+i*step,size,WHITE,false,true);
        }
    }

    void shortcuts(Canvas c,String title,List<String> keys,List<String> actions,String back)throws IOException{
        rect(c,0,28,240,290,BLACK);
        icon(c,60372,5,29);
        label(c,title,40,233,52,22,WHITE,true,false);
        rect(c,0,60,240,61,0xff67696b);
        for(int i=0;i<keys.size();i++){
            int y=78+22*i;
            label(c,keys.get(i),4,94,y,17,CYAN,true,true);
            label(c,actions.get(i),99,236,y,18,WHITE,false,false);
        }
        ui.softkeys(c,back,"");
    }

    void menu(Canvas c,String title,List<String> labels,int selected,String left,String right)throws IOException{
        int save=c.save();
        try{
            c.clipRect(0,28,240,290);
            rect(c,0,28,240,290,BLACK);
            icon(c,60372,5,29);
            label(c,title,40,233,52,22,WHITE,true,false);
            rect(c,0,60,240,61,0xff67696b);
            int count=labels.size();
            int first=Math.max(0,Math.min(selected-ROWS/2,count-ROWS));
            for(int i=first;i<count&&i<first+ROWS;i++){
                int y=62+(i-first)*PITCH;
                boolean active=i==selected;
                if(active){
                    rect(c,5,y+2,231,y+36,0xff173749);
                    icon(c,60355,2,y);
                }
                label(c,Integer.toString(i+1),8,34,y+25,18,active?WHITE:DIM,active,true);
                String row=labels.get(i);
                List<String> parts=ui.wrap(row,20,185);
                if(parts.size()==1)label(c,row,44,229,y+26,20,WHITE,false,false);
                else{
                    parts=ui.wrap(row,16,185);
                    int start=parts.size()==1?y+25:y+16;
                    label(c,parts.get(0),44,229,start,16,WHITE,false,false);
                    if(parts.size()>1)label(c,String.join(" ",parts.subList(1,parts.size())),
                            44,229,y+33,16,WHITE,false,false);
                }
            }
            if(count>ROWS){
                int h=Math.max(10,226*ROWS/count),y=63+first*(226-h)/(count-ROWS);
                rect(c,234,63,238,289,0xff434547);
                rect(c,234,y,238,y+h,CYAN);
            }
        }finally{c.restoreToCount(save);}
        ui.softkeys(c,left,right);
    }
}
