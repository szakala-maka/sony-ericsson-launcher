package dev.k770.nativeui.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import static dev.k770.nativeui.SonyApp.*;

/** A single, explicitly confirmed carrier request. All methods and replies run on the UI thread. */
final class UssdPanel {
    interface Host {
        boolean permissions(); // CALL_PHONE and READ_PHONE_STATE
        void close();
    }
    interface Network {
        List<Sim> sims();
        void send(int subscriptionId,String code,Reply reply);
    }
    interface Reply {
        void success(CharSequence text);
        void failure(int androidFailureCode);
    }
    static final class Sim {
        final int id;
        final String label;
        Sim(int id,String label){this.id=id;this.label=label;}
    }

    private enum Page { CLOSED, PICK, CONFIRM, WAIT, RESULT }
    private static final Pattern CODE=Pattern.compile("\\*[0-9]+(?:\\*[0-9]+)*#");
    private static final String PERMISSIONS="Phone permissions are needed. After granting access, enter the request again.";
    private static final String INTERACTIVE="Interactive replies are not supported.";
    private static final String UNKNOWN="Check with your carrier before trying again.";
    private final SonyUi ui;
    private final Host host;
    private final Network network;
    private final long timeoutMs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final List<Sim> choices=new ArrayList<>();
    private Page page=Page.CLOSED;
    private int selected,scroll;
    private String code="",title="",body="";
    private Request pending;

    UssdPanel(SonyUi ui,Host host){
        this(ui,host,new AndroidNetwork(ui.activity),60_000);
    }
    UssdPanel(SonyUi ui,Host host,Network network,long timeoutMs){
        this.ui=ui;this.host=host;this.network=network;this.timeoutMs=timeoutMs;
    }

    static boolean valid(String number){
        // No normalization, embedded #, secret-code syntax, reset commands or empty fields.
        return number!=null&&number.length()<=128&&!number.startsWith("*2767*")&&CODE.matcher(number).matches();
    }

    void reset(){
        if(pending!=null){
            main.removeCallbacks(pending);
            pending.owner=null;
            pending=null;
        }
        page=Page.CLOSED;
        choices.clear();selected=scroll=0;
        code=title=body="";
    }

    void open(String number){
        reset();
        if(!valid(number)){result("USSD","Unsupported service code.");return;}
        if(Build.VERSION.SDK_INT<26){result("USSD","USSD requires Android 8 or later.");return;}
        try{
            if(!host.permissions()){result("USSD",PERMISSIONS);return;}
            choices.addAll(network.sims());
            if(choices.isEmpty()){result("USSD","No active SIM available.");return;}
            code=number;
            if(choices.size()>1){page=Page.PICK;ui.invalidate();}
            else confirm();
        }catch(SecurityException denied){result("USSD",PERMISSIONS);}
        catch(RuntimeException unavailable){result("USSD","SIM information unavailable.");}
    }

    private void confirm(){
        page=Page.CONFIRM;
        title="Send USSD?";
        body="Check the code.\nCharges may apply.\n"+choices.get(selected).label+"\n"+code;
        scroll=0;ui.invalidate();
    }

    private void send(){
        Sim chosen=choices.get(selected);
        try{
            if(!host.permissions()){result("USSD",PERMISSIONS);return;}
            // Never substitute a different SIM if the list changed during review.
            boolean active=false;
            for(Sim sim:network.sims())if(sim.id==chosen.id)active=true;
            if(!active){result("USSD","Selected SIM no longer active. Request not sent.");return;}
        }catch(SecurityException denied){result("USSD",PERMISSIONS);return;}
        catch(RuntimeException unavailable){result("USSD","Cannot verify SIM. Request not sent.");return;}

        String request=code;
        reset();
        page=Page.WAIT;
        title="USSD";body="Waiting for network...\nClosing this screen does not cancel the request.";
        ui.invalidate();
        Request callback=new Request(this);
        pending=callback;
        main.postDelayed(callback,timeoutMs);
        try{network.send(chosen.id,request,callback);}
        catch(SecurityException denied){if(pending==callback)result("USSD",PERMISSIONS);}
        catch(UnsupportedOperationException unsupported){if(pending==callback)result("USSD","USSD unavailable on this device.");}
        catch(RuntimeException failed){if(pending==callback)result("USSD","Network error. "+UNKNOWN);}
    }

    private void result(String heading,String message){
        reset();
        page=Page.RESULT;
        title=heading;body=message;
        ui.invalidate();
    }

    // Android cannot cancel a sent request. Detach on close, replacement, timeout or first reply.
    private static final class Request implements Reply,Runnable {
        private UssdPanel owner;
        Request(UssdPanel owner){this.owner=owner;}
        @Override public void run(){
            if(owner!=null)owner.result("USSD timed out","No response received. "+UNKNOWN);
        }
        @Override public void success(CharSequence text){
            if(owner==null)return;
            String value=text==null?"":text.toString().replace("\r\n","\n").replace('\r','\n');
            if(value.trim().isEmpty())value="Empty network response. "+UNKNOWN;
            owner.result("USSD response",value+"\n\n"+INTERACTIVE);
        }
        @Override public void failure(int error){
            if(owner==null)return;
            String reason=error==TelephonyManager.USSD_ERROR_SERVICE_UNAVAIL
                    ?"Network service unavailable.":"USSD request failed.";
            owner.result("USSD",reason+" "+UNKNOWN+"\n\n"+INTERACTIVE);
        }
    }

    private String label(String english){
        try{return ui.text(english);}catch(IOException missing){return english;}
    }
    // Keep the end of long codes visible when authorizing a request.
    private int lastScroll(){return Math.max(0,ui.wrap(body,20,230).size()-9);}
    void draw(Canvas c)throws IOException{
        if(page==Page.CLOSED)return;
        if(page==Page.PICK){
            List<String> rows=new ArrayList<>();
            for(Sim sim:choices)rows.add(sim.label);
            ui.list(c,"Select SIM",rows,selected,label("Select"),label("Cancel"));
            return;
        }
        String left=page==Page.RESULT?label("OK"):"";
        if(page==Page.CONFIRM)left=label(scroll<lastScroll()?"Next":"Send");
        ui.message(c,title,body,scroll,left,label(page==Page.CONFIRM?"Cancel":"Back"));
    }

    void key(int key,int unicode,int repeat){
        if(page==Page.CLOSED)return;
        if(key==UP||key==DOWN){
            int delta=key==UP?-1:1;
            if(page==Page.PICK)selected=(selected+delta+choices.size())%choices.size();
            else{
                scroll=Math.max(0,Math.min(lastScroll(),scroll+delta));
            }
            ui.invalidate();return;
        }
        if(repeat!=0)return;
        boolean select=key==LSK||key==SELECT;
        if(key==BACK||key==RSK||key==END||select&&page==Page.RESULT){
            reset();host.close();
        }else if(select&&page==Page.PICK)confirm();
        else if(select&&page==Page.CONFIRM){
            int last=lastScroll();
            if(scroll<last){scroll=Math.min(last,scroll+8);ui.invalidate();}
            else send();
        }
    }

    private static final class AndroidNetwork implements Network {
        private final Context context;
        AndroidNetwork(Context context){this.context=context;}
        @Override public List<Sim> sims(){
            SubscriptionManager manager=context.getSystemService(SubscriptionManager.class);
            if(manager==null)throw new UnsupportedOperationException();
            if(context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new SecurityException();
            List<SubscriptionInfo> active=manager.getActiveSubscriptionInfoList();
            List<Sim> result=new ArrayList<>();
            if(active!=null)for(SubscriptionInfo info:active){
                int id=info.getSubscriptionId(),slot=info.getSimSlotIndex();
                if(id<0||id==SubscriptionManager.DEFAULT_SUBSCRIPTION_ID||slot<0)continue;
                CharSequence name=info.getDisplayName();
                result.add(new Sim(id,"SIM "+(slot+1)+(name==null?"":" "+name)));
            }
            return result;
        }
        @Override public void send(int subscriptionId,String code,Reply reply){
            TelephonyManager manager=context.getSystemService(TelephonyManager.class);
            if(manager==null)throw new UnsupportedOperationException();
            TelephonyManager sim=manager.createForSubscriptionId(subscriptionId);
            if(sim==null)throw new UnsupportedOperationException();
            if(context.checkSelfPermission(android.Manifest.permission.CALL_PHONE)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new SecurityException();
            sim.sendUssdRequest(code,callback(reply),new Handler(Looper.getMainLooper()));
        }
        // A delayed framework callback should not hold the Activity through AndroidNetwork.
        private static TelephonyManager.UssdResponseCallback callback(Reply reply){
            return new TelephonyManager.UssdResponseCallback(){
                @Override public void onReceiveUssdResponse(TelephonyManager phone,String request,CharSequence response){
                    reply.success(response);
                }
                @Override public void onReceiveUssdResponseFailed(TelephonyManager phone,String request,int failureCode){
                    reply.failure(failureCode);
                }
            };
        }
    }
}
