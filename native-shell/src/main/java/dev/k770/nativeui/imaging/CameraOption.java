package dev.k770.nativeui.imaging;

import java.util.ArrayList;
import java.util.List;

import static android.hardware.camera2.CameraMetadata.*;

/** The option order and available values depend on this lens and capture mode. */
enum CameraOption {
    MODE("Switch to video camera"), LENS("Front camera"), SIZE("Picture size"), VIDEO_SIZE("Video size"),
    QUALITY("Picture quality"), FLASH("Flash"), MIC("Microphone"), TIMER("Self-timer"),
    EFFECT("Effects"), BALANCE("White balance"), GRID("Grid"), FOCUS("Focus"),
    ALBUM("Camera album"), HELP("Shortcuts"), RESET("Reset"),
    USE("Use"), EDIT("PhotoDJ"), PLAY("Play"), SEND("Send"), NEW("New");

    final String label;
    CameraOption(String label){this.label=label;}
    String name(CameraConfig config){
        if(this==MODE&&config.video)return "Switch to still camera";
        if(this==LENS&&config.front)return "Main camera";
        if(this==NEW)return config.video?"Record new":"Take new picture";
        return label;
    }
    static List<CameraOption> menu(CameraConfig c,CameraConfig.Caps caps,boolean live,boolean mms){
        List<CameraOption> rows=new ArrayList<>();
        if(live){
            if(!mms&&(caps.video||c.video))rows.add(MODE);
            if(caps.back&&caps.front)rows.add(LENS);
            if(c.video){rows.add(MIC);if(caps.videoSizes.length>1)rows.add(VIDEO_SIZE);}
            else{
                rows.add(SIZE);rows.add(QUALITY);
                if(caps.flash)rows.add(FLASH);
                rows.add(TIMER);
            }
            if(EFFECT.choices(caps).size()>1)rows.add(EFFECT);
            if(BALANCE.choices(caps).size()>1)rows.add(BALANCE);
            rows.add(GRID);
            if(caps.focus)rows.add(FOCUS);
        }
        if(!mms)rows.add(ALBUM);
        rows.add(HELP);rows.add(RESET);
        return rows;
    }
    static final class Choice {
        final String label;
        final int value;
        Choice(String label,int value){this.label=label;this.value=value;}
    }
    private void add(List<Choice> list,int[] supported,int value,String title){
        if(CameraConfig.has(supported,value))list.add(new Choice(title,value));
    }
    List<Choice> choices(CameraConfig.Caps caps){
        List<Choice> list=new ArrayList<>();
        switch(this){
            case SIZE:
                list.add(new Choice("VGA",0));list.add(new Choice("1 MP",1));list.add(new Choice("3 MP",2));break;
            case VIDEO_SIZE:
                list.add(new Choice("Auto",0));
                for(int size:caps.videoSizes){
                    String name=(size>>>16)+"x"+(size&65535);
                    if("128x96".equals(name))name="Small "+name;
                    if("176x144".equals(name))name="Large "+name;
                    list.add(new Choice(name,size));
                }
                break;
            case QUALITY:list.add(new Choice("Normal",70));list.add(new Choice("Fine",95));break;
            case FLASH:
                list.add(new Choice("Off",0));list.add(new Choice("Auto",1));list.add(new Choice("On",2));break;
            case TIMER:
                list.add(new Choice("Off",0));list.add(new Choice("2 seconds",2));list.add(new Choice("10 seconds",10));break;
            case EFFECT:
                add(list,caps.effects,CONTROL_EFFECT_MODE_OFF,"Off");
                add(list,caps.effects,CONTROL_EFFECT_MODE_MONO,"Black & white");
                add(list,caps.effects,CONTROL_EFFECT_MODE_NEGATIVE,"Negative");
                add(list,caps.effects,CONTROL_EFFECT_MODE_SEPIA,"Sepia");
                add(list,caps.effects,CONTROL_EFFECT_MODE_SOLARIZE,"Solarize");
                add(list,caps.effects,CONTROL_EFFECT_MODE_POSTERIZE,"Posterize");
                add(list,caps.effects,CONTROL_EFFECT_MODE_AQUA,"Aqua");
                break;
            case BALANCE:
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_AUTO,"Auto");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_DAYLIGHT,"Daylight");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,"Cloudy");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_FLUORESCENT,"Fluorescent");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_INCANDESCENT,"Incandescent");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_SHADE,"Shade");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_TWILIGHT,"Twilight");
                add(list,caps.whiteBalances,CONTROL_AWB_MODE_WARM_FLUORESCENT,"Warm fluorescent");
                break;
            case RESET:list.add(new Choice("Yes",1));list.add(new Choice("No",0));break;
            default:break;
        }
        return list;
    }
    int value(CameraConfig c){
        switch(this){
            case SIZE:return c.size;
            case VIDEO_SIZE:return c.videoSize;
            case QUALITY:return c.quality;
            case FLASH:return c.flash;
            case TIMER:return c.timer;
            case EFFECT:return c.effect;
            case BALANCE:return c.whiteBalance;
            case MIC:return c.audio?1:0;
            case GRID:return c.grid?1:0;
            default:return 0;
        }
    }
    void apply(CameraConfig c,int value){
        switch(this){
            case SIZE:c.size=value;break;
            case VIDEO_SIZE:c.videoSize=value;break;
            case QUALITY:c.quality=value;break;
            case FLASH:c.flash=value;break;
            case TIMER:c.timer=value;break;
            case EFFECT:c.effect=value;break;
            case BALANCE:c.whiteBalance=value;break;
            default:break;
        }
    }
}
