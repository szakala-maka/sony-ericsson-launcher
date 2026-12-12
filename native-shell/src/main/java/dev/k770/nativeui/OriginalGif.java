package dev.k770.nativeui;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Bounded GIF87a/89a LZW and logical-screen composition, without timing normalization. */
public final class OriginalGif {
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAX_PIXELS = 4 * 1024 * 1024;
    private static final int MAX_FRAME_PIXELS = 16 * 1024 * 1024;
    public final int width, height;
    /** -1: no loop extension, 0: infinite, positive: original repeat count. */
    public final int loopCount;
    private final List<Frame> frames;

    public static final class Frame {
        public final int left, top, width, height, delayMs, disposal, transparentIndex;
        public final boolean interlaced, userInput;
        private final int[] argb;
        private Frame(int left, int top, int width, int height, int delay, int disposal,
                      int transparent, boolean interlaced, boolean userInput, int[] argb) {
            this.left=left; this.top=top; this.width=width; this.height=height;
            delayMs=delay; this.disposal=disposal; transparentIndex=transparent;
            this.interlaced=interlaced; this.userInput=userInput; this.argb=argb;
        }
        public int[] copyArgb() { return argb.clone(); }
    }

    private OriginalGif(int width, int height, int loopCount, List<Frame> frames) {
        this.width=width; this.height=height; this.loopCount=loopCount;
        this.frames=Collections.unmodifiableList(frames);
    }
    public int frameCount() { return frames.size(); }
    public Frame frame(int index) { return frames.get(index); }
    public int[] copyArgb(int index) { return frame(index).copyArgb(); }
    public void copyArgb(int index, int[] destination) {
        if (destination.length != width*height) throw new IllegalArgumentException("GIF canvas extent");
        System.arraycopy(frame(index).argb, 0, destination, 0, destination.length);
    }

    /** zeroDelayMs is a caller policy; original Frame.delayMs is never changed. */
    public int frameIndex(long elapsedMs, int zeroDelayMs) {
        if (zeroDelayMs <= 0) throw new IllegalArgumentException("Positive zero-delay policy required");
        long duration=0;
        for (Frame f:frames) duration+=f.delayMs==0?zeroDelayMs:f.delayMs;
        long time=Math.max(0L, elapsedMs);
        if (loopCount<0 && time>=duration
                || loopCount>0 && time/duration>loopCount) return frames.size()-1;
        time%=duration;
        for (int i=0; i<frames.size(); i++) {
            int delay=frames.get(i).delayMs;
            time-=delay==0?zeroDelayMs:delay;
            if (time<0) return i;
        }
        throw new AssertionError("GIF duration");
    }

    private static final class Reader {
        final byte[] bytes;
        int at;
        Reader(byte[] bytes) { this.bytes=bytes; }
        int byteValue() throws IOException {
            if (at>=bytes.length) throw new EOFException("Truncated original GIF");
            return bytes[at++]&255;
        }
        int word() throws IOException { return byteValue() | byteValue()<<8; }
        byte[] take(int count) throws IOException {
            if (count>bytes.length-at) throw new EOFException("Truncated original GIF block");
            byte[] result=Arrays.copyOfRange(bytes, at, at+count); at+=count; return result;
        }
        byte[] blocks() throws IOException {
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            int count;
            while ((count=byteValue())!=0) result.write(take(count), 0, count);
            return result.toByteArray();
        }
        int[] palette(int count) throws IOException {
            int[] colors=new int[count];
            for (int i=0; i<count; i++) colors[i]=0xff000000|byteValue()<<16|byteValue()<<8|byteValue();
            return colors;
        }
    }

    public static OriginalGif decode(byte[] original) throws IOException {
        return decode(original, MAX_FRAME_PIXELS);
    }
    public static OriginalGif decode(byte[] original, int pixelBudget) throws IOException {
        if (original==null || original.length<13 || original.length>MAX_BYTES)
            throw new IOException("Original GIF bounds");
        Reader r=new Reader(original);
        String signature=new String(r.take(6), java.nio.charset.StandardCharsets.US_ASCII);
        if (!signature.equals("GIF87a") && !signature.equals("GIF89a"))
            throw new IOException("Original GIF signature");
        int width=r.word(), height=r.word(), packed=r.byteValue(), background=r.byteValue();
        r.byteValue(); // Original pixel aspect byte; pixels remain in logical-screen coordinates.
        if (width<1 || height<1 || width>4096 || height>4096 || (long)width*height>MAX_PIXELS)
            throw new IOException("Original GIF logical-screen bounds");
        int[] global=(packed&128)!=0?r.palette(1<<((packed&7)+1)):null;
        if (global!=null && background>=global.length) throw new IOException("GIF background index");
        int backgroundColor=global==null?0:global[background];
        int[] canvas=new int[width*height];
        List<Frame> frames=new ArrayList<>();
        int delay=0, disposal=0, transparent=-1, loop=-1;
        boolean userInput=false;
        while (true) {
            int marker=r.byteValue();
            if (marker==0x3b) break;
            if (marker==0x21) {
                int label=r.byteValue();
                if (label==0xf9) {
                    if (r.byteValue()!=4) throw new IOException("Original GIF control length");
                    int flags=r.byteValue(); disposal=(flags>>>2)&7;
                    if ((flags&0xe0)!=0 || disposal>3) throw new IOException("Unsupported GIF disposal/control");
                    delay=r.word()*10;
                    int index=r.byteValue(); transparent=(flags&1)!=0?index:-1;
                    userInput=(flags&2)!=0;
                    if (r.byteValue()!=0) throw new IOException("Original GIF control terminator");
                } else if (label==0xff) {
                    if (r.byteValue()!=11) throw new IOException("Original GIF application length");
                    String app=new String(r.take(11), java.nio.charset.StandardCharsets.US_ASCII);
                    byte[] data=r.blocks();
                    if (app.equals("NETSCAPE2.0") || app.equals("ANIMEXTS1.0")) {
                        if (data.length!=3 || data[0]!=1) throw new IOException("GIF loop extension");
                        loop=(data[1]&255)|((data[2]&255)<<8);
                    }
                } else if (label==0xfe) r.blocks();
                else throw new IOException("Unsupported original GIF extension: "+label);
                continue;
            }
            if (marker!=0x2c) throw new IOException("Original GIF block marker");
            int left=r.word(), top=r.word(), w=r.word(), h=r.word(), flags=r.byteValue();
            if (w<1 || h<1 || left+w>width || top+h>height || (flags&0x18)!=0)
                throw new IOException("Original GIF image rectangle");
            if (frames.size()>=256 || (long)(frames.size()+1)*width*height>Math.min(pixelBudget,MAX_FRAME_PIXELS))
                throw new IOException("Original GIF frame budget");
            int[] palette=(flags&128)!=0?r.palette(1<<((flags&7)+1)):global;
            if (palette==null || transparent>=palette.length) throw new IOException("GIF palette unavailable/index");
            boolean interlaced=(flags&64)!=0;
            int minimum=r.byteValue();
            byte[] indices=lzw(r.blocks(), minimum, w*h);
            if (frames.isEmpty()) Arrays.fill(canvas, transparent>=0?0:backgroundColor);
            int[] previous=disposal==3?canvas.clone():null;
            int source=0;
            int passes=interlaced?4:1;
            int[] starts=interlaced?new int[]{0,4,2,1}:new int[]{0};
            int[] steps=interlaced?new int[]{8,8,4,2}:new int[]{1};
            for (int pass=0; pass<passes; pass++) for (int y=starts[pass]; y<h; y+=steps[pass]) {
                for (int x=0; x<w; x++) {
                    int index=indices[source++]&255;
                    if (index>=palette.length) throw new IOException("GIF pixel palette index");
                    if (index!=transparent) canvas[(top+y)*width+left+x]=palette[index];
                }
            }
            frames.add(new Frame(left,top,w,h,delay,disposal,transparent,interlaced,userInput,canvas.clone()));
            if (disposal==2) {
                int clear=transparent>=0?0:backgroundColor;
                for (int y=top; y<top+h; y++) Arrays.fill(canvas,y*width+left,y*width+left+w,clear);
            } else if (disposal==3) canvas=previous;
            delay=0; disposal=0; transparent=-1; userInput=false;
        }
        if (frames.isEmpty() || r.at!=original.length) throw new IOException("Original GIF empty/trailing bytes");
        return new OriginalGif(width,height,loop,frames);
    }

    private static byte[] lzw(byte[] data, int minimum, int expected) throws IOException {
        if (minimum<2 || minimum>8) throw new IOException("Original GIF LZW minimum code size");
        int clear=1<<minimum, end=clear+1, next=end+1, size=minimum+1;
        int[] prefix=new int[4096]; byte[] suffix=new byte[4096], stack=new byte[4097];
        byte[] output=new byte[expected];
        int bit=0, used=0, old=-1, first=0;
        boolean ended=false;
        while (bit+size<=data.length*8) {
            int code=0;
            for (int i=0; i<size; i++,bit++) code|=((data[bit>>>3]>>>(bit&7))&1)<<i;
            if (code==clear) { next=end+1; size=minimum+1; old=-1; continue; }
            if (code==end) { ended=true; break; }
            if (old<0) {
                if (code>=clear || used>=expected) throw new IOException("Original GIF first LZW code");
                output[used++]=(byte)code; first=code; old=code; continue;
            }
            int incoming=code, count=0;
            if (code==next) { stack[count++]=(byte)first; code=old; }
            else if (code>next) throw new IOException("Original GIF future LZW code");
            while (code>=clear) {
                if (code<=end || code>=next || count>=4096) throw new IOException("Original GIF LZW dictionary chain");
                stack[count++]=suffix[code]; code=prefix[code];
            }
            first=code; stack[count++]=(byte)first;
            if (count>expected-used) throw new IOException("Original GIF LZW pixel overflow");
            while (count>0) output[used++]=stack[--count];
            if (next<4096) {
                prefix[next]=old; suffix[next]=(byte)first; next++;
                if (next==(1<<size) && size<12) size++;
            }
            old=incoming;
        }
        if (!ended || used!=expected) throw new IOException("Original GIF LZW truncated extent/end code");
        return output;
    }
}
