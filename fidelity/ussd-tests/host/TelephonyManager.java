package android.telephony;

import android.os.Handler;

public class TelephonyManager {
    public static final int USSD_ERROR_SERVICE_UNAVAIL=-2;
    public static class UssdResponseCallback {
        public void onReceiveUssdResponse(TelephonyManager phone,String code,CharSequence value){}
        public void onReceiveUssdResponseFailed(TelephonyManager phone,String code,int error){}
    }
    public int id=-1;
    public String sent;
    public UssdResponseCallback reply;
    public TelephonyManager scoped;
    public TelephonyManager createForSubscriptionId(int value){
        scoped=new TelephonyManager();scoped.id=value;return scoped;
    }
    public void sendUssdRequest(String code,UssdResponseCallback callback,Handler handler){
        assert id>=0&&handler!=null&&sent==null;
        sent=code;reply=callback;
    }
}
