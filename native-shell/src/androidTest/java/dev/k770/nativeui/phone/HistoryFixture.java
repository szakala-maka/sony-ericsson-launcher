package dev.k770.nativeui.phone;

import android.provider.CallLog.Calls;
import dev.k770.nativeui.SonyUi;
import java.util.ArrayList;
import java.util.List;

public final class HistoryFixture implements CallHistory.Source {
    private static final long DATE=1748868000000L;
    private final List<PhoneData.Recent> items=new ArrayList<>();
    private final List<Runnable> delayed=new ArrayList<>();
    public boolean grant=true,delay,fail;
    public int requests,lastType;
    public SonyPhoneApp create(SonyUi ui){return new SonyPhoneApp(ui,this);}
    public void populate(){
        items.clear();
        add(1,"Avery Lane","+1 (202) 555-0144",Calls.MISSED_TYPE);
        add(2,"Jordan Hale","+12025550129",Calls.OUTGOING_TYPE);
        items.add(new PhoneData.Recent(3,"HIDDEN_NAME","5559999",Calls.INCOMING_TYPE,
                Calls.PRESENTATION_RESTRICTED,DATE-1800000,39));
        add(4,"A long test label for the moving selection","+12025550102",Calls.INCOMING_TYPE);
        add(5,"Sam Rivera","+12025550130",Calls.MISSED_TYPE);
        add(6,"","+12025550140",Calls.OUTGOING_TYPE);
        add(7,"","-1",Calls.REJECTED_TYPE);
        if(!items.get(2).name.isEmpty()||!items.get(2).number.isEmpty()
                ||!items.get(2).target().isEmpty()||!items.get(6).target().isEmpty())
            throw new AssertionError("withheld data or sentinel kept");
    }
    private void add(long id,String name,String number,int type){
        items.add(new PhoneData.Recent(id,name,number,type,Calls.PRESENTATION_ALLOWED,
                DATE-id*600000,type==Calls.MISSED_TYPE?0:143));
    }
    public void prepend(){
        items.add(0,new PhoneData.Recent(8,"Pat Green","5550149",Calls.MISSED_TYPE,
                Calls.PRESENTATION_ALLOWED,DATE,0));
    }
    public void remove(long id){items.removeIf(item->item.id==id);}
    public void clear(){items.clear();}
    public boolean allowed(){return grant;}
    public void request(){requests++;}
    public void query(int type, PhoneData.Result<List<PhoneData.Recent>> done){
        lastType=type;
        List<PhoneData.Recent> rows=new ArrayList<>();
        for(PhoneData.Recent row:items)if(type==0||type==row.type)rows.add(row);
        Runnable result=()->done.done(rows,fail?"Read error":null);
        if(delay)delayed.add(result);else result.run();
    }
    public void complete(int index){delayed.remove(index).run();}
}
