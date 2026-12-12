package dev.k770.nativeui.push;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class PushPolicyTest {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("case " + (checks + 1));
        checks++;
    }
    private static void reject(byte[] data) {
        try {
            ServiceIndication.read(data);
            throw new AssertionError("accepted malformed input");
        } catch (IOException expected) { checks++; }
    }
    public static void main(String[] args) throws IOException {
        Set<String> senders = new HashSet<>(Arrays.asList("tel:+123", "ip:192.0.2.1"));
        for (String invalid : new String[]{null, "", "192.0.2", "192.0.02.1", "256.0.0.0", "1.1.1.-1", "1.1.1.1.", "host"})
            check(PushPolicy.address(invalid).isEmpty());
        for (String invalid : new String[]{null, "", "++123", "123 ", "123456789012345678901", "1-2"})
            check(PushPolicy.centre(invalid).isEmpty());
        check(PushPolicy.decision(0,true,senders,"+123",null)==0);
        check(PushPolicy.decision(1,true,senders,null,"192.0.2.1")==1);
        check(PushPolicy.decision(0,true,senders,"123","192.0.2.10")==2);
        check(PushPolicy.decision(2,false,senders,"+123",null)==2);
        check(PushPolicy.decision(-1,false,senders,null,null)==2);
        byte[] frame = {2,5,106,0,69,(byte)198,14,3,'a',0,1,3,'A',0,1,1};
        check("A\nhttps://a".equals(ServiceIndication.read(frame)));
        reject(null);
        for (int i=0; i<frame.length; i++) reject(Arrays.copyOf(frame,i));
        reject(Arrays.copyOf(frame,frame.length+1));
        reject(new byte[4097]);
        reject(new byte[]{2,5,106,0,69,70,3,(byte)195,0,1,1});
        reject(new byte[]{2,5,106,0,69,70,3,32,0,1,1});
        byte[] limit = new byte[1034];
        System.arraycopy(new byte[]{2,5,106,0,69,70,3},0,limit,0,7);
        Arrays.fill(limit,7,1031,(byte)'x');
        limit[1032]=limit[1033]=1;
        check(ServiceIndication.read(limit).length()==1024);
        byte[] longText=Arrays.copyOf(limit,1035);
        longText[1031]='x'; longText[1032]=0; longText[1034]=1;
        reject(longText);
        System.out.println("PASS "+checks+" Push policy and SI reader checks");
    }
}
