package dev.k770.nativeui;

import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import java.io.IOException;

/** Native firmware-application surface. Keys are logical Sony keys, not Android keycodes. */
public interface SonyApp {
    int UP=-1, DOWN=-2, LEFT=-3, RIGHT=-4, SELECT=-5, LSK=-6, RSK=-7,
        BACK=-8, CLEAR=-9, CALL=-10, END=-11, MENU=-12;
    String appId();
    boolean open(String originalEntryId,Bundle arguments);
    void draw(Canvas canvas)throws IOException;
    /** Opt out only if all time-sensitive changes already request a frame. */
    default boolean needsContinuousRedraw(){return true;}
    /** A sensitive choice needs a softkey tap instead of a release over the body. */
    default boolean requiresSoftkeyTap(){return false;}
    default boolean drawsOverStatus(){return false;}
    boolean key(int key,int unicode,int repeat);
    default boolean writingKeys(){return false;}
    default void resume(){}
    default void pause(){}
    default void destroy(){}
    default void activityResult(int request,int result,Intent data){}
    default void permissionResult(int request,String[] permissions,int[] grants){}
    default Bundle save(){return new Bundle();}
    default void restore(Bundle state){}
}
