package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Local date/time fields, entered from left to right with the physical keypad. */
final class PlannerFields {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd-MMM-uuuu",Locale.ENGLISH);
    private final Paint ink=new Paint();
    private final SonyUi ui;
    String phone="",location="",description="";
    int duration=30;
    boolean week,sunday,details;
    int recurrence,timedStart=480,timedLength=30;
    long reminder;
    String reminderDay="",digits="";
    int digit;
    String origin="list";
    int originRow;
    PlannerFields(SonyUi ui){this.ui=ui;}
    void clear(){
        phone=location=description=reminderDay="";
        duration=30;reminder=0;details=false;recurrence=0;timedStart=480;timedLength=30;
    }
    static String label(String day){return DATE.format(LocalDate.parse(day));}
    static String range(int start,int length){
        return OrganizerData.clock(start)+"-"+OrganizerData.clock((start+length)%1440);
    }
    static String reminderText(long at){
        if(at<=0)return "";
        ZonedDateTime z=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        return OrganizerData.clock(z.getHour()*60+z.getMinute())+" "+DATE.format(z);
    }
    static long instant(String day,int minute){
        LocalDateTime value=LocalDate.parse(day).atStartOfDay().plusMinutes(minute);
        ZonedDateTime z=value.atZone(ZoneId.systemDefault());
        if(!value.equals(z.toLocalDateTime()))throw new IllegalArgumentException("This time is skipped by daylight saving.");
        return z.toInstant().toEpochMilli();
    }
    void date(String day){
        digits=day.substring(8)+day.substring(5,7)+day.substring(0,4);digit=0;
    }
    void time(int minute){
        digits=OrganizerData.clock(minute).replace(":","");digit=0;
    }
    String day(){
        String value=digits.substring(4)+"-"+digits.substring(2,4)+"-"+digits.substring(0,2);
        OrganizerData.parseDay(value,java.util.TimeZone.getDefault());
        return value;
    }
    int minute(){return OrganizerData.parseTime(digits);}
    void key(int key,int unicode){
        int n=digits.length();
        if(key==LEFT||key==CLEAR)digit=(digit+n-1)%n;
        else if(key==RIGHT)digit=(digit+1)%n;
        else if(key==UP||key==DOWN||unicode>='0'&&unicode<='9'){
            boolean step=key==UP||key==DOWN;
            int value=step?(digits.charAt(digit)-'0'+(key==UP?1:9))%10:unicode-'0';
            digits=digits.substring(0,digit)+value+digits.substring(digit+1);
            if(!step)digit=(digit+1)%n;
        }
    }
    void draw(Canvas c,String title,String action)throws IOException{
        draw(c,title,action,0);
    }
    void draw(Canvas c,String title,String action,int icon)throws IOException{
        boolean date=digits.length()==8;
        c.drawBitmap(ui.artwork.themeImage("Input_small_image"),0,64,null);
        ui.title(c,title);
        c.drawBitmap(ui.artwork.icon(icon!=0?icon:date?60203:60204),10,80,null);
        int color=ui.artwork.color("Input_text");
        String shown=digits.substring(0,2)+(date?"-":":")+digits.substring(2,4)+(date?"-"+digits.substring(4):"");
        int pitch=date?18:24,left=120-pitch*shown.length()/2;
        for(int i=0;i<shown.length();i++){
            int x=left+i*pitch;
            boolean focus=i==digit+(digit>=2?1:0)+(digit>=4?1:0);
            if(focus){
                ink.setColor(color);
                c.drawRect(x,161,x+pitch,197,ink);
            }
            ui.text(c,shown.substring(i,i+1),x+1,189,date?25:32,focus?0xffffffff:color);
        }
        ui.centered(c,date?"( DD-MM-YYYY )":"( HH:MM )",241,21,color);
        ui.softkeys(c,action,"");
    }
    void save(Bundle b){
        b.putString("phone",phone);b.putString("location",location);b.putString("description",description);
        b.putInt("timedStart",timedStart);b.putInt("timedLength",timedLength);
        b.putBoolean("details",details);b.putInt("recurrence",recurrence);
        b.putInt("duration",duration);b.putBoolean("week",week);b.putBoolean("sunday",sunday);
        b.putString("reminder",Long.toString(reminder));b.putString("reminderDay",reminderDay);
        b.putString("digits",digits);b.putInt("digit",digit);b.putString("origin",origin);b.putInt("originRow",originRow);
    }
    void restore(Bundle b){
        phone=b.getString("phone","");location=b.getString("location","");description=b.getString("description","");
        timedStart=b.getInt("timedStart",480);timedLength=b.getInt("timedLength",30);
        details=b.getBoolean("details");recurrence=b.getInt("recurrence");
        duration=b.getInt("duration",30);week=b.getBoolean("week");sunday=b.getBoolean("sunday");
        reminder=Long.parseLong(b.getString("reminder","0"));reminderDay=b.getString("reminderDay","");
        digits=b.getString("digits","");digit=b.getInt("digit");origin=b.getString("origin","list");originRow=b.getInt("originRow");
    }
}
