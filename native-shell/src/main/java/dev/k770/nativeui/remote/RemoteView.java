package dev.k770.nativeui.remote;

import android.graphics.*;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.io.InputStream;

/** Key legend and single-action feedback. No interactive image of a phone or keypad. */
final class RemoteView {
    private final SonyUi ui;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap tiles;
    RemoteView(SonyUi ui){this.ui=ui;}
    private String t(String key){return RemoteLabels.text(ui,key);}
    private static String keyName(int key){
        return key==RemoteProfile.VOL_UP?"Vol +":key==RemoteProfile.VOL_DOWN?"Vol -":Character.toString((char)key);
    }
    private void icon(Canvas c,int profile,int index,int x,int y)throws IOException{
        if(tiles==null){
            try(InputStream in=ui.activity.getAssets().open("sony/remote-actions.png")){
                tiles=BitmapFactory.decodeStream(in);
            }
            if(tiles==null)throw new IOException("Missing remote control artwork");
        }
        int top=26*((profile==0?0:profile==1?12:21)+index);
        c.drawBitmap(tiles,new Rect(0,top,56,top+26),new Rect(x,y,x+56,y+26),null);
    }
    private void fit(Canvas c,String label,int x,int y,int width,int size,int color){
        paint.setTypeface(ui.artwork.regular);
        paint.setTextSize(size);
        while(size>16&&paint.measureText(label)>width)paint.setTextSize(--size);
        int n=paint.breakText(label,true,width,null);
        ui.text(c,label.substring(0,n),x,y,size,color);
    }
    void guide(Canvas c,int profile,int row)throws IOException{
        int[] keys=RemoteProfile.keys(profile);
        int first=Math.max(0,Math.min(row-2,keys.length-6));
        ui.title(c,t(RemoteProfile.title(profile)));
        for(int i=first;i<first+6;i++){
            int y=66+(i-first)*36;
            if(i==row)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(0,y,231,y+34),null);
            int color=ui.artwork.color(i==row?"Highlight_text":"Text");
            fit(c,keyName(keys[i]),4,y+24,47,21,color);
            icon(c,profile,i,51,y+4);
            fit(c,t(RemoteProfile.label(profile,keys[i])),112,y+24,116,21,color);
        }
        int h=216*6/keys.length,y=66+first*(216-h)/(keys.length-6);
        paint.setColor(ui.artwork.color("Scrollbar_background"));c.drawRect(231,66,240,282,paint);
        paint.setColor(ui.artwork.color("Scrollbar_slider"));c.drawRect(232,y,239,y+h,paint);
        ui.softkeys(c,"Try",t("Back"));
    }
    void panel(Canvas c,int profile,String host,int x,int y,int lastKey,String action)throws IOException{
        ui.title(c,t(RemoteProfile.title(profile)));
        int ink=ui.artwork.color("Text");
        c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(4,64,236,96),null);
        fit(c,host==null?"Practice offline":t("Connected")+"  "+host,9,87,222,21,ui.artwork.color("Highlight_text"));
        paint.setColor(0x64101c2c);c.drawRect(5,102,235,201,paint);
        paint.setColor(0x55ffffff);
        for(int i=20;i<=220;i+=20)for(int j=112;j<200;j+=20)c.drawPoint(i,j,paint);
        Path arrow=new Path();
        arrow.moveTo(x,y);arrow.lineTo(x+14,y+11);arrow.lineTo(x+8,y+11);
        arrow.lineTo(x+12,y+18);arrow.lineTo(x+8,y+20);arrow.lineTo(x+4,y+12);arrow.lineTo(x,y+16);arrow.close();
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);c.drawPath(arrow,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f);paint.setColor(Color.BLACK);c.drawPath(arrow,paint);
        paint.setStyle(Paint.Style.FILL);paint.setStrokeWidth(0);
        if(lastKey!=0){
            int[] keys=RemoteProfile.keys(profile);
            for(int i=0;i<keys.length;i++)if(keys[i]==lastKey)icon(c,profile,i,8,207);
            fit(c,keyName(lastKey)+"  "+t(action),72,228,162,20,ink);
        }else ui.centered(c,action,228,21,ink);
        ui.centered(c,"D-pad moves pointer",255,20,ink);
        ui.centered(c,host==null?"Back for key guide":"Back to disconnect",279,20,ink);
        ui.softkeys(c,"L","R");
    }
}
