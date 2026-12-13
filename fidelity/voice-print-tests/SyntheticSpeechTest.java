package dev.k770.nativeui.phone;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Optional offline exercise with Windows' synthetic voices. No PCM files. */
public final class SyntheticSpeechTest {
    private static byte[] read(BufferedReader in) throws Exception {
        byte[] raw=Base64.getDecoder().decode(in.readLine());
        short[] pcm=new short[raw.length/2];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        return VoicePrint.encode(pcm);
    }

    public static void main(String[] args) throws Exception {
        int correct=0,miss=0,wrong=0,rejected=0,unexpected=0;
        BufferedReader in=new BufferedReader(new InputStreamReader(System.in,"US-ASCII"));
        for(int speaker=0;speaker<2;speaker++){
            List<byte[]> tags=new ArrayList<>();
            for(int i=0;i<6;i++)tags.add(read(in));
            for(int speed=0;speed<2;speed++){
                for(int i=0;i<12;i++){
                    int match=VoicePrint.match(read(in),tags);
                    if(i>=6){
                        if(match<0)rejected++;
                        else unexpected++;
                    }else if(match==i)correct++;
                    else if(match<0)miss++;
                    else wrong++;
                }
            }
        }
        if(in.readLine()!=null)throw new AssertionError("Extra samples");
        System.out.println("Known matched "+correct+", rejected "+miss+", wrong "+wrong+
                ". Unknown rejected "+rejected+", accepted "+unexpected);
        if(correct!=24||rejected!=24)throw new AssertionError("Check synthesizer and matching behavior");
    }
}
