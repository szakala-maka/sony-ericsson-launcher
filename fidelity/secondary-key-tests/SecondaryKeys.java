package dev.k770.nativeui.imaging;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.demo.DemoActivity;
import dev.k770.nativeui.jme.JmeActivity;
import dev.k770.nativeui.jme.JmeRuntime;
import dev.k770.nativeui.media.SonyVideoActivity;
import dev.k770.nativeui.organizer.AlarmActivity;
import dev.k770.nativeui.organizer.OrganizerAlarms;
import dev.k770.nativeui.phone.NativeCallActivity;
import dev.k770.nativeui.phone.SonyInCallService;
import dev.k770.nativeui.videodj.VideoDjPreviewActivity;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import static android.view.KeyEvent.*;

public class SecondaryKeys {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    static void set(Activity a, String field, Object value) throws Exception {
        Field f = a.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(a, value);
    }
    static boolean send(Activity a, int code, int action, int repeat, int flags) {
        return a.dispatchKeyEvent(new KeyEvent(1,2,action,code,repeat,0,1,1,flags,257));
    }
    static void down(Activity a, int code) { send(a,code,ACTION_DOWN,0,0); }
    static void up(Activity a, int code) { send(a,code,ACTION_UP,0,0); }
    static void rejected(Activity a, int code) {
        send(a,code,ACTION_DOWN,0,FLAG_CANCELED);
        send(a,code,ACTION_DOWN,1,0);
        send(a,code,ACTION_UP,0,FLAG_CANCELED);
    }
    static final class Camera extends ImagingActivity {
        int count, last;
        void drawLcd(android.graphics.Canvas c) {}
        boolean key(int key,int ch,int repeat) { count++; last=key; return true; }
    }
    public static void main(String[] args) throws Exception {
        Context.prefs = (SharedPreferences) Proxy.newProxyInstance(SecondaryKeys.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (self, method, values) -> {
                    if (values[0].equals("keypad.alias."+KEYCODE_SOFT_RIGHT)) return KEYCODE_F4;
                    if (values[0].equals("keypad.alias."+KEYCODE_CALL)) return KEYCODE_F5;
                    if (values[0].equals("keypad.alias."+KEYCODE_ENDCALL)) return KEYCODE_F6;
                    return values[1];
                });
        NativeCallActivity phone = new NativeCallActivity();
        rejected(phone,KEYCODE_F5);
        rejected(phone,KEYCODE_F6);
        down(phone,KEYCODE_F5);
        down(phone,KEYCODE_F4);
        check(SonyInCallService.answered==1 && SonyInCallService.ended==1,"ringing call controls");
        AlarmActivity alarm = new AlarmActivity();
        OrganizerAlarms alarms = new OrganizerAlarms();
        set(alarm,"alarms",alarms);
        rejected(alarm,KEYCODE_F4);
        down(alarm,KEYCODE_NUMPAD_ENTER);
        check(alarm.finishes==1 && alarms.snoozed,"snooze once");
        Camera camera = new Camera();
        rejected(camera,KEYCODE_F1);
        down(camera,KEYCODE_F1);
        check(camera.count==1 && camera.last==SonyApp.LSK,"camera softkey");
        send(camera,KEYCODE_DPAD_UP,ACTION_DOWN,1,0);
        check(camera.count==2 && camera.last==SonyApp.UP,"held zoom");
        for (Activity player : new Activity[]{new DemoActivity(),new SonyVideoActivity(),new VideoDjPreviewActivity()}) {
            rejected(player,KEYCODE_F4);
            down(player,KEYCODE_F4);
            check(player.finishes==(player instanceof VideoDjPreviewActivity ? 0 : 1),"player press");
            up(player,KEYCODE_F4);
            check(player.finishes==1,"player releases once");
            check(!send(player,KEYCODE_VOLUME_UP,ACTION_DOWN,1,0),"volume passes through");
        }
        JmeActivity jme = new JmeActivity();
        JmeRuntime runtime = new JmeRuntime();
        set(jme,"runtime",runtime);
        set(jme,"queue",new android.os.Handler(null));
        rejected(jme,KEYCODE_F6);
        up(jme,KEYCODE_F6);
        down(jme,KEYCODE_F6);
        send(jme,KEYCODE_F6,ACTION_UP,0,FLAG_CANCELED);
        rejected(jme,KEYCODE_F4);
        down(jme,KEYCODE_F4);
        send(jme,KEYCODE_F4,ACTION_DOWN,1,0);
        send(jme,KEYCODE_F4,ACTION_UP,0,FLAG_CANCELED);
        up(jme,KEYCODE_F4);
        down(jme,KEYCODE_NUMPAD_5);
        up(jme,KEYCODE_NUMPAD_5);
        check(jme.finishes==0 && runtime.events.equals("-7/0 -7/2 -7/1 53/0 53/1 "),"MIDP "+runtime.events);
        down(jme,KEYCODE_F6);
        up(jme,KEYCODE_F6);
        check(jme.finishes==1,"MIDP exit");
        System.out.println("Secondary hardware keys passed (7 activities, Java 8 / API 35)");
    }
}
