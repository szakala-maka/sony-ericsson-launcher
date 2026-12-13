package dev.k770.nativeui.imaging;

import android.content.SharedPreferences;

import static android.hardware.camera2.CameraMetadata.*;

/** Camera2 choices for one preview. Only durable, non-recording preferences are retained. */
final class CameraConfig {
    boolean video,front,audio,grid;
    int videoSize,size=2,exposure,effect=CONTROL_EFFECT_MODE_OFF,whiteBalance=CONTROL_AWB_MODE_AUTO;
    int flash,quality=95,timer;
    float zoom=1;

    CameraConfig copy(){
        CameraConfig c=new CameraConfig();
        c.video=video;c.front=front;c.audio=audio;c.grid=grid;
        c.videoSize=videoSize;c.size=size;c.exposure=exposure;c.effect=effect;c.whiteBalance=whiteBalance;
        c.flash=flash;c.quality=quality;c.timer=timer;c.zoom=zoom;
        return c;
    }
    static CameraConfig load(SharedPreferences prefs){
        CameraConfig c=new CameraConfig();
        c.size=Math.max(0,Math.min(2,prefs.getInt("size",2)));
        c.quality=prefs.getInt("quality",95)==70?70:95;
        c.grid=prefs.getBoolean("grid",false);
        return c;
    }
    void save(SharedPreferences prefs){
        prefs.edit().putInt("size",size).putInt("quality",quality).putBoolean("grid",grid).apply();
    }
    static boolean has(int[] values,int item){
        if(values!=null)for(int value:values)if(value==item)return true;
        return false;
    }
    void constrain(Caps caps){
        if(front&&!caps.front)front=false;
        if(!caps.back&&caps.front)front=true;
        if(!has(caps.videoSizes,videoSize))videoSize=0;
        if(!caps.flash||video)flash=0;
        if(!has(caps.effects,effect))effect=CONTROL_EFFECT_MODE_OFF;
        if(!has(caps.whiteBalances,whiteBalance))whiteBalance=CONTROL_AWB_MODE_AUTO;
        exposure=Math.max(caps.minExposure,Math.min(caps.maxExposure,exposure));
        zoom=Math.max(1,Math.min(caps.maxZoom,zoom));
    }
    static final class Caps {
        float maxZoom=1;
        int minExposure,maxExposure;
        boolean front,back,flash,focus,video;
        int[] videoSizes={},effects={CONTROL_EFFECT_MODE_OFF},whiteBalances={CONTROL_AWB_MODE_AUTO};
        int width,height;
    }
}
