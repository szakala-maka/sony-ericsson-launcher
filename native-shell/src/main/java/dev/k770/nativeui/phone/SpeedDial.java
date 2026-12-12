package dev.k770.nativeui.phone;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;
import java.util.function.ToIntFunction;
import static dev.k770.nativeui.SonyApp.*;

/** Settings > Calls. A selection copies one number, independently of Android contact defaults. */
final class SpeedDial {
    private enum Page { GRID, PICK, VIEW, MORE, DELETE }
    // settings-deep-b step 504. The adjacent record is the small assigned digit.
    private static final int[] ICONS={60293,60301,60299,60289,60287,60297,60295,60285,60291};
    private final SonyUi ui;
    private final PhoneData data;
    private final ToIntFunction<PhoneData.Contact> preferred;
    private final BooleanSupplier requestRead;
    private final UnaryOperator<String> label;
    private final SharedPreferences prefs;
    private final Paint paint=new Paint();
    private final List<Choice> choices=new ArrayList<>();
    private Page page=Page.GRID;
    private int digit=1,selected,version,scroll;
    private String status="";
    private static final class Choice {
        final String name,number;
        final PhoneData.Number row;
        Choice(String name,String number,PhoneData.Number row){
            this.name=name;this.number=number;this.row=row;
        }
    }

    SpeedDial(SonyUi ui,PhoneData data,ToIntFunction<PhoneData.Contact> preferred,BooleanSupplier requestRead,UnaryOperator<String> label){
        this.ui=ui;this.data=data;this.preferred=preferred;this.requestRead=requestRead;
        this.label=label;
        prefs=preferences(ui.activity);
    }
    private static SharedPreferences preferences(Context context){
        return context.getSharedPreferences("phone_speed_dial",Context.MODE_PRIVATE);
    }
    static String number(Context context,int digit){
        return PhoneLogic.speedDigit(digit)?PhoneLogic.speedValue(preferences(context).getString("number."+digit,"")):"";
    }
    int digit(){return digit;}
    boolean exitsGrid(int key){
        return page==Page.GRID&&(key==BACK||key==RSK&&number(ui.activity,digit).isEmpty());
    }
    void open(int slot){
        digit=PhoneLogic.speedDigit(slot)?slot:1;
        page=Page.GRID;pause();selected=scroll=0;
    }
    void pause(){version++;choices.clear();}
    private boolean readable(){
        return ui.activity.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;
    }
    private void pick(){
        page=Page.PICK;selected=0;status="Loading...";
        if(requestRead.getAsBoolean())refresh();
    }
    void refresh(){
        if(page!=Page.PICK)return;
        final int query=++version;
        final long prior=choices.isEmpty()?-1:choices.get(selected).row.dataId;
        choices.clear();selected=0;
        if(!readable()){status="Allow access to Contacts to select a number.";ui.invalidate();return;}
        status="Loading...";
        data.contacts((rows,error)->{
            if(version!=query||page!=Page.PICK)return;
            if(!readable())status="Allow access to Contacts to select a number.";
            else if(error!=null)status=error;
            else{
                status="No contacts with a usable phone number.";
                for(PhoneData.Contact person:rows){
                    int first=preferred.applyAsInt(person);
                    // Preferred number first, then the remaining rows in provider order.
                    for(int i=0;i<person.numbers.size();i++){
                        PhoneData.Number row=person.numbers.get(i==0?first:i<=first?i-1:i);
                        String value=PhoneLogic.speedValue(row.value);
                        if(value.isEmpty())continue;
                        if(row.dataId==prior)selected=choices.size();
                        choices.add(new Choice(person.name,value,row));
                    }
                }
            }
            ui.invalidate();
        });
    }
    void key(int key,int unicode,int repeat){
        if(key==CALL)return;
        boolean assigned=!number(ui.activity,digit).isEmpty();
        if(page==Page.GRID&&key==RSK&&assigned){page=Page.MORE;selected=0;return;}
        if(key==BACK||key==RSK){
            if(page==Page.GRID)ui.exit();else open(digit);
            return;
        }
        boolean accept=key==SELECT||key==LSK;
        int dy=key==UP?-1:key==DOWN?1:0;
        switch(page){
            case GRID:
                if(accept){if(assigned){page=Page.VIEW;scroll=0;}else pick();}
                else if(key==CLEAR&&assigned&&repeat==0)page=Page.DELETE;
                else if(unicode>='1'&&unicode<='9')digit=unicode-'0';
                else digit=PhoneLogic.speedMove(digit,key==LEFT?-1:key==RIGHT?1:0,dy);
                break;
            case VIEW:
                if(accept)open(digit);else scroll=Math.max(0,scroll+dy);
                break;
            case MORE:
                if(!accept)selected=(selected+dy+3)%3;
                else if(selected==0){page=Page.VIEW;scroll=0;}
                else if(selected==1)pick();
                else page=Page.DELETE;
                break;
            case PICK:
                int count=choices.size();
                if(count==0)break;
                if(!readable()){refresh();break;}
                if(accept){
                    Choice choice=choices.get(selected);
                    prefs.edit().putString("name."+digit,choice.name).putString("number."+digit,choice.number)
                            .putInt("type."+digit,choice.row.type).apply();
                    open(digit);
                }else if(dy!=0)selected=(selected+dy+count)%count;
                else if(repeat==0&&unicode>=32)
                    selected=PhoneLogic.jump(selected+1,count,unicode,i->choices.get(i).name)-1;
                break;
            case DELETE:
                if(accept){
                    prefs.edit().remove("name."+digit).remove("number."+digit).remove("type."+digit).apply();
                    open(digit);
                }
                break;
        }
    }

    void draw(Canvas c)throws IOException{
        if(page==Page.PICK){drawPicker(c);return;}
        String number=number(ui.activity,digit),name=prefs.getString("name."+digit,"");
        if(page==Page.VIEW){
            ui.message(c,label.apply("Speed dial")+" "+digit,PhoneLogic.contactText(name,number),scroll,label.apply("OK"),label.apply("Back"));
            return;
        }
        paint.setColor(0xffcdcbd6);c.drawRect(5,28,234,96,paint);
        int clip=c.save();c.clipRect(5,28,234,96);
        ui.centered(c,number.isEmpty()?String.valueOf(digit):name.isEmpty()?label.apply("No name"):name,52,22,0xff000000);
        if(!number.isEmpty()){
            PhoneData.Number row=new PhoneData.Number(-1,-1,number,prefs.getInt("type."+digit,0));
            paint.setTypeface(ui.artwork.regular);paint.setTextSize(18);
            float left=Math.max(5,120-(paint.measureText(number)+25)/2);
            c.drawBitmap(ui.artwork.icon(row.icon()),Math.round(left),63,null);
            ui.text(c,number,left+25,86,18,0xff000000);
        }
        c.restoreToCount(clip);
        paint.setStyle(Paint.Style.STROKE);
        for(int i=0;i<9;i++){
            int x=5+75*(i%3),y=110+57*(i/3);
            paint.setColor(0x35000000);c.drawRect(x+.5f,y+.5f,x+71.5f,y+53.5f,paint);
            if(i+1==digit){
                paint.setColor(0xff22152e);c.drawRect(x-1.5f,y-1.5f,x+73.5f,y+55.5f,paint);
            }
            boolean used=!number(ui.activity,i+1).isEmpty();
            if(used)c.drawBitmap(ui.artwork.icon(60284),x,y,null);
            c.drawBitmap(ui.artwork.icon(ICONS[i]+(used?1:0)),x,y,null);
        }
        paint.setStyle(Paint.Style.FILL);
        if(page==Page.MORE){
            c.drawColor(0x60ffffff);
            ui.messageMore(c,Arrays.asList(label.apply("View"),label.apply("Replace"),label.apply("Delete from list")),selected,label.apply("Select"),"");
        }else if(page==Page.DELETE){
            c.drawColor(0x60ffffff);c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
            c.drawBitmap(ui.artwork.icon(60939),22,66,null);
            int y=199;
            for(String line:ui.wrap(label.apply("Delete number from speed dial list?"),25,194)){
                ui.centered(c,line,y,25,ui.artwork.color("Popup_text"));y+=29;
            }
            ui.softkeys(c,label.apply("Yes"),label.apply("No"));
        }else ui.softkeys(c,label.apply(number.isEmpty()?"Add":"View"),number.isEmpty()?"":label.apply("More"));
    }
    private void drawPicker(Canvas c)throws IOException{
        if(choices.isEmpty()){ui.message(c,label.apply("Contacts"),status,0,"",label.apply("Back"));return;}
        ui.title(c,label.apply("Contacts"));
        int y=64;
        for(int i=Math.max(0,selected-2);i<choices.size()&&y+58<=290;i++,y+=60){
            Choice choice=choices.get(i);
            if(i==selected)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(18,y,212,y+58),null);
            int ink=ui.artwork.color(i==selected?"Highlight_text":"Text");
            int clip=c.save();c.clipRect(3,y,231,y+58);
            ui.text(c,choice.name.isEmpty()?label.apply("No name"):choice.name,4,y+24,25,ink);
            c.drawBitmap(ui.artwork.icon(choice.row.icon()),4,y+31,null);
            ui.text(c,choice.number,32,y+49,22,ink);
            c.restoreToCount(clip);
        }
        if(y+15<290){int clip=c.save();c.clipRect(57,y+15,175,y+16);c.drawColor(ui.artwork.color("Text"));c.restoreToCount(clip);}
        ui.softkeys(c,label.apply("Select"),label.apply("Back"));
    }
}
