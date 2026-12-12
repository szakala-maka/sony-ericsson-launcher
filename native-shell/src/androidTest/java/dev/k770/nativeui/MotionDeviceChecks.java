package dev.k770.nativeui;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileOutputStream;

/** Consecutive samples of the real LCD compositor at specified uptime offsets. */
public final class MotionDeviceChecks {
    private final NativeLauncherActivity host;
    private final NativeLauncherView view;
    private final NativeNavigation nav;
    private final File dir;
    private MotionDeviceChecks(NativeLauncherActivity host){
        this.host=host;view=host.originalView;nav=host.navigation();
        dir=new File(host.getFilesDir(),"display-checks");
    }
    private static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private Bitmap at(int time)throws Exception{
        Bitmap image=view.copyMotionFrame(time);
        require(view.renderError()==null,"motion "+time+" "+view.renderError());
        try(FileOutputStream file=new FileOutputStream(new File(dir,"motion-"+time+".png"))){
            require(image.compress(Bitmap.CompressFormat.PNG,100,file),"PNG");
        }
        return image;
    }
    private void sample(int start,int end)throws Exception{
        for(int i=start;i<=end;i+=40)at(i);
    }
    private Bitmap settled(int time)throws Exception{
        Bitmap image=at(time);
        require(image.sameAs(view.copyNativeFrame()),"settled pixels "+time);
        return image;
    }
    public static Bitmap display(NativeLauncherView view,int ms){
        if(ms==0)view.motion.reset();
        return view.copyMotionFrame(ms);
    }
    public static void verify(NativeLauncherActivity host)throws Exception{
        new MotionDeviceChecks(host).run();
    }
    private void run()throws Exception{
        require(dir.isDirectory()||dir.mkdirs(),"create output");
        try{
            host.home();nav.openMain();nav.selectIndex(4);
            view.motion.reset();
            Bitmap screen=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(screen));
            boolean live=view.motion.animating(),enabled=android.animation.ValueAnimator.areAnimatorsEnabled();
            String diagnostics="live="+live+" enabled="+enabled+" clock="+view.motion.enabled()+" error="+view.renderError();
            screen.recycle();
            view.freezeComparison(1700000000000L,0);
            view.motion.reset();
            Bitmap initial=at(0);sample(40,320);
            require(!initial.sameAs(settled(360)),"grid expands");
            nav.move(1);sample(600,680);
            require(view.motion.grid.x>75&&view.motion.grid.x<150,"frame travels");
            sample(720,760);Bitmap still=settled(800);
            sample(1800,1960);Bitmap pulse=at(1990);
            require(!pulse.sameAs(still)&&view.motion.grid.focusScale<.7f,"contraction");
            sample(2000,2160);
            require(pulse.sameAs(at(3570)),"second contraction");
            settled(3800);
            nav.move(-1);at(3900);at(3940);float position=view.motion.grid.x;
            nav.move(-1);at(3950);
            require(view.motion.grid.x==position&&nav.selectedIndex()==3,"retarget in flight");
            settled(4200);
            nav.selectIndex(11);host.activate();
            Bitmap tabs=at(4500);sample(4540,4980);
            require(!tabs.sameAs(settled(5060)),"tab list cascade");
            nav.move(1);sample(5300,5460);settled(5500);
            host.touchTab(2);at(5800);
            require(view.motion.list.slide>0,"new tab enters from right");
            sample(5840,6040);settled(6100);
            host.home();nav.openMain();nav.selectIndex(4);host.activate();
            Bitmap list=at(6500);sample(6540,6980);
            require(!list.sameAs(settled(7060)),"messaging cascade");
            host.openSonyApp("Msg_WriteNew",new Bundle());
            Bitmap popup=at(7300);sample(7580,7700);Bitmap finished=settled(7740);
            require(popup.getPixel(96,226)!=finished.getPixel(96,226),"delayed divider");
            host.activeApp().key(SonyApp.DOWN,0,0);
            sample(8000,8080);
            require(view.motion.panel.y>86&&view.motion.panel.y<117,"popup highlight moves");
            sample(8120,8160);settled(8200);
            host.home();
            SharedPreferences prefs=host.getSharedPreferences("phone_speed_dial",0);
            String old=prefs.getString("number.8",null);
            try{
                prefs.edit().putString("number.8","5550108").apply();
                host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_8));
                require("8".equals(host.number()),"standby digit");
                host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_CALL));
                require("5550108".equals(host.activeApp().save().getBundle("dial").getString("text")),"assigned number review");
            }finally{prefs.edit().putString("number.8",old).apply();}
            require(live==enabled,diagnostics);
        }finally{
            host.home();view.freezeComparison(-1,-1);view.motion.reset();
        }
    }
}
