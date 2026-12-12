package dev.k770.nativeui.messages;

/** Host-only regression for the real receiver's stored tracking decoder; no Android instance or modem. */
public final class MessageTrackingTest {
    private static int checks;
    private static void eq(int expected,int actual,String why){checks++;if(expected!=actual)throw new AssertionError(why+": expected "+expected+", got "+actual);}
    public static void main(String[] args){
        eq(0,SmsStatusReceiver.decode(null).length,"missing legacy state is not confirmed");
        eq(0,SmsStatusReceiver.decode("").length,"reports-Off empty delivery state is readable on sent callback");
        eq(0,MessageRules.aggregate(SmsStatusReceiver.decode("")),"reports-Off empty state does not infer a report");
        eq(-1,MessageDispatchPolicy.sentStatus(false,MessageRules.aggregate(SmsStatusReceiver.decode(""))),"successful reports-Off send reduces to STATUS_NONE without a decoder error");
        eq(0,MessageRules.aggregate(SmsStatusReceiver.decode("0,1")),"partial sent callbacks remain pending");
        eq(1,MessageRules.aggregate(SmsStatusReceiver.decode("1,1")),"all sent callbacks succeed");
        eq(-1,MessageRules.aggregate(SmsStatusReceiver.decode("1,-1,0")),"stored failed part dominates");
        eq(32,MessageDispatchPolicy.sentStatus(true,MessageRules.aggregate(SmsStatusReceiver.decode("0,0"))),"reports-On unconfirmed state survives restart");
        eq(0,MessageDispatchPolicy.sentStatus(true,MessageRules.aggregate(SmsStatusReceiver.decode("1,1"))),"early successful delivery survives later sent callback");
        eq(64,MessageDispatchPolicy.sentStatus(true,MessageRules.aggregate(SmsStatusReceiver.decode("1,-1"))),"early failed delivery survives later sent callback");
        System.out.println("Messages stored-tracking checks passed: "+checks+"; actual modem sends: 0");
    }
}
