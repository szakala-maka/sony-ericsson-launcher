package dev.k770.nativeui.settings;

import java.time.*;

public final class ClockDraftTest {
    private static int count;
    private static void check(boolean value){
        if(!value)throw new AssertionError("Clock check "+count);
        count++;
    }
    private static void rejected(Runnable action){
        try{action.run();throw new AssertionError("invalid input accepted");}
        catch(IllegalArgumentException|DateTimeException expected){count++;}
    }
    private static void digits(ClockDraft d,String value){
        for(char key:value.toCharArray())check(d.digit(key-'0'));
    }
    public static void main(String[] args){
        LocalDateTime start=LocalDateTime.of(2026,12,1,20,26);
        for(int i=0;i<ClockDraft.DATES.length;i++){
            ClockDraft date=new ClockDraft(true,start,true,i);
            check(date.canonical().equals("20261201"));
            String out=date.display();
            check(out.contains("01")&&out.contains("26"));
            String order=date.tokens()[0];
            digits(date,order.equals("DD")?"2902":order.equals("MM")?"0229":"");
            digits(date,date.format().contains("YYYY")?"2028":"28");
            if(order.startsWith("Y"))digits(date,"0229");
            check("20280229".equals(date.canonical()));
        }
        ClockDraft d=new ClockDraft(true,start,true,0);
        digits(d,"31022027");rejected(d::canonical);
        d.step(1);check("20280229".equals(d.canonical()));
        d.step(1);check(d.day==28);
        d.move(1);check(d.index==0);d.step(1);check(d.day==1);
        for(int minute=0;minute<1440;minute++){
            LocalDateTime now=start.withHour(minute/60).withMinute(minute%60);
            ClockDraft a=new ClockDraft(false,now,true,0);
            ClockDraft b=new ClockDraft(false,now,false,0);
            check(a.canonical().equals(b.canonical()));
            check(b.display().endsWith(minute>=720?" pm":" am"));
            check(a.display().replace(":","").equals(a.canonical()));
        }
        ClockDraft t=new ClockDraft(false,start,true,0);
        digits(t,"1");rejected(t::canonical);digits(t,"347");check(t.canonical().equals("1347"));
        t.move(-1);digits(t,"2");check(!t.digit(4));check(t.hour==13);
        t.wide=false;digits(t,"12001");check(t.canonical().equals("0000"));
        t.step(1);check(t.canonical().equals("1200"));
        ZonedDateTime z=ZonedDateTime.of(2026,3,8,1,10,5,0,ZoneId.of("America/New_York"));
        rejected(()->ClockDraft.epoch("0230",false,z));
        rejected(()->ClockDraft.epoch("0130",false,z.withMonth(11).withDayOfMonth(1)));
        rejected(()->ClockDraft.epoch("20260229",true,z));
        check(ClockDraft.epoch("1347",false,z)==z.withHour(13).withMinute(47).withSecond(0).toInstant().toEpochMilli());
        check(ClockDraft.epoch("20280229",true,z)==z.withYear(2028).withMonth(2).withDayOfMonth(29).toInstant().toEpochMilli());
        check(ClockDraft.offset(-210).equals("GMT-3.30h"));
        check(ClockDraft.offset(345).equals("GMT+5.45h"));
        check(ClockDraft.offset(0).equals("GMT"));
        System.out.println("PASS "+count+" clock checks");
    }
}
