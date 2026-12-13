package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.util.Arrays;
import java.util.List;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

public final class BookFixture implements ContactPanel.Source {
    public boolean missing,limited;
    public int saves,edits;
    private ContactCard saved;
    private PhoneData.Result<Boolean> pending;
    @Override public BookOptions.Radio radio(){
        return new BookOptions.Radio(){
            public List<SimBook.Entry> entries(boolean service){
                if(service)return Arrays.asList(new SimBook.Entry(1,"Help","5550180"));
                return Arrays.asList(new SimBook.Entry(1,"Mia","5550141"),
                        new SimBook.Entry(2,"Leo","5550142"),new SimBook.Entry(2,"No number",""));
            }
            public List<String> emergency(){return Arrays.asList("5550190","5550191");}
        };
    }
    public boolean copiedSim(){
        return saved!=null&&saved.source()==null&&"Mia".equals(saved.name)&&saved.numbers.size()==1
                &&"5550141".equals(saved.numbers.get(0).value)&&saved.numbers.get(0).type==2
                &&saved.numbers.get(0).rowId()==0;
    }
    public SonyPhoneApp create(SonyUi ui){
        VoiceCall.Source calls=new VoiceCall.Source(){
            public VoiceCall read(){return null;}
            public String endReason(){return "";}
            public String perform(VoiceCall call,VoiceCall.Action action,char tone){throw new AssertionError(action);}
        };
        return new SonyPhoneApp(ui,null,calls,null,this);
    }
    public void contacts(PhoneData.Result<List<PhoneData.Contact>> result){
        PhoneData.Contact a=new PhoneData.Contact(91,"Amy","amy");
        a.numbers.add(new PhoneData.Number(100,77,"5550100",2));
        a.numbers.add(new PhoneData.Number(101,77,"5550101",3));
        PhoneData.Contact e=new PhoneData.Contact(92,"Eva","eva");
        e.numbers.add(new PhoneData.Number(110,88,"5550198",2));
        result.done(Arrays.asList(a,e,new PhoneData.Contact(93,"\u0418\u0432\u0430\u043d","ivan")),null);
    }
    public void load(PhoneData.Contact who,PhoneData.Result<ContactCard> result){
        if(missing||limited){result.done(null,missing?"Missing":null);return;}
        try{
            Constructor<ContactCardStore.Source> constructor=ContactCardStore.Source.class
                    .getDeclaredConstructor(PhoneData.Contact.class,long.class,long.class);
            constructor.setAccessible(true);
            ContactCardStore.Source baseline=constructor.newInstance(who,77L,1L);
            Field initial=ContactCardStore.Source.class.getDeclaredField("initial");
            initial.setAccessible(true);
            ContactCard card=(ContactCard)initial.get(baseline);
            card.name=who.name;card.title="Designer";card.company="Studio";
            card.email="amy@example.invalid";card.web="example.invalid";
            card.work[0]="Main Street";card.home[1]="Lund";
            card.note="Example";card.birthday="--02-29";
            for(PhoneData.Number n:who.numbers)card.numbers.add(new ContactCard.Tel(n.value,n.type,n.dataId));
            result.done(card.copy(),null);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    public void media(PhoneData.Contact who,PhoneData.Result<ContactMedia> result){result.done(null,null);}
    public void save(ContactCard snapshot,PhoneData.Result<Boolean> result){saves++;saved=snapshot;pending=result;}
    public boolean androidEdit(PhoneData.Contact who){edits++;return true;}
    public void finish(boolean success){PhoneData.Result<Boolean> callback=pending;pending=null;callback.done(success,success?null:"Changed");}
    public boolean imported(){
        return saved!=null&&saved.source()==null&&"Amy".equals(saved.name)&&saved.numbers.size()==1
                &&"5550100".equals(saved.numbers.get(0).value)&&saved.numbers.get(0).rowId()==0
                &&saved.note.isEmpty()&&saved.email.isEmpty()&&saved.company.isEmpty();
    }
    public boolean correct(){
        return saved!=null&&"A".equals(saved.name)&&saved.numbers.size()==2
            &&"000".equals(saved.numbers.get(0).value)&&saved.numbers.get(0).type==2
            &&"001".equals(saved.numbers.get(1).value)&&saved.numbers.get(1).type==3
            &&"D".equals(saved.title)&&"G".equals(saved.work[0])&&"2004-02-29".equals(saved.birthday);
    }
}
