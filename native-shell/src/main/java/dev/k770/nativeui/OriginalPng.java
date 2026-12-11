package dev.k770.nativeui;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** PNG sample decoder with explicit raw-sample semantics; no implicit Android color conversion. */
public final class OriginalPng {
    public final int width,height;
    private final int[] argb;
    private OriginalPng(int width,int height,int[] argb){this.width=width;this.height=height;this.argb=argb;}
    public int[] copyArgb(){return argb.clone();}
    private static long u32(byte[] b,int at){return ((b[at]&255L)<<24)|((b[at+1]&255L)<<16)|((b[at+2]&255L)<<8)|(b[at+3]&255L);}
    private static int u16(byte[] b,int at){return ((b[at]&255)<<8)|(b[at+1]&255);}
    public static boolean signature(byte[] bytes){return bytes!=null&&bytes.length>=8&&Arrays.equals(Arrays.copyOf(bytes,8),new byte[]{(byte)137,80,78,71,13,10,26,10});}
    public static OriginalPng decode(byte[] original)throws IOException{
        if(!signature(original)||original.length>16*1024*1024)throw new IOException("Invalid original PNG bounds/signature");
        int at=8,width=0,height=0,depth=0,type=-1,interlace=-1;boolean ihdr=false,iend=false,idat=false;
        byte[] palette=null,transparency=null;ByteArrayOutputStream compressed=new ByteArrayOutputStream();
        while(at<original.length){
            if(original.length-at<12)throw new EOFException("Truncated original PNG chunk");
            long size=u32(original,at);if(size>original.length-at-12)throw new IOException("Original PNG chunk out of bounds");
            int count=(int)size;String tag=new String(original,at+4,4,java.nio.charset.StandardCharsets.US_ASCII);
            CRC32 crc=new CRC32();crc.update(original,at+4,count+4);if(crc.getValue()!=u32(original,at+8+count))throw new IOException("Original PNG chunk CRC mismatch");
            if(!ihdr&&!tag.equals("IHDR"))throw new IOException("Original PNG must begin with IHDR");
            int data=at+8;
            switch(tag){
                case "IHDR":
                    if(ihdr||count!=13)throw new IOException("Invalid original PNG IHDR");ihdr=true;
                    long w=u32(original,data),h=u32(original,data+4);
                    if(w<1||h<1||w>4096||h>4096||w*h>4*1024*1024)throw new IOException("Original PNG raster exceeds bounds");
                    width=(int)w;height=(int)h;depth=original[data+8]&255;type=original[data+9]&255;interlace=original[data+12]&255;
                    if(original[data+10]!=0||original[data+11]!=0||interlace>1)throw new IOException("Original PNG method/interlace is invalid");
                    boolean allowed=(type==0&&(depth==1||depth==2||depth==4||depth==8||depth==16))
                            ||(type==3&&(depth==1||depth==2||depth==4||depth==8))
                            ||((type==2||type==4||type==6)&&(depth==8||depth==16));
                    if(!allowed)throw new IOException("Original PNG sample format is unsupported");break;
                case "PLTE":if(idat||count==0||count%3!=0||count>768)throw new IOException("Invalid original PNG palette");palette=Arrays.copyOfRange(original,data,data+count);break;
                case "tRNS":if(idat)throw new IOException("Late original PNG transparency");transparency=Arrays.copyOfRange(original,data,data+count);break;
                case "IDAT":idat=true;compressed.write(original,data,count);break;
                case "IEND":if(count!=0)throw new IOException("Invalid PNG IEND");iend=true;break;
                default:
                    if((original[at+4]&32)==0)throw new IOException("Unknown critical original PNG chunk: "+tag);
                    // Ancillary profile/gamma metadata is intentionally not an implicit color transform.
            }
            at+=count+12;if(iend)break;
        }
        if(!iend||!idat||at!=original.length)throw new IOException("Incomplete original PNG stream");
        if(type==3&&palette==null)throw new IOException("Original indexed PNG has no palette");
        if(transparency!=null&&((type==0&&transparency.length!=2)||(type==2&&transparency.length!=6)
                ||(type==3&&(transparency.length>palette.length/3))||type==4||type==6))throw new IOException("Invalid PNG transparency samples");
        int channels=type==0||type==3?1:type==2?3:type==4?2:4;
        int[] xStart=interlace==0?new int[]{0}:new int[]{0,4,0,2,0,1,0};
        int[] yStart=interlace==0?new int[]{0}:new int[]{0,0,4,0,2,0,1};
        int[] xStep=interlace==0?new int[]{1}:new int[]{8,8,4,4,2,2,1};
        int[] yStep=interlace==0?new int[]{1}:new int[]{8,8,8,4,4,2,2};
        int bpp=Math.max(1,(channels*depth+7)/8),expected=0;
        for(int pass=0;pass<xStart.length;pass++){
            int pw=extent(width,xStart[pass],xStep[pass]),ph=extent(height,yStart[pass],yStep[pass]);
            if(pw>0&&ph>0)expected+=((pw*channels*depth+7)/8+1)*ph;
        }
        byte[] filtered=new byte[expected];Inflater inflater=new Inflater();
        try{
            inflater.setInput(compressed.toByteArray());int used=0;
            while(used<expected){int n=inflater.inflate(filtered,used,expected-used);if(n==0){if(inflater.finished()||inflater.needsInput()||inflater.needsDictionary())break;throw new IOException("Stalled original PNG stream");}used+=n;}
            byte[] extra=new byte[1];int remaining=inflater.inflate(extra);
            if(used!=expected||remaining!=0||!inflater.finished()||inflater.getRemaining()!=0)throw new IOException("Original PNG decompressed extent mismatch");
        }catch(DataFormatException ex){throw new IOException("Invalid original PNG compressed data",ex);}finally{inflater.end();}
        int[] pixels=new int[width*height];int offset=0;
        for(int pass=0;pass<xStart.length;pass++){
          int pw=extent(width,xStart[pass],xStep[pass]),ph=extent(height,yStart[pass],yStep[pass]);
          if(pw==0||ph==0)continue;
          int rowBytes=(pw*channels*depth+7)/8;byte[] previous=new byte[rowBytes],row=new byte[rowBytes];
          for(int y=0;y<ph;y++){
            int filter=filtered[offset++]&255;if(filter>4)throw new IOException("Unknown original PNG row filter");
            for(int i=0;i<rowBytes;i++){
                int raw=filtered[offset++]&255,a=i>=bpp?row[i-bpp]&255:0,b=previous[i]&255,c=i>=bpp?previous[i-bpp]&255:0;
                int prediction=filter==0?0:filter==1?a:filter==2?b:filter==3?(a+b)/2:paeth(a,b,c);
                row[i]=(byte)(raw+prediction);
            }
            for(int x=0;x<pw;x++){
                int r,g,b,alpha=255;
                if(type==3){int paletteIndex=sample(row,x,depth);if(paletteIndex>=palette.length/3)throw new IOException("Original PNG palette index out of bounds");r=palette[paletteIndex*3]&255;g=palette[paletteIndex*3+1]&255;b=palette[paletteIndex*3+2]&255;if(transparency!=null&&paletteIndex<transparency.length)alpha=transparency[paletteIndex]&255;}
                else if(type==0||type==4){int gray=sample(row,x*channels,depth);r=g=b=scale(gray,depth);if(type==4)alpha=scale(sample(row,x*channels+1,depth),depth);else if(transparency!=null&&gray==u16(transparency,0))alpha=0;}
                else{int pos=x*channels,red=sample(row,pos,depth),green=sample(row,pos+1,depth),blue=sample(row,pos+2,depth);r=scale(red,depth);g=scale(green,depth);b=scale(blue,depth);if(type==6)alpha=scale(sample(row,pos+3,depth),depth);else if(transparency!=null&&red==u16(transparency,0)&&green==u16(transparency,2)&&blue==u16(transparency,4))alpha=0;}
                pixels[(yStart[pass]+y*yStep[pass])*width+xStart[pass]+x*xStep[pass]]=(alpha<<24)|(r<<16)|(g<<8)|b;
            }
            byte[] swap=previous;previous=row;row=swap;
          }
        }
        return new OriginalPng(width,height,pixels);
    }
    private static int extent(int total,int start,int step){return total<=start?0:(total-start+step-1)/step;}
    private static int sample(byte[] row,int sample,int depth){if(depth==8)return row[sample]&255;if(depth==16)return u16(row,sample*2);int bit=sample*depth;return ((row[bit>>>3]&255)>>>(8-depth-(bit&7)))&((1<<depth)-1);}
    private static int scale(int value,int depth){return depth==16?value>>>8:depth==8?value:value*255/((1<<depth)-1);}
    private static int paeth(int a,int b,int c){int p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c);return pa<=pb&&pa<=pc?a:pb<=pc?b:c;}
}
