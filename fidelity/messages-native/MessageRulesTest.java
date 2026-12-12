package dev.k770.nativeui.messages;

/** Host-only acceptance checks. No Android classes, modem, network, or external messages. */
public final class MessageRulesTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    public static void main(String[] args){
        eq("+40123456789",MessageRules.recipient(" +40 (123) 456-789 "),"international display punctuation");
        eq("5554",MessageRules.recipient("5554"),"emulator destination");
        eq("12345",MessageRules.recipient("12345"),"short-code recipient remains an explicit send choice");
        String[] unsafe={null,""," ","+","++123","123+4","5554;5556","5554,5556","5554\n5556","5554\t5556","*123#","123p45","123w45","tel:5554","a5554","５５５４","5554?body=hidden","5554@example.com","12345678901234567890123456789012345"};
        for(String input:unsafe)eq(null,MessageRules.recipient(input),"reject unsafe or unsupported address "+input);
        check(MessageRules.canSend("5554","Hello"),"ordinary message can be explicitly sent");
        check(MessageRules.canSend("5554","Line one\nLine two"),"message preserves newlines");
        check(MessageRules.canSend("5554","\uD83D\uDCAC"),"non-GSM Unicode content accepted for SmsManager division");
        check(!MessageRules.canSend("5554",null),"no null-body send");
        check(!MessageRules.canSend("5554"," \n\t "),"no blank-body send");
        check(!MessageRules.canSend("5554","\u2029"),"paragraph separator from SMS input is not a nonblank message");
        check(!MessageRules.canSend("5554"," \n\u2029\t"),"mixed input separators cannot bypass blank-body guard");
        check(!MessageRules.canSend("5554","\u00a0\u202f"),"Unicode spaces alone do not form a nonblank SMS");
        check(MessageRules.canSend("5554","\u2029Text"),"paragraph separator with actual message text is allowed");
        check(!MessageRules.canSend("5554,5556","Hello"),"no accidental group-send");
        StringBuilder text=new StringBuilder();for(int i=0;i<4000;i++)text.append('a');
        check(MessageRules.canSend("5554",text.toString()),"maximum editor body accepted");
        check(!MessageRules.canSend("5554",text+"a"),"oversize external content cannot bypass editor limit");
        eq(0,MessageRules.aggregate(new int[]{0,0,0}),"all parts queued");
        eq(0,MessageRules.aggregate(new int[]{0,1,0}),"out-of-order middle acknowledgement is incomplete");
        eq(0,MessageRules.aggregate(new int[]{1,1,0}),"multipart must await final part");
        eq(1,MessageRules.aggregate(new int[]{1,1,1}),"all modem acknowledgements required for sent");
        eq(-1,MessageRules.aggregate(new int[]{1,-1,0}),"partial failure dominates pending parts");
        eq(-1,MessageRules.aggregate(new int[]{1,1,-1}),"late failure cannot become success");
        eq(-1,MessageRules.aggregate(new int[]{-1,1,1}),"successful other parts do not erase failure");
        eq(1,MessageRules.aggregate(new int[]{1}),"single-part complete");
        eq(0,MessageRules.aggregate(new int[0]),"missing tracking is not success");
        eq(0,MessageRules.aggregate(null),"missing tracking never confirms delivery");
        eq("Radio is off",MessageRules.sentError(2,0),"airplane mode feedback");
        eq("No service",MessageRules.sentError(4,0),"unavailable network feedback");
        eq("Default SMS app unavailable",MessageRules.sentError(32,0),"missing default app feedback");
        eq("Fixed dialing restriction",MessageRules.sentError(6,0),"FDN policy feedback matches Android error constant");
        eq("Short code blocked",MessageRules.sentError(8,0),"permanent short code restriction feedback");
        eq("Network rejected message",MessageRules.sentError(10,0),"network rejection feedback");
        check(MessageRules.sentError(1,42).contains("42"),"modem error retained");
        check(MessageRules.sentError(999,0).contains("999"),"unknown platform error retained");
        System.out.println("Messages domain checks passed: "+checks+"; external sends: 0");
    }
}
