package dev.k770.nativeui.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Non-exported receiver for immutable notification decline/hang-up actions. */
public final class PhoneCallActionReceiver extends BroadcastReceiver {
    static final String EXTRA_TOKEN="dev.k770.nativeui.phone.CALL_TOKEN";
    static final String EXTRA_ACTION="dev.k770.nativeui.phone.CALL_ACTION";
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        String action=intent.getStringExtra(EXTRA_ACTION);
        if("decline".equals(action)||"end".equals(action))SonyInCallService.notificationAction(intent.getStringExtra(EXTRA_TOKEN),action);
    }
    static void consumeActivityAction(Intent intent){
        if(intent==null)return;
        String token=intent.getStringExtra(EXTRA_TOKEN),action=intent.getStringExtra(EXTRA_ACTION);
        intent.removeExtra(EXTRA_TOKEN);intent.removeExtra(EXTRA_ACTION);
        // Exported DIAL activity accepts answer only with a per-call random,
        // single-use capability issued in an immutable notification PendingIntent.
        if("answer".equals(action))SonyInCallService.notificationAction(token,action);
    }
}
