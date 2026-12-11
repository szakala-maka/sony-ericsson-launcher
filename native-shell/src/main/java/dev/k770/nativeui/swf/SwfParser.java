package dev.k770.nativeui.swf;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Bounded FWS decoder for original Sony graphics; no Flash runtime or script execution. */
public final class SwfParser {
    public static final int MAX_BYTES=16*1024*1024, MAX_PIXELS=4*1024*1024;
    private final Map<Integer,Symbol> symbols=new LinkedHashMap<Integer,Symbol>();
    private final List<Tag> tags=new ArrayList<Tag>();
    private final List<Issue> issues=new ArrayList<Issue>();
    private int tagBudget=200000,edgeBudget=1000000,actionBudget=200000;
    private SwfParser(){}
    public static SwfMovie parse(InputStream input)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
        while((count=input.read(buffer))!=-1){
            if(count==0)throw new IOException("SWF input stream made no progress");
            if(out.size()>MAX_BYTES-count)throw new IOException("SWF input exceeds limit");out.write(buffer,0,count);
        }
        return parse(out.toByteArray());
    }
    public static SwfMovie parse(byte[] bytes) throws IOException {
        if(bytes==null||bytes.length<12||bytes.length>MAX_BYTES)throw new IOException("SWF input length outside limit");
        Bits r=new Bits(bytes.clone(),0,bytes.length);
        if(r.u8()!='F'||r.u8()!='W'||r.u8()!='S')throw new IOException("Only original uncompressed FWS is supported");
        int version=r.u8();long length=r.u32();
        if(length!=bytes.length)throw new IOException("SWF declared byte length mismatch");
        Rect bounds=rect(r);double fps=r.u16()/256.0;int frames=r.u16();
        SwfParser parser=new SwfParser();
        Timeline root=parser.timeline(r,0,frames,0);
        if(r.remaining()!=0)throw new IOException("Bytes after SWF End tag");
        if(version>4)parser.issues.add(new Issue("Version","Only FWS v4 corpus is qualified",3,-1,0,0));
        return new SwfMovie(version,frames,fps,bounds,root,parser.symbols,parser.tags,parser.issues);
    }
    private void issue(Tag t,String feature,String detail){
        issues.add(new Issue(feature,detail,t.offset,t.code,t.timelineId,t.frame));
    }
    private void define(Symbol symbol)throws IOException {
        if(symbol.id==0||symbols.put(symbol.id,symbol)!=null)throw new IOException("Invalid or duplicate SWF character ID "+symbol.id);
    }
    private Timeline timeline(Bits r,int id,int declared,int nesting)throws IOException {
        if(nesting>32)throw new IOException("SWF nesting limit");
        List<Frame> frames=new ArrayList<Frame>();List<Command> commands=new ArrayList<Command>();
        Map<String,Integer> labels=new LinkedHashMap<String,Integer>();boolean ended=false;
        while(r.remaining()>0){
            if(--tagBudget<0)throw new IOException("SWF tag count limit");
            int offset=r.position(),h=r.u16(),code=h>>>6;long len=h&63;
            if(len==63)len=r.u32();
            if(len>r.remaining())throw new IOException("SWF tag exceeds enclosing stream at "+offset);
            Bits p=r.slice((int)len);Tag tag=new Tag(code,offset,(int)len,id,frames.size(),p.allBytes());tags.add(tag);
            switch(code){
                case 0: ended=true;break;
                case 1: frames.add(new Frame(commands));commands=new ArrayList<Command>();break;
                case 2:case 22:case 32:{
                    int symbolId=p.u16();
                    try {define(shape(p,symbolId,code));}
                    catch(UnsupportedFeature unsupported){
                        define(new UnsupportedSymbol(symbolId,code,unsupported.getMessage(),p.allBytes()));
                        issue(tag,"Shape",unsupported.getMessage());p.skipRemaining();
                    }
                    break;
                }
                case 20:case 36:{
                    int symbolId=p.u16();
                    try {define(bitmap(p,symbolId,code));}
                    catch(UnsupportedFeature unsupported){
                        define(new UnsupportedSymbol(symbolId,code,unsupported.getMessage(),p.allBytes()));
                        issue(tag,"Bitmap",unsupported.getMessage());p.skipRemaining();
                    }
                    break;
                }
                case 39:{int symbolId=p.u16(),count=p.u16();define(new Sprite(symbolId,timeline(p,symbolId,count,nesting+1)));break;}
                case 9:commands.add(new Background(color(p,false)));break;
                case 4:{
                    int symbolId=p.u16(),depth=p.u16();Matrix matrix=matrix(p);
                    ColorTransform cx=p.remaining()>0?cxform(p,false):ColorTransform.IDENTITY;
                    commands.add(new Place(depth,symbolId,false,matrix,cx,-1,null,-1));break;
                }
                case 26:{
                    int flags=p.u8(),depth=p.u16();int symbolId=(flags&2)!=0?p.u16():-1;
                    Matrix matrix=(flags&4)!=0?matrix(p):null;
                    ColorTransform cx=(flags&8)!=0?cxform(p,true):null;
                    int ratio=(flags&16)!=0?p.u16():-1;String name=(flags&32)!=0?p.string():null;
                    int clip=(flags&64)!=0?p.u16():-1;
                    commands.add(new Place(depth,symbolId,(flags&1)!=0,matrix,cx,ratio,name,clip));
                    if(clip>=0)issue(tag,"ClipDepth","Native Canvas mask rendering is not implemented");
                    if((flags&128)!=0){issue(tag,"ClipActions","PlaceObject2 clip actions are preserved as unsupported raw tag bytes");p.skipRemaining();}
                    break;
                }
                case 5:p.u16();commands.add(new Remove(p.u16()));break;
                case 28:commands.add(new Remove(p.u16()));break;
                case 12:commands.add(actions(p,tag,"timeline"));break;
                case 43:{String label=p.string();labels.put(label,frames.size());break;}
                case 34:{
                    int symbolId=p.u16();byte[] raw=p.allBytes();
                    button(p,tag,commands);
                    define(new UnsupportedSymbol(symbolId,code,"DefineButton2 state/hit testing/dispatch unsupported",raw));
                    issue(tag,"DefineButton2","Button states and event semantics are not rendered");break;
                }
                case 48:case 37:case 10:case 11:case 33:case 6:case 21:case 35:case 46:case 83:case 84:{
                    int symbolId=p.u16();
                    define(new UnsupportedSymbol(symbolId,code,"Unsupported character tag "+code,p.allBytes()));
                    issue(tag,"Character","Character "+symbolId+" tag "+code+" is not rendered");p.skipRemaining();break;
                }
                default:issue(tag,"Tag","Unsupported tag "+code+" retained in original source; no behavior applied");p.skipRemaining();
            }
            p.align();
            if(p.remaining()!=0)throw new IOException("Unconsumed payload in tag "+code+" at "+offset+": "+p.remaining());
            if(ended)break;
        }
        if(!ended)throw new IOException("Missing SWF End tag in timeline "+id);
        if(!commands.isEmpty())throw new IOException("Commands after last ShowFrame in timeline "+id);
        if(frames.size()!=declared)issues.add(new Issue("FrameCount","Declared "+declared+", parsed "+frames.size(),r.position(),-1,id,frames.size()));
        return new Timeline(id,declared,frames,labels);
    }
    private ActionBlock actions(Bits p,Tag tag,String context)throws IOException {
        List<Action> actions=new ArrayList<Action>();int start=p.position();boolean ended=false;
        while(p.remaining()>0){
            int offset=p.position(),code=p.u8();
            if(code==0){ended=true;break;}
            if(--actionBudget<0)throw new IOException("SWF action count limit");
            int size=code>=128?p.u16():0;actions.add(new Action(code,offset,p.bytes(size)));
            if(SwfActions.name(code).startsWith("Unclassified"))
                issue(tag,"UnclassifiedAction",SwfActions.name(code)+" at "+offset+"; raw operation retained, not executed");
        }
        if(!ended)throw new IOException("Unterminated ActionScript block at "+start);
        // EndAction is allowed padding in button blocks; zero bytes only.
        while(p.remaining()>0)if(p.u8()!=0)throw new IOException("Nonzero bytes after EndAction");
        if(!actions.isEmpty())issue(tag,"ActionScript",context+": "+actions.size()+" operations decoded; NONE executed");
        return new ActionBlock(start,context,actions);
    }
    private void button(Bits p,Tag tag,List<Command> commands)throws IOException {
        p.u8();int actionOffsetPosition=p.position(),actionOffset=p.u16();
        for(;;){
            int flags=p.u8();if(flags==0)break;
            if((flags&0xf0)!=0)throw new IOException("Unexpected SWF4 button flags");
            p.u16();p.u16();matrix(p);cxform(p,true);
        }
        if(actionOffset==0)return;
        if(p.position()!=actionOffsetPosition+actionOffset)throw new IOException("Button action offset mismatch");
        int n=0;
        while(p.remaining()>0){
            int start=p.position(),size=p.u16(),condition=p.u16();
            int count=size==0?p.remaining():start+size-p.position();
            if(count<0)throw new IOException("Invalid button conditional action size");
            commands.add(actions(p.slice(count),tag,"button condition 0x"+Integer.toHexString(condition)+" block "+n++));
            if(size==0)break;
        }
    }
    private Shape shape(Bits r,int id,int code)throws IOException {
        boolean alpha=code==32;Rect bounds=rect(r);
        List<Fill> fills=new ArrayList<Fill>();List<Line> lines=new ArrayList<Line>();
        styles(r,code,alpha,fills,lines);r.align();int fillBits=r.bits(4),lineBits=r.bits(4);
        List<Edge> edges=new ArrayList<Edge>();int x=0,y=0,f0=0,f1=0,line=0,fillBase=0,lineBase=0;
        while(true){
            if(--edgeBudget<0)throw new IOException("SWF edge count limit");
            if(r.bits(1)==0){
                int flags=r.bits(5);if(flags==0)break;
                if((flags&1)!=0){int n=r.bits(5);x=r.signed(n);y=r.signed(n);}
                if((flags&2)!=0){int f=r.bits(fillBits);f0=f==0?0:fillBase+f;}
                if((flags&4)!=0){int f=r.bits(fillBits);f1=f==0?0:fillBase+f;}
                if((flags&8)!=0){int l=r.bits(lineBits);line=l==0?0:lineBase+l;}
                if(f0>fills.size()||f1>fills.size()||line>lines.size())throw new IOException("Shape style index out of bounds");
                if((flags&16)!=0){
                    if(code==2)throw new IOException("StateNewStyles in DefineShape1");
                    r.align();fillBase=fills.size();lineBase=lines.size();styles(r,code,alpha,fills,lines);
                    r.align();fillBits=r.bits(4);lineBits=r.bits(4);
                }
            }else{
                boolean straight=r.bits(1)!=0;int n=r.bits(4)+2,nx=x,ny=y,cx=x,cy=y;
                if(straight){
                    if(r.bits(1)!=0){nx+=r.signed(n);ny+=r.signed(n);}
                    else if(r.bits(1)!=0)ny+=r.signed(n);else nx+=r.signed(n);
                }else{cx+=r.signed(n);cy+=r.signed(n);nx=cx+r.signed(n);ny=cy+r.signed(n);}
                edges.add(new Edge(x,y,cx,cy,nx,ny,!straight,f0,f1,line));x=nx;y=ny;
            }
        }
        r.align();return new Shape(id,code,bounds,fills,lines,edges);
    }
    private void styles(Bits r,int code,boolean alpha,List<Fill> fills,List<Line> lines)throws IOException {
        int count=r.u8();if(count==255&&code!=2)count=r.u16();
        for(int i=0;i<count;i++){
            int type=r.u8(),color=0,bitmap=-1,spread=0,interpolation=0;
            Matrix matrix=Matrix.IDENTITY;List<Stop> stops=new ArrayList<Stop>();
            if(type==0)color=color(r,alpha);
            else if(type==16||type==18){
                matrix=matrix(r);int flags=r.u8();spread=flags>>>6;interpolation=(flags>>>4)&3;
                int n=flags&15;if(n==0)throw new IOException("Empty gradient");
                for(int j=0;j<n;j++)stops.add(new Stop(r.u8(),color(r,alpha)));
            }else if(type>=64&&type<=67){bitmap=r.u16();matrix=matrix(r);}
            else throw new UnsupportedFeature("Unsupported fill type 0x"+Integer.toHexString(type));
            fills.add(new Fill(type,color,bitmap,matrix,stops,spread,interpolation));
        }
        count=r.u8();if(count==255&&code!=2)count=r.u16();
        for(int i=0;i<count;i++)lines.add(new Line(r.u16(),color(r,alpha)));
    }
    private BitmapSymbol bitmap(Bits r,int id,int code)throws IOException {
        int format=r.u8(),width=r.u16(),height=r.u16();boolean alpha=code==36;
        if(width==0||height==0||(long)width*height>MAX_PIXELS)throw new IOException("Bitmap pixel limit");
        int palette=format==3?r.u8()+1:0,stride,expected;
        if(format==3){stride=(width+3)&~3;expected=palette*(alpha?4:3)+stride*height;}
        else if(format==4&&!alpha){stride=(width*2+3)&~3;expected=stride*height;}
        else if(format==5){stride=width*4;expected=stride*height;}
        else throw new UnsupportedFeature("Unsupported lossless bitmap format "+format+" alpha="+alpha);
        byte[] raw=inflate(r.bytes(r.remaining()),expected);int[] pixels=new int[width*height];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int a=255,red,green,blue;
            if(format==3){
                int index=raw[palette*(alpha?4:3)+y*stride+x]&255;
                if(index>=palette)throw new IOException("Bitmap palette index out of bounds");
                int p=index*(alpha?4:3);red=raw[p]&255;green=raw[p+1]&255;blue=raw[p+2]&255;
                if(alpha)a=raw[p+3]&255;
            }else if(format==4){
                int p=y*stride+x*2,value=(raw[p]&255)|((raw[p+1]&255)<<8);
                red=((value>>>10)&31)*255/31;green=((value>>>5)&31)*255/31;blue=(value&31)*255/31;
            }else{
                int p=y*stride+x*4;if(alpha)a=raw[p]&255;
                red=raw[p+1]&255;green=raw[p+2]&255;blue=raw[p+3]&255;
            }
            // Lossless2 colors are stored premultiplied; preserve transparency without dark fringes.
            if(alpha&&format==5){red=unpremultiply(red,a);green=unpremultiply(green,a);blue=unpremultiply(blue,a);}
            pixels[y*width+x]=a<<24|red<<16|green<<8|blue;
        }
        return new BitmapSymbol(id,code,width,height,format,pixels);
    }
    private static int unpremultiply(int value,int alpha){return alpha==0?0:Math.min(255,(value*255+alpha/2)/alpha);}
    private static byte[] inflate(byte[] compressed,int expected)throws IOException {
        Inflater inflater=new Inflater();inflater.setInput(compressed);byte[] result=new byte[expected];int count=0;
        try{
            while(count<expected){int n=inflater.inflate(result,count,expected-count);if(n==0)break;count+=n;}
            byte[] extra=new byte[1];int n=inflater.inflate(extra);
            if(count!=expected||n!=0||!inflater.finished()||inflater.getRemaining()!=0)
                throw new IOException("Lossless bitmap zlib size/end mismatch");
            return result;
        }catch(DataFormatException e){throw new IOException("Invalid SWF bitmap zlib",e);}finally{inflater.end();}
    }
    private static int color(Bits r,boolean alpha)throws IOException {
        int red=r.u8(),green=r.u8(),blue=r.u8(),a=alpha?r.u8():255;return a<<24|red<<16|green<<8|blue;
    }
    private static Rect rect(Bits r)throws IOException {
        r.align();int n=r.bits(5);Rect bounds=new Rect(r.signed(n),r.signed(n),r.signed(n),r.signed(n));r.align();
        if(bounds.xMax<bounds.xMin||bounds.yMax<bounds.yMin)throw new IOException("Invalid SWF RECT");return bounds;
    }
    private static Matrix matrix(Bits r)throws IOException {
        r.align();double a=1,b=0,c=0,d=1;
        if(r.bits(1)!=0){int n=r.bits(5);a=r.signed(n)/65536.0;d=r.signed(n)/65536.0;}
        if(r.bits(1)!=0){int n=r.bits(5);b=r.signed(n)/65536.0;c=r.signed(n)/65536.0;}
        int n=r.bits(5),tx=r.signed(n),ty=r.signed(n);r.align();return new Matrix(a,b,c,d,tx,ty);
    }
    private static ColorTransform cxform(Bits r,boolean alpha)throws IOException {
        r.align();boolean add=r.bits(1)!=0,mult=r.bits(1)!=0;int n=r.bits(4);
        int rm=256,gm=256,bm=256,am=256,ra=0,ga=0,ba=0,aa=0;
        if(mult){rm=r.signed(n);gm=r.signed(n);bm=r.signed(n);if(alpha)am=r.signed(n);}
        if(add){ra=r.signed(n);ga=r.signed(n);ba=r.signed(n);if(alpha)aa=r.signed(n);}
        r.align();return new ColorTransform(rm,gm,bm,am,ra,ga,ba,aa);
    }
    private static final class UnsupportedFeature extends IOException {
        UnsupportedFeature(String message){super(message);}
    }
    private static final class Bits {
        final byte[] data;final int start,end;int bit;
        Bits(byte[] data,int start,int end){this.data=data;this.start=start;this.end=end;bit=start*8;}
        int position(){return (bit+7)/8;}
        int remaining(){return end-position();}
        void align(){bit=(bit+7)&~7;}
        void skipRemaining(){bit=end*8;}
        int bits(int count)throws IOException {
            if(count<0||count>32||(long)bit+count>(long)end*8)throw new EOFException("Truncated SWF bit field at "+position());
            int result=0;for(int i=0;i<count;i++){result=result<<1|((data[bit>>>3]>>>(7-(bit&7)))&1);bit++;}return result;
        }
        int signed(int count)throws IOException {int value=bits(count);return count==0?0:count==32?value:value<<(32-count)>>(32-count);}
        int u8()throws IOException {align();return bits(8);}
        int u16()throws IOException {return u8()|u8()<<8;}
        long u32()throws IOException{return ((long)u16()|((long)u16()<<16));}
        byte[] bytes(int count)throws IOException {
            align();if(count<0||count>remaining())throw new EOFException("Truncated SWF payload at "+position());
            int pos=position();bit+=count*8;return Arrays.copyOfRange(data,pos,pos+count);
        }
        Bits slice(int count)throws IOException {
            align();if(count<0||count>remaining())throw new EOFException("Truncated SWF tag at "+position());
            int pos=position();bit+=count*8;return new Bits(data,pos,pos+count);
        }
        byte[] allBytes(){return Arrays.copyOfRange(data,start,end);}
        String string()throws IOException {
            align();int pos=position();while(u8()!=0){}return new String(data,pos,position()-pos-1,StandardCharsets.UTF_8);
        }
    }
}
