package dev.k770.nativeui;

import java.io.*;
import java.util.Arrays;
import java.util.zip.*;

/** Decodes actual ICON_16BIT_V2 0xAA records using recovered original PNG/Z dispatch. */
public final class OriginalIcon {
    public final int width,height,xOffset,yOffset;
    public final String format;
    private final int[] argb;
    private OriginalIcon(int width,int height,int x,int y,String format,int[] argb){this.width=width;this.height=height;xOffset=x;yOffset=y;this.format=format;this.argb=argb;}
    public int[] copyArgb(){return argb.clone();}
    private static int u16(byte[] bytes,int at){return (bytes[at]&255)|((bytes[at+1]&255)<<8);}
    public static OriginalIcon decode(byte[] original)throws IOException{
        if(original==null||original.length<12||original.length>16*1024*1024||original[0]!=(byte)0xaa)
            throw new IOException("Original icon record type is unsupported");
        int width=u16(original,1),height=u16(original,3),x=original[5],y=original[6];
        if(width<1||height<1||width>1024||height>1024||u16(original,7)!=width||u16(original,9)!=height)
            throw new IOException("Original icon dimensions are inconsistent");
        int marker=original[11]&255;
        if(marker==0x89){
            OriginalPng png=OriginalPng.decode(Arrays.copyOfRange(original,12,original.length));
            if(png.width!=width||png.height!=height)throw new IOException("Original icon PNG bounds mismatch");
            return new OriginalIcon(width,height,x,y,"PNG",png.copyArgb());
        }
        if(marker!=0x5a)throw new IOException("Original icon compression marker is unsupported");
        byte[] rgba=new byte[width*height*4];Inflater inflater=new Inflater();
        try{
            inflater.setInput(original,12,original.length-12);int used=0;
            while(used<rgba.length){int n=inflater.inflate(rgba,used,rgba.length-used);if(n==0){if(inflater.finished()||inflater.needsInput()||inflater.needsDictionary())break;throw new IOException("Original icon decompression stalled");}used+=n;}
            if(inflater.inflate(new byte[1])!=0||used!=rgba.length||!inflater.finished()||inflater.getRemaining()!=0)
                throw new IOException("Original icon decompressed extent mismatch");
        }catch(DataFormatException ex){throw new IOException("Invalid original compressed icon",ex);}finally{inflater.end();}
        int[] pixels=new int[width*height];
        for(int p=0;p<pixels.length;p++){int i=p*4;pixels[p]=((rgba[i+3]&255)<<24)|((rgba[i]&255)<<16)|((rgba[i+1]&255)<<8)|(rgba[i+2]&255);}
        return new OriginalIcon(width,height,x,y,"zlib-RGBA",pixels);
    }
}
