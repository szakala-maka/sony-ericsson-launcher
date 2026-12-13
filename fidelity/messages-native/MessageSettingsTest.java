package dev.k770.nativeui.messages;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Host-only acceptance: persistent settings and the exact production dispatch policy. */
public final class MessageSettingsTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void rejects(Runnable action,String why){try{action.run();throw new AssertionError(why);}catch(IllegalArgumentException expected){checks++;}}
    static final class Preferences {
        final Map<String,Object> disk=new HashMap<>();boolean writable=true;
        SharedPreferences instance(){
            return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},(proxy,method,args)->{
                String name=method.getName();
                if(name.equals("getAll"))return new HashMap<>(disk);
                if(name.equals("registerOnSharedPreferenceChangeListener")||name.equals("unregisterOnSharedPreferenceChangeListener"))return null;
                if(name.equals("contains"))return disk.containsKey(args[0]);
                if(name.startsWith("get"))return disk.containsKey(args[0])?disk.get(args[0]):args[1];
                if(name.equals("edit")){
                    Map<String,Object> pending=new HashMap<>();
                    return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class<?>[]{SharedPreferences.Editor.class},(editor,operation,values)->{
                        if(operation.getName().startsWith("put")){pending.put((String)values[0],values[1]);return editor;}
                        if(operation.getName().equals("remove")){pending.put((String)values[0],null);return editor;}
                        if(operation.getName().equals("commit")||operation.getName().equals("apply")){
                            if(writable)for(Map.Entry<String,Object> entry:pending.entrySet()){
                                if(entry.getValue()==null)disk.remove(entry.getKey());else disk.put(entry.getKey(),entry.getValue());
                            }
                            return writable;
                        }
                        throw new UnsupportedOperationException(operation.getName());
                    });
                }
                throw new UnsupportedOperationException(name);
            });
        }
    }
    private static final class Modem implements MessageDispatchPolicy.Transport<String> {
        int calls;boolean multipart;String address,centre,body,sent,delivered;
        ArrayList<String> parts,sentParts,deliveryParts;
        public void text(String address,String centre,String body,String sent,String delivered){calls++;this.address=address;this.centre=centre;this.body=body;this.sent=sent;this.delivered=delivered;}
        public void multipart(String address,String centre,ArrayList<String> parts,ArrayList<String> sent,ArrayList<String> delivered){calls++;multipart=true;this.address=address;this.centre=centre;this.parts=parts;sentParts=sent;deliveryParts=delivered;}
    }
    private static ArrayList<String> list(String... values){return new ArrayList<>(Arrays.asList(values));}
    public static void main(String[] args){
        Preferences file=new Preferences();MessageSettings settings=new MessageSettings(file.instance());
        check(settings.reports(),"existing send behavior retains delivery reports by default");
        check(settings.alerts(),"incoming alerts remain enabled by default");
        eq("",settings.serviceCentre(),"no invented carrier SMSC");eq("",settings.voicemail(),"no invented voicemail number");
        check(settings.choice()==MessageTones.DEFAULT,"unmodified installs keep original channel");
        for(int i=0;i<=MessageTones.DEFAULT;i++){
            settings.choice(i);
            check(new MessageSettings(file.instance()).choice()==i,"stable tone "+i);
        }
        settings.choice(MessageTones.OFF);
        check(!settings.alerts(),"Off disables notifications");
        settings.choice(MessageTones.SILENT);
        check(settings.alerts()&&settings.tone()==MessageTones.SILENT,"silent alerts still arrive");
        settings.choice(MessageTones.DEFAULT);
        check(MessageTones.lookup("other")==MessageTones.DEFAULT,"unrecognized tone cannot inject resource");
        String[] entries={"Msg_Sett_SMS","Msg_Sett_SMS_ServiceCentre","Msg_Sett_Unified_DeliveryReport","Msg_Sett_VoiceMail","Msg_Sett_MessageAlert"};
        for(String entry:entries)check(MessageSettingsPolicy.handles(entry),"exact original route "+entry);
        for(String entry:new String[]{"Msg_Sett_MMS","Msg_Email_Settings","Msg_Sett_SMS_DeliveryReport","msg_sett_sms","Msg_Sett_CB",null})check(!MessageSettingsPolicy.handles(entry),"do not invent unsupported route "+entry);
        eq("MENU_MSG_SMS_SETTINGS_TXT",MessageSettingsPolicy.labelSymbol(entries[1]),"connectivity SMSC leaf retains original Text message symbol");
        eq("MSG_UI_DELIVERY_REPORT_TXT",MessageSettingsPolicy.labelSymbol(entries[2]),"delivery label uses original source symbol");
        eq("SMS_UI_VOICEMAIL_MENU_SET_VM_NO_TXT",MessageSettingsPolicy.labelSymbol(entries[3]),"voicemail label uses original source symbol");
        eq(null,MessageSettingsPolicy.serviceCentre("  "),"Network default means a null scAddress");
        eq("+401234",MessageSettingsPolicy.serviceCentre(" +40 (12)-34 "),"SMSC formatting normalizes");
        for(String input:new String[]{"*123#","123,456","123;456","+","sms:123","12\n34","１２３"})rejects(()->settings.serviceCentre(input),"unsafe SMSC rejected: "+input);
        eq("",settings.serviceCentre(),"invalid input never overwrites stored SMSC");
        settings.serviceCentre("+40 (123) 456");settings.voicemail("*86");settings.reports(false);settings.alerts(false);
        MessageSettings reopened=new MessageSettings(file.instance());
        eq("+40123456",reopened.serviceCentre(),"SMSC persists across store instances");eq("*86",reopened.voicemail(),"voicemail persists");
        check(!reopened.reports()&&!reopened.alerts(),"toggles persist across instances");
        eq("*86",MessageSettingsPolicy.voicemailToDial(reopened.voicemail(),"999"),"app voicemail overrides SIM value");
        eq("901",MessageSettingsPolicy.voicemailToDial("","901"),"SIM lookup used when app override absent");
        eq("",MessageSettingsPolicy.voicemailToDial("",null),"no number opens empty dial editor");
        eq("",MessageSettingsPolicy.voicemailToDial("","tel:901"),"unsafe SIM value does not enter dial editor");
        for(String input:new String[]{"tel:123","123;45","123,456","abc","+","*#","12\n34"})rejects(()->settings.voicemail(input),"unsupported voicemail syntax rejected");
        eq("*86",settings.voicemail(),"failed edit preserves previous voicemail");
        MessageDispatchPolicy frozen=reopened.dispatchPolicy();
        settings.reports(true);settings.serviceCentre("");
        Modem single=new Modem();frozen.dispatch(single,"5554",list("hello"),list("sent-0"),null);
        eq(1,single.calls,"explicit single dispatch occurs once");check(!single.multipart,"one part uses sendTextMessage branch");
        eq("+40123456",single.centre,"saved override is forwarded as scAddress");eq("5554",single.address,"recipient preserved");eq("hello",single.body,"text preserved");
        eq("sent-0",single.sent,"reports Off retains sent callback");eq(null,single.delivered,"reports Off supplies null delivery callback");
        check(!frozen.deliveryReports,"later settings edits cannot change pending dispatch tracking");
        Modem multi=new Modem();frozen.dispatch(multi,"5554",list("one","two"),list("s0","s1"),list("ignored0","ignored1"));
        check(multi.multipart,"multiple parts use multipart branch");eq(null,multi.deliveryParts,"reports Off supplies null multipart delivery list");eq(2,multi.sentParts.size(),"all parts still have sent tracking");
        eq("+40123456",multi.centre,"multipart forwards same app SMSC");
        MessageDispatchPolicy current=settings.dispatchPolicy();Modem normal=new Modem();current.dispatch(normal,"5554",list("one"),list("s0"),list("d0"));
        eq(null,normal.centre,"Network default forwards null scAddress");eq("d0",normal.delivered,"reports On forwards single delivery callback");
        Modem trackedMulti=new Modem();current.dispatch(trackedMulti,"5554",list("one","two"),list("s0","s1"),list("d0","d1"));
        eq(list("d0","d1"),trackedMulti.deliveryParts,"reports On forwards all multipart delivery callbacks");
        Modem denied=new Modem();
        rejects(()->current.dispatch(denied,"5554",list("one","two"),list("s0"),list("d0","d1")),"incomplete send tracking blocks dispatch");
        rejects(()->current.dispatch(denied,"5554",list("one","two"),list("s0","s1"),list("d0")),"incomplete delivery tracking blocks dispatch");
        rejects(()->current.dispatch(denied,"5554",list(),list(),list()),"empty parts never dispatch");eq(0,denied.calls,"invalid tracking makes no transport call");
        eq(-1,MessageDispatchPolicy.sentStatus(false,0),"reports Off is STATUS_NONE, never pending or delivered");
        eq(-1,MessageDispatchPolicy.sentStatus(false,1),"reports Off cannot infer delivery from unrelated data");
        eq(32,MessageDispatchPolicy.sentStatus(true,0),"requested report remains unconfirmed");
        eq(0,MessageDispatchPolicy.sentStatus(true,1),"early positive delivery survives later sent acknowledgement");
        eq(64,MessageDispatchPolicy.sentStatus(true,-1),"early negative delivery survives later sent acknowledgement");
        settings.voicemail("");eq("",settings.voicemail(),"explicit SIM/default clears only app voicemail override");
        file.writable=false;
        try{settings.alerts(true);throw new AssertionError("storage failure must be visible");}catch(IllegalStateException expected){checks++;}
        check(!new MessageSettings(file.instance()).alerts(),"failed persistence does not claim successful durable toggle");
        System.out.println("Messages settings/dispatch checks passed: "+checks+"; actual modem sends: 0");
    }
}
