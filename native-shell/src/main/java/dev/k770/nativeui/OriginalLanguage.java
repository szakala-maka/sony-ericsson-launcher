package dev.k770.nativeui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Native decoder for the original packed LNG format recovered in this project. */
public final class OriginalLanguage {
    private static final int LIMIT=4*1024*1024;
    private final byte[] original;
    private final int[][] symbolsByLength;
    private final int stream,index,end;
    private final int resourceCount;
    public final String languageName;

    private OriginalLanguage(byte[] original,int[][] tables,int name,int symbolStart,int stream,int index,int end)throws IOException{
        this.original=original;this.symbolsByLength=tables;this.stream=stream;this.index=index;this.end=end;
        int firstTail=(end-index)/4;
        for(int id=0;id<(end-index)/4;id++){
            long packed=u32(original,index+id*4);
            if(packed!=0&&(packed&255)==0)firstTail=Math.min(firstTail,(int)((packed>>>8)&65535));
        }
        resourceCount=firstTail;
        if((symbolStart-name)%2!=0)throw new IOException("Unaligned original language name");
        int nameEnd=name;while(nameEnd+1<symbolStart&&(original[nameEnd]!=0||original[nameEnd+1]!=0))nameEnd+=2;
        languageName=new String(original,name,nameEnd-name,StandardCharsets.UTF_16LE);
    }
    private static int u16(byte[] b,int at){return (b[at]&255)|((b[at+1]&255)<<8);}
    private static long u32(byte[] b,int at){return (b[at]&255L)|((b[at+1]&255L)<<8)|((b[at+2]&255L)<<16)|((b[at+3]&255L)<<24);}
    public static OriginalLanguage read(InputStream input)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
        while((n=input.read(buffer))!=-1){if(data.size()+n>LIMIT)throw new IOException("Original LNG exceeds supported bounds");data.write(buffer,0,n);}
        return parse(data.toByteArray());
    }
    public static OriginalLanguage parse(byte[] source)throws IOException{
        if(source==null||source.length<40||source.length>LIMIT)throw new IOException("Invalid original LNG length");
        byte[] bytes=source.clone();int[] offsets=new int[6];
        for(int i=0;i<6;i++){
            long value=u32(bytes,9+i*4);if(value>bytes.length)throw new IOException("Original LNG section is out of bounds");offsets[i]=(int)value;
            if(i>0&&offsets[i]<offsets[i-1])throw new IOException("Original LNG section ordering is unsupported");
        }
        int name=offsets[0],symbols=offsets[1],lengths=offsets[2],stream=offsets[3],index=offsets[4],end=offsets[5];
        if(name<33||end!=bytes.length||(stream-lengths)%4!=0||(end-index)%4!=0)throw new IOException("Invalid original packed LNG header");
        int count=(stream-lengths)/4;if(count<2||count>32)throw new IOException("Unsupported original symbol-code width");
        int[][] tables=new int[count][];
        for(int length=0;length<count;length++){
            int offset=u16(bytes,lengths+length*4),size=u16(bytes,lengths+length*4+2)+1;
            if(symbols+offset<symbols||symbols+offset+size*2>lengths)throw new IOException("Original LNG symbol table crosses its section");
            tables[length]=new int[size];for(int c=0;c<size;c++)tables[length][c]=u16(bytes,symbols+offset+c*2);
        }
        return new OriginalLanguage(bytes,tables,name,symbols,stream,index,end);
    }
    public int slotCount(){return (end-index)/4;}
    public int resourceCount(){return resourceCount;}
    public byte[] originalBytes(){return original.clone();}
    public static final class Slot {
        public final int id,unitCount,bitStart,bitEnd;
        public final String text;
        public final boolean extended;
        private Slot(int id,int units,int start,int finish,String text,boolean extended){this.id=id;unitCount=units;bitStart=start;bitEnd=finish;this.text=text;this.extended=extended;}
    }
    public Slot slot(int id)throws IOException{
        if(id<0||id>=resourceCount)throw new IOException("Original language resource ID is out of bounds: "+id);
        long packed=u32(original,index+id*4);
        int count=(int)(packed&255),start=(int)(packed>>>8);
        boolean extended=packed!=0&&count==0;
        if(extended){
            // Existing original decoder/recovered table: low-byte zero redirects
            // via bits8..23; the top byte supplies high eight bits of the length.
            int tail=(int)((packed>>>8)&65535);
            if(tail<resourceCount||tail>=slotCount())throw new IOException("Original extended LNG reference is out of bounds");
            long target=u32(original,index+tail*4);
            count=(int)((packed>>>24)*256+(target&255));start=(int)(target>>>8);
        }
        if(count>65535||start<0||start>(index-stream)*8)throw new IOException("Original LNG index exceeds bitstream");
        int position=start;StringBuilder text=new StringBuilder(count);
        for(int character=0;character<count;character++){
            int code=0;boolean found=false;
            for(int length=1;length<symbolsByLength.length;length++){
                if(position>=(index-stream)*8)throw new EOFException("Original LNG string exceeds bitstream");
                code=(code<<1)|((original[stream+(position>>>3)]>>>(7-(position&7)))&1);position++;
                if(code<symbolsByLength[length].length&&symbolsByLength[length][code]!=0){text.append((char)symbolsByLength[length][code]);found=true;break;}
            }
            if(!found)throw new IOException("Original LNG symbol is not in the recovered code tables");
        }
        return new Slot(id,count,start,position,text.toString(),extended);
    }
}
