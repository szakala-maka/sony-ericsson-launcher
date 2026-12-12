package dev.k770.nativeui.settings;

import java.time.*;

/** Edits civil fields in their displayed order. Incomplete digits never reach the clock service. */
final class ClockDraft {
    static final String[] DATES={"DD-MMM-YYYY","DD-MM-YYYY","DD.MM.YYYY","DD/MM/YYYY",
            "MM/DD/YYYY","YYYY-MM-DD","YYYY/MM/DD","YYYYMMDD","DD-MM-YY","DD.MM.YY","DD/MM/YY","MM/DD/YY","YY-MM-DD"};
    static final String[] TIMES={"24 hours","12 hours","Android default"};
    static final String[] MONTHS={"Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
    final boolean date;
    int year,month,day,hour,minute,index;
    boolean wide,complete;
    int pattern;
    String pending="";
    ClockDraft(boolean date,LocalDateTime now,boolean wide,int pattern){
        this.date=date;this.wide=wide;this.pattern=pattern;
        year=now.getYear();month=now.getMonthValue();day=now.getDayOfMonth();
        hour=now.getHour();minute=now.getMinute();
    }
    static String two(int value){return value<10?"0"+value:Integer.toString(value);}
    String format(){return date?DATES[pattern]:wide?"HH:MM":"HH:MM am/pm";}
    String[] tokens(){
        if(!date)return wide?new String[]{"HH","mm"}:new String[]{"HH","mm","a"};
        return pattern==7?new String[]{"YYYY","MM","DD"}:format().split("[-./]");
    }
    String separator(int i){
        if(!date)return i==0?":":" ";
        return pattern==7?"":format().substring(tokens()[0].length(),tokens()[0].length()+1);
    }
    String value(String token){
        switch(token){
            case "YYYY":return Integer.toString(year);
            case "YY":return two(year%100);
            case "MMM":return MONTHS[month-1];
            case "MM":return two(month);
            case "DD":return two(day);
            case "HH":return two(wide?hour:(hour+11)%12+1);
            case "mm":return two(minute);
            default:return hour>=12?"pm":"am";
        }
    }
    String display(){
        String[] parts=tokens();StringBuilder text=new StringBuilder();
        for(int i=0;i<parts.length;i++){
            if(i!=0)text.append(separator(i-1));
            text.append(value(parts[i]));
        }
        return text.toString();
    }
    void move(int delta){complete=false;pending="";index=Math.floorMod(index+delta,tokens().length);}
    void step(int delta){
        complete=false;pending="";
        switch(tokens()[index]){
            case "YYYY":case "YY":year=2000+Math.floorMod(year-2000+delta,100);break;
            case "MMM":case "MM":month=Math.floorMod(month-1+delta,12)+1;break;
            case "DD":day=Math.floorMod(day-1+delta,YearMonth.of(year,month).lengthOfMonth())+1;return;
            case "HH":hour=wide?Math.floorMod(hour+delta,24):hour/12*12+Math.floorMod(hour%12+delta,12);return;
            case "mm":minute=Math.floorMod(minute+delta,60);return;
            default:hour=(hour+12)%24;return;
        }
        day=Math.min(day,YearMonth.of(year,month).lengthOfMonth());
    }
    boolean digit(int n){
        if(complete){index=0;complete=false;}
        String token=tokens()[index];
        if(token.equals("a")){
            if(n!=1&&n!=2)return false;
            hour=hour%12+12*(n-1);complete=true;return true;
        }
        pending+=n;
        if(pending.length()<(token.equals("YYYY")?4:2))return true;
        int v=Integer.parseInt(pending);pending="";
        switch(token){
            case "YY":year=2000+v;break;
            case "YYYY":if(v<2000||v>2099)return false;year=v;break;
            case "MMM":case "MM":if(v<1||v>12)return false;month=v;break;
            case "DD":if(v<1||v>31)return false;day=v;break;
            case "HH":
                if(wide?v>23:v<1||v>12)return false;
                hour=wide?v:hour/12*12+v%12;break;
            case "mm":if(v>59)return false;minute=v;break;
            default:return false;
        }
        if(index+1<tokens().length)index++;else complete=true;
        return true;
    }
    String canonical(){
        if(!pending.isEmpty())throw new IllegalArgumentException("Complete the selected field.");
        if(!date)return two(hour)+two(minute);
        try{LocalDate.of(year,month,day);}catch(DateTimeException invalid){throw new IllegalArgumentException("Check the date.");}
        return Integer.toString(year)+two(month)+two(day);
    }
    static long epoch(String value,boolean date,ZonedDateTime now){
        if(!value.matches(date?"[0-9]{8}":"[0-9]{4}"))throw new IllegalArgumentException("Invalid entry.");
        LocalDateTime target;
        if(date){
            LocalDate day=LocalDate.parse(value,java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
            target=LocalDateTime.of(day,now.toLocalTime());
        }else target=LocalDateTime.of(now.toLocalDate(),LocalTime.of(
                Integer.parseInt(value.substring(0,2)),Integer.parseInt(value.substring(2))));
        java.util.List<ZoneOffset> offsets=now.getZone().getRules().getValidOffsets(target);
        if(offsets.isEmpty())throw new IllegalArgumentException("This time is skipped by daylight saving.");
        if(offsets.size()>1)throw new IllegalArgumentException("Ambiguous daylight saving time. Choose another time.");
        return SettingsPolicy.clock(target.toInstant(offsets.get(0)).toEpochMilli());
    }
    static String offset(int minutes){
        int n=Math.abs(minutes);
        return n==0?"GMT":"GMT"+(minutes<0?"-":"+")+(n/60)+"."+two(n%60)+"h";
    }
}
