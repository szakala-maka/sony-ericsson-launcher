package dev.k770.nativeui.imaging;

import java.util.Arrays;
import java.util.Random;

/** Host tests cover actual network policy and pixel boundaries, not camera availability. */
public final class ImagingAlgorithmsTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Check "+checks+" failed");}
    private static void equal(Object expected,Object actual){checks++;if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);}
    private static void refused(String input){check(ImagingAlgorithms.webUrl(input)==null);}
    public static void main(String[] args){
        equal("https://example.com",ImagingAlgorithms.webUrl(" example.com "));
        equal("http://localhost:8080/a?q=b#c",ImagingAlgorithms.webUrl("http://localhost:8080/a?q=b#c"));
        equal("https://[::1]:8443/",ImagingAlgorithms.webUrl("https://[::1]:8443/"));
        for(String bad:new String[]{""," ","javascript:alert(1)","file:///sdcard/a.jpg","content://media/1","intent://a","ftp://example.com","data:text/html,test","https://user:password@example.com","https:///example.com","https://bad host","https://example.com\n.evil","//example.com"})refused(bad);
        refused(null);char[] large=new char[4097];Arrays.fill(large,'a');refused(new String(large));
        equal(0x7f102030,ImagingAlgorithms.adjust(0x7f102030,0,1));
        equal(0xffffffff,ImagingAlgorithms.adjust(0xfffafafa,12,1));
        equal(0xff000000,ImagingAlgorithms.adjust(0xff030303,-12,1));
        equal(0x44808080,ImagingAlgorithms.adjust(0x44010203,0,0));
        equal(0xff406080,ImagingAlgorithms.adjust(0xff406080,0,1));
        Random random=new Random(770);
        for(int i=0;i<10000;i++){int pixel=random.nextInt();int adjusted=ImagingAlgorithms.adjust(pixel,12,1.1f);check((pixel&0xff000000)==(adjusted&0xff000000));int lighter=ImagingAlgorithms.adjust(pixel,12,1),darker=ImagingAlgorithms.adjust(pixel,-12,1);for(int shift:new int[]{0,8,16})check(((lighter>>>shift)&255)>=((darker>>>shift)&255));}
        int[] pixels=new int[25];Arrays.fill(pixels,0xffff2020);pixels[12]=0x7fff2020;pixels[11]=0xff204020;
        ImagingAlgorithms.redEye(pixels,5,5,2,2,1);
        equal(0x7f202020,pixels[12]);equal(0xff204020,pixels[11]);equal(0xff202020,pixels[7]);equal(0xffff2020,pixels[6]);equal(0xffff2020,pixels[0]);
        int[] edge={0xffff0000,0xffff0000,0xffff0000,0xffff0000};ImagingAlgorithms.redEye(edge,2,2,0,0,1);
        equal(0xff000000,edge[0]);equal(0xff000000,edge[1]);equal(0xff000000,edge[2]);equal(0xffff0000,edge[3]);
        for(int[] bounds:new int[][]{{0,0,0},{0,0,257},{-1,0,1},{0,2,1},{Integer.MAX_VALUE,0,1}}){boolean caught=false;try{ImagingAlgorithms.redEye(new int[4],2,2,bounds[0],bounds[1],bounds[2]);}catch(IllegalArgumentException expected){caught=true;}check(caught);}
        boolean mismatch=false;try{ImagingAlgorithms.redEye(new int[3],2,2,0,0,1);}catch(IllegalArgumentException expected){mismatch=true;}check(mismatch);
        System.out.println("ImagingAlgorithmsTest passed: "+checks+" checks");
    }
}
