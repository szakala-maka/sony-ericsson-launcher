package dev.k770.nativeui.phone;

import android.os.Build;
import android.os.Handler;
import android.telephony.SubscriptionInfo;
import android.telephony.TelephonyManager;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;

public final class UssdPanelTest implements UssdPanel.Host,UssdPanel.Network {
    private static final UssdPanel.Sim A=new UssdPanel.Sim(12,"SIM A"),B=new UssdPanel.Sim(8,"SIM B");
    private final SonyUi ui=new SonyUi();
    private UssdPanel panel=new UssdPanel(ui,this,this,425);
    private boolean allowed=true;
    private int checks,closed,sends,subscription;
    private List<UssdPanel.Sim> sims=Collections.singletonList(A);
    private RuntimeException readError,sendError;
    private UssdPanel.Reply reply;
    private String sent;

    public boolean permissions(){checks++;return allowed;}
    public void close(){closed++;}
    public List<UssdPanel.Sim> sims(){
        if(readError!=null)throw readError;
        return sims;
    }
    public void send(int id,String code,UssdPanel.Reply callback){
        sends++;subscription=id;sent=code;reply=callback;
        if(sendError!=null)throw sendError;
    }
    private void press(int key){panel.key(key,0,0);}
    private void draw()throws IOException{panel.draw(null);}
    private void contains(String text)throws IOException{draw();assert ui.body.contains(text):text;}

    private void validation()throws IOException{
        for(String valid:new String[]{"*102#","*123*4#","*1*002*0*123456#","*0#"})
            assert UssdPanel.valid(valid);
        String max="*"+String.join("",Collections.nCopies(126,"1"))+"#";
        assert UssdPanel.valid(max)&&!UssdPanel.valid(max.replace("#","2#"));
        for(String bad:new String[]{null,"","*","#","*#","102","*102","102#","*123*#","*123**4#",
                "**04*1*2*2#","*#06#","*#*#4636#*#*","*2767*3855#","##002#","#21#","*123#*4#",
                " *102#","*102#\n","*102# ","*1-2#","*12+3#","*12;3#","*12,3#","*\u0661#","*1\0#",
                "tel:*102#","*1#911","*123#extra","*102%23"}){
            assert !UssdPanel.valid(bad);
            panel.open(bad);contains("Unsupported");press(SELECT);
        }
        assert checks==0&&sends==0;
        Build.VERSION.SDK_INT=25;
        panel.open("*102#");contains("Android 8");assert checks==0;
        Build.VERSION.SDK_INT=26;
    }

    private void permissionsAndSims()throws IOException{
        allowed=false;panel.open("*102#");contains("permissions");
        allowed=true;press(LSK);press(SELECT);assert sends==0&&checks==1;
        panel.open("*102#");allowed=false;press(SELECT);contains("permissions");
        allowed=true;press(SELECT);assert sends==0;
        readError=new SecurityException("private");
        panel.open("*102#");contains("permissions");assert !ui.body.contains("private");
        readError=null;sims=Collections.emptyList();
        panel.open("*102#");contains("No active SIM");
        sims=Arrays.asList(A,B);
        panel.open("*123*4#");draw();assert ui.selected==0&&ui.title.equals("Select SIM");
        press(UP);draw();assert ui.selected==1;
        press(SELECT);contains("SIM B");contains("*123*4#");contains("Check the code");contains("Charges");
        assert ui.left.equals("Send")&&ui.right.equals("Cancel");
        panel.key(SELECT,0,1);panel.key(LSK,0,2);press(CALL);
        assert sends==0;
        sims=Collections.singletonList(A);press(LSK);contains("no longer active");assert sends==0;
        panel.open("*102#");press(RSK);press(SELECT);assert sends==0;
        sims=Arrays.asList(A,B);
        panel.open("*123*4#");press(DOWN);press(LSK);
        sims=Arrays.asList(B,A);
        press(LSK);press(SELECT);press(LSK);contains("Waiting");
        assert sends==1&&subscription==B.id&&sent.equals("*123*4#");
        assert ui.left.isEmpty()&&!ui.body.contains(sent);
        panel.reset();assert Handler.timer==null;
    }

    private void longConfirmation()throws IOException{
        String code="*"+String.join("",Collections.nCopies(126,"3"))+"#";
        panel.open(code);draw();assert ui.left.equals("Next")&&ui.scroll==0;
        press(LSK);draw();assert sends==0&&ui.scroll>0&&ui.left.equals("Send");
        panel.key(LSK,0,1);assert sends==0;
        press(LSK);assert sends==1&&sent.equals(code);
        panel.reset();
    }

    private void callbacks()throws IOException{
        panel.open("*102#");press(SELECT);
        assert Handler.delay==425&&Handler.timer!=null;
        Runnable expired=Handler.timer;
        UssdPanel.Reply first=reply;
        press(BACK);assert closed==1&&Handler.timer==null;
        panel.open("*123*4#");press(SELECT);
        int before=ui.redraws;
        first.success("stale");first.failure(-2);expired.run();
        assert ui.redraws==before;
        contains("Waiting");
        UssdPanel.Reply second=reply;
        reply.success("1\r\n2\r3\n4\n5\n6\n7\n8\n9\n10\n11\n12");
        contains("1\n2\n3");contains("Interactive replies");assert Handler.timer==null;
        second.failure(-1);contains("1\n2\n3");
        for(int i=0;i<30;i++)press(DOWN);
        draw();int last=ui.wrap(ui.body,20,230).size()-9;
        assert last>0&&ui.scroll==last;
        press(UP);draw();assert ui.scroll==last-1;
        panel.key(0,'1',0);press(CALL);press(LSK);
        assert closed==2&&sends==2;
        panel.open("*102#");press(LSK);
        Handler.timer.run();reply.success("late");contains("before trying again");
        assert ui.title.contains("timed out")&&ui.scroll==0&&Handler.timer==null;
        press(SELECT);assert sends==3;
        panel.open("*102#");press(SELECT);panel.reset();before=ui.redraws;
        reply.failure(-1);assert ui.redraws==before&&Handler.timer==null;
        panel.open("*102#");press(SELECT);second=reply;
        panel.open("*123*4#");second.success("stale");contains("*123*4#");
        assert Handler.timer==null;
    }

    private void errors()throws IOException{
        panel.open("*102#");press(LSK);reply.failure(-2);contains("service unavailable");
        panel.open("*102#");press(LSK);reply.failure(-1);contains("failed");contains("Interactive");
        panel.open("*102#");press(LSK);reply.success(null);contains("Empty");
        for(RuntimeException ex:new RuntimeException[]{new SecurityException("private"),
                new UnsupportedOperationException("private"),new IllegalStateException("private")}){
            sendError=ex;panel.open("*102#");press(SELECT);draw();
            assert Handler.timer==null&&!ui.body.contains("private")&&ui.left.equals("OK");
            int count=sends;press(LSK);assert count==sends;
        }
    }

    private void androidAdapter()throws IOException{
        panel=new UssdPanel(ui,this);
        panel.open("*102#");contains("No active SIM");
        ui.activity.subscriptions.active=Arrays.asList(new SubscriptionInfo(-1,0,null),
                new SubscriptionInfo(Integer.MAX_VALUE,0,null),new SubscriptionInfo(7,-1,null),
                new SubscriptionInfo(76,0,"Carrier A"),new SubscriptionInfo(19,1,"Carrier B"));
        panel.open("*123*4#");contains("SIM 1 Carrier A\nSIM 2 Carrier B");
        press(DOWN);press(SELECT);contains("SIM 2 Carrier B");
        TelephonyManager base=ui.activity.phone;
        assert base.scoped==null;
        press(SELECT);
        TelephonyManager sim=base.scoped;
        assert base.sent==null&&sim.id==19&&"*123*4#".equals(sim.sent);
        sim.reply.onReceiveUssdResponse(sim,sim.sent,"Balance");
        contains("Balance");
        panel.open("*102#");press(SELECT);press(SELECT);
        sim=base.scoped;
        sim.reply.onReceiveUssdResponseFailed(sim,sim.sent,-2);
        contains("service unavailable");assert Handler.timer==null;
    }

    public static void main(String[] args)throws IOException{
        new UssdPanelTest().validation();
        new UssdPanelTest().permissionsAndSims();
        new UssdPanelTest().longConfirmation();
        new UssdPanelTest().callbacks();
        new UssdPanelTest().errors();
        new UssdPanelTest().androidAdapter();
        System.out.println("PASS USSD validation, permission gates, SIM selection, confirmation, replies, timeout and adapter");
    }
}
