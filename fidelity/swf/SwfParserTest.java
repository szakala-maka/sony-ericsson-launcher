package dev.k770.nativeui.swf;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.DeflaterOutputStream;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Host tests with independent hand-authored bytes, plus pinned original resources. */
public final class SwfParserTest {
    private static int assertions;
    private static void check(boolean condition,String message){assertions++;if(!condition)throw new AssertionError(message);}
    private interface Checked {void run()throws Exception;}
    private static void rejects(Checked task,String message)throws Exception {
        try{task.run();}catch(IOException expected){assertions++;return;}throw new AssertionError(message);
    }
    private static final class Writer {
        final ByteArrayOutputStream out=new ByteArrayOutputStream();int pending,count;
        void bits(int value,int n){for(int i=n-1;i>=0;i--){pending=pending<<1|((value>>>i)&1);if(++count==8){out.write(pending);count=0;pending=0;}}}
        void align(){if(count>0){out.write(pending<<(8-count));pending=0;count=0;}}
        void u8(int value){align();out.write(value);}
        void u16(int value){u8(value);u8(value>>>8);}
        void u32(int value){u16(value);u16(value>>>16);}
        void bytes(byte[] value){align();out.write(value,0,value.length);}
        byte[] array(){align();return out.toByteArray();}
        void rect(int a,int b,int c,int d){bits(12,5);bits(a,12);bits(b,12);bits(c,12);bits(d,12);align();}
        void matrix(int a,int d,int b,int c,int x,int y){
            bits(1,1);bits(20,5);bits(a,20);bits(d,20);bits(1,1);bits(20,5);bits(b,20);bits(c,20);
            bits(12,5);bits(x,12);bits(y,12);align();
        }
        void tag(int code,byte[] payload){u16(code<<6|(payload.length<63?payload.length:63));if(payload.length>=63)u32(payload.length);bytes(payload);}
    }
    private static byte[] movie(Writer tags,int frames){
        Writer body=new Writer();body.rect(0,200,0,200);body.u16(20*256);body.u16(frames);body.bytes(tags.array());
        Writer movie=new Writer();movie.u8('F');movie.u8('W');movie.u8('S');movie.u8(4);movie.u32(8+body.array().length);movie.bytes(body.array());return movie.array();
    }
    private static byte[] shape(){
        Writer w=new Writer();w.u16(1);w.rect(-20,200,0,200);
        w.u8(1);w.u8(0);w.bytes(new byte[]{64,32,(byte)255,(byte)128}); // RGBA
        w.u8(1);w.u16(20);w.bytes(new byte[]{1,2,3,(byte)255});
        w.bits(1,4);w.bits(1,4);w.bits(0,1);w.bits(11,5);w.bits(8,5);w.bits(-20,8);w.bits(40,8);w.bits(1,1);w.bits(1,1);
        // Straight (100,0), quadratic control (+50,+50), anchor (-50,+50), closing (-100,-100).
        w.bits(1,1);w.bits(1,1);w.bits(6,4);w.bits(1,1);w.bits(100,8);w.bits(0,8);
        w.bits(1,1);w.bits(0,1);w.bits(5,4);w.bits(50,7);w.bits(50,7);w.bits(-50,7);w.bits(50,7);
        w.bits(1,1);w.bits(1,1);w.bits(6,4);w.bits(1,1);w.bits(-100,8);w.bits(-100,8);
        w.bits(0,6);return w.array();
    }
    private static byte[] zip(byte[] raw)throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(DeflaterOutputStream z=new DeflaterOutputStream(out)){z.write(raw);}return out.toByteArray();
    }
    private static byte[] lossless(int id,int format,int width,int height,int table,byte[] raw)throws Exception {
        Writer w=new Writer();w.u16(id);w.u8(format);w.u16(width);w.u16(height);if(format==3)w.u8(table-1);w.bytes(zip(raw));return w.array();
    }
    private static void fixture()throws Exception {
        Writer tags=new Writer();tags.tag(32,shape());
        tags.tag(36,lossless(2,5,2,1,0,new byte[]{(byte)128,64,32,0,0,0,0,0}));
        // Lossless1 palette RGB and a padded row of three pixels.
        tags.tag(20,lossless(3,3,3,1,2,new byte[]{(byte)255,0,0,0,(byte)255,0,0,1,0,0}));
        // Lossless2 palette stores straight RGBA (not ALPHABITMAPDATA).
        tags.tag(36,lossless(4,3,1,1,1,new byte[]{(byte)200,20,10,(byte)128,0,0,0,0}));
        tags.tag(20,lossless(5,4,1,1,0,new byte[]{0,124,0,0}));
        Writer p=new Writer();p.u8(2|4|8|16|32);p.u16(7);p.u16(1);
        p.matrix(131072,32768,16384,-16384,-200,300);
        p.bits(1,1);p.bits(1,1);p.bits(10,4);for(int m:new int[]{256,128,64,256})p.bits(m,10);
        for(int a:new int[]{-5,10,20,-10})p.bits(a,10);p.align();p.u16(100);p.bytes(new byte[]{'o','r','i','g',0});
        tags.tag(26,p.array());tags.tag(1,new byte[0]);
        Writer move=new Writer();move.u8(1|16);move.u16(7);move.u16(200);tags.tag(26,move.array());
        // Stop is recorded and never executes in declarative sampling.
        tags.tag(12,new byte[]{7,0});tags.tag(1,new byte[0]);
        Writer remove=new Writer();remove.u16(7);tags.tag(28,remove.array());tags.tag(1,new byte[0]);tags.tag(0,new byte[0]);
        byte[] bytes=movie(tags,3);SwfMovie m=SwfParser.parse(bytes);
        check(m.version==4&&m.declaredFrames==3&&m.framesPerSecond==20,"movie header");
        Shape s=(Shape)m.symbols.get(1);check(s.edges.size()==3,"straight/curved record count");
        check(s.fills.get(0).color==0x804020ff,"original RGBA channel order");
        check(s.lines.get(0).width==20&&s.lines.get(0).color==0xff010203,"line width and RGBA");
        Edge c=s.edges.get(1);check(c.curved&&c.x0==80&&c.y0==40&&c.cx==130&&c.cy==90&&c.x1==80&&c.y1==140,"quadratic relative deltas");
        check(SwfPaths.fill(s,1).size()==1&&SwfPaths.fill(s,1).get(0).closed,"fill endpoint reconstruction");
        int[] pixels=((BitmapSymbol)m.symbols.get(2)).pixels();check(pixels[0]==0x80804000&&pixels[1]==0,"premultiplied direct bitmap transparency");
        pixels[0]=0;check(((BitmapSymbol)m.symbols.get(2)).pixels()[0]==0x80804000,"immutable bitmap array");
        check(Arrays.equals(((BitmapSymbol)m.symbols.get(3)).pixels(),new int[]{0xffff0000,0xff00ff00,0xffff0000}),"palette RGB and row padding");
        check(((BitmapSymbol)m.symbols.get(4)).pixels()[0]==0x80c8140a,"palette RGBA remains straight");
        check(((BitmapSymbol)m.symbols.get(5)).pixels()[0]==0xffff0000,"RGB15 direct pixels");
        SwfTimeline.Instance i=SwfTimeline.sample(m.root,1).displayList.get(7);
        check(i.characterId==1&&i.placedAt==0&&i.ratio==200&&i.name.equals("orig"),"move inherits instance and updates ratio");
        check(i.matrix.a==2&&i.matrix.d==0.5&&i.matrix.b==0.25&&i.matrix.c==-0.25&&i.matrix.tx==-200&&i.matrix.ty==300,"signed fixed point matrix");
        check(i.color.rm==256&&i.color.gm==128&&i.color.bm==64&&i.color.am==256&&i.color.ra==-5&&i.color.aa==-10,"signed CXFORMWITHALPHA");
        check(m.hasActions()&&!SwfTimeline.sample(m.root,1).limitations.isEmpty(),"action limitation exposed");
        check(SwfTimeline.sample(m.root,2).displayList.isEmpty(),"RemoveObject2 by depth");
        boolean immutable=false;try{s.edges.clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"immutable edge list");
        for(int length=0;length<bytes.length;length+=7){final byte[] cut=Arrays.copyOf(bytes,length);rejects(()->SwfParser.parse(cut),"truncation must reject");}
        final byte[] badLength=bytes.clone();badLength[4]--;rejects(()->SwfParser.parse(badLength),"declared length");
        final byte[] compressed=bytes.clone();compressed[0]='C';rejects(()->SwfParser.parse(compressed),"no compressed runtime");
        Writer unknown=new Writer();unknown.tag(777,new byte[]{1,2,3});unknown.tag(1,new byte[0]);unknown.tag(0,new byte[0]);
        SwfMovie u=SwfParser.parse(movie(unknown,1));check(u.issues.get(0).feature.equals("Tag")&&u.tags.get(0).payload()[1]==2,"unknown tag exposed and bytes retained");
        Writer badZip=new Writer();byte[] image=lossless(1,5,1,1,0,new byte[]{(byte)255,1,2,3});image[image.length-1]^=1;
        badZip.tag(20,image);badZip.tag(1,new byte[0]);badZip.tag(0,new byte[0]);rejects(()->SwfParser.parse(movie(badZip,1)),"corrupt zlib");
        Writer badSize=new Writer();badSize.tag(20,lossless(1,5,1,1,0,new byte[]{0,1,2}));badSize.tag(1,new byte[0]);badSize.tag(0,new byte[0]);
        rejects(()->SwfParser.parse(movie(badSize,1)),"short inflated bitmap");
    }
    private static void originals(Path root)throws Exception {
        String[] files={"original-fs/tpa/preset/system/desktop/flash/Aperture_desktop.swf","themes/Aperture.thm/Aperture_standby.swf","themes/Grid line.thm/GridLine_standby.swf"};
        String[] hashes={"c2ef3957630074cfd26170a6b510ed30defe3e9f06d0d310dba03fd371dd1a1e","cec15ffa0c5aaa27b029fbd1b891cd492591e33411de3e8b425a6687b4d0111a","95444e99b2caba4487062357b40ebd7329a861de008cedb7a4d21da527f81b40"};
        int[] frames={2,49,27},symbols={47,7,7},edges={365,20,64};
        for(int k=0;k<files.length;k++){
            byte[] original=Files.readAllBytes(root.resolve(files[k]));check(SwfInventory.sha(original).equals(hashes[k]),"original hash "+files[k]);
            SwfMovie m=SwfParser.parse(new ByteArrayInputStream(original));
            check(m.bounds.widthPixels()==240&&m.bounds.heightPixels()==320&&m.framesPerSecond==20,"original movie dimensions/rate");
            check(m.root.frames.size()==frames[k]&&m.symbols.size()==symbols[k]&&m.hasActions(),"original structural counts");
            int total=0;for(Symbol s:m.symbols.values())if(s instanceof Shape){Shape shape=(Shape)s;total+=shape.edges.size();
                for(int f=1;f<=shape.fills.size();f++)for(SwfPaths.Contour c:SwfPaths.fill(shape,f))check(c.closed,"original fill closes "+s.id);}
            check(total==edges[k],"original edge count");
            for(Issue issue:m.issues)check(!issue.feature.equals("Shape")&&!issue.feature.equals("Bitmap")&&!issue.feature.equals("FrameCount"),"no unsupported original shape/bitmap or lost frame");
            if(k==0){Timeline icons=((Sprite)m.symbols.get(27)).timeline;
                for(int n=0;n<12;n++){
                    check(SwfTimeline.sample(icons,n).displayList.get(1).characterId==4+n*2,"icon sprite frame "+n);
                    BitmapSymbol icon=(BitmapSymbol)m.symbols.get(3+n*2);check(icon.width==62&&icon.height==52,"original menu icon dimensions");
                }
                check(m.symbols.get(30) instanceof UnsupportedSymbol&&m.symbols.get(39) instanceof UnsupportedSymbol&&m.symbols.get(40) instanceof UnsupportedSymbol,"buttons/font/edit text cannot be claimed rendered");
            }
        }
    }
    public static void main(String[] args)throws Exception {
        fixture();originals(Paths.get(args[0]));System.out.println("PASS "+assertions+" SWF parser/path/timeline checks");
    }
}
