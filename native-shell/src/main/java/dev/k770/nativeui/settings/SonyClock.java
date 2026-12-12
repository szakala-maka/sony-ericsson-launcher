package dev.k770.nativeui.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Launcher display formats. Changing a format never writes Android time or date. */
public final class SonyClock {
    private SonyClock(){}
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("sony-clock",Context.MODE_PRIVATE);}
    static int choice(Context context,boolean date){
        int index=prefs(context).getInt(date?"date":"time",date?0:2);
        return index>=0&&index<(date?ClockDraft.DATES:ClockDraft.TIMES).length?index:0;
    }
    public static boolean wide(Context context){
        int choice=choice(context,false);
        return choice==0||choice==2&&DateFormat.is24HourFormat(context);
    }
    static LocalDateTime at(long millis){return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis),ZoneId.systemDefault());}
    public static String time(Context context,long millis,boolean suffix){
        LocalDateTime now=at(millis);
        int h=now.getHour();boolean wide=wide(context);
        return ClockDraft.two(wide?h:(h+11)%12+1)+":"+ClockDraft.two(now.getMinute())
                +(!wide&&suffix?(h<12?" am":" pm"):"");
    }
    public static String date(Context context,long millis){
        return new ClockDraft(true,at(millis),true,choice(context,true)).display();
    }
}
