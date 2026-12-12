package dev.k770.nativeui.jme;
import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;

public final class SonyJmeApp implements SonyApp {
    private final SonyUi ui;
    private String entry="Games";
    private int selected;

    public SonyJmeApp(SonyUi ui){this.ui=ui;}
    public String appId(){return "jme";}
    public boolean open(String id,Bundle args){
        if(!"Games".equals(id)&&!"Applications".equals(id))return false;
        entry=id;selected=0;return true;
    }
    private boolean games(){return "Games".equals(entry);}
    public void draw(Canvas c)throws IOException{
        ui.list(c,entry,games()?Arrays.asList("FotoQuestFishing","Solitaire 4 Pack"):
            Arrays.asList("FaceWarp","Photo Mate"),selected,"Select","Back");
    }
    public boolean key(int key,int unicode,int repeat){
        switch(key){
            case UP:case DOWN:selected=1-selected;ui.invalidate();break;
            case BACK:case RSK:case END:ui.exit();break;
            case SELECT:case LSK:
                if(repeat==0){
                    String app=games()?(selected==0?"fotoquest":"solitaire"):(selected==0?"facewarp":"photomate");
                    ui.activity.startActivity(new Intent(ui.activity,JmeActivity.class).putExtra("suite",app));
                }
                break;
            default:return false;
        }
        return true;
    }
    public Bundle save(){Bundle b=new Bundle();b.putString("entry",entry);b.putInt("selected",selected);return b;}
    public void restore(Bundle state){
        if(state!=null&&open(state.getString("entry"),null))selected=state.getInt("selected")&1;
    }
}
