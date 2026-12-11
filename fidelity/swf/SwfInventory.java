package dev.k770.nativeui.swf;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Host-only inventory/export harness. AWT is not referenced by the Android source. */
public final class SwfInventory {
    private static String quote(String text){
        StringBuilder out=new StringBuilder("\"");
        for(int i=0;i<text.length();i++){char c=text.charAt(i);
            if(c=='\"'||c=='\\')out.append('\\').append(c);else if(c<32)out.append(String.format("\\u%04x",(int)c));else out.append(c);}
        return out.append('"').toString();
    }
    private static String json(Object value){
        if(value==null)return "null";
        if(value instanceof String)return quote((String)value);
        if(value instanceof Map){StringBuilder s=new StringBuilder("{");
            for(Object entry:((Map<?,?>)value).entrySet()){Map.Entry<?,?> e=(Map.Entry<?,?>)entry;
                if(s.length()>1)s.append(',');s.append(quote(e.getKey().toString())).append(':').append(json(e.getValue()));}
            return s.append('}').toString();}
        if(value instanceof Collection){StringBuilder s=new StringBuilder("[");
            for(Object e:(Collection<?>)value){if(s.length()>1)s.append(',');s.append(json(e));}return s.append(']').toString();}
        return value.toString();
    }
    private static Map<String,Object> map(Object... pairs){Map<String,Object> m=new LinkedHashMap<String,Object>();
        for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
    static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format("%02x",b&255));return s.toString();}
    static String sha(byte[] bytes)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    static byte[] pixelBytes(int[] pixels){byte[] b=new byte[pixels.length*4];int i=0;
        for(int p:pixels){b[i++]=(byte)(p>>>24);b[i++]=(byte)(p>>>16);b[i++]=(byte)(p>>>8);b[i++]=(byte)p;}return b;}
    static List<Double> matrix(Matrix m){return Arrays.asList(m.a,m.b,m.c,m.d,m.tx,m.ty);}
    private static String pushStrings(Action action){
        if(action.code!=0x96)return "";byte[] b=action.payload();StringBuilder s=new StringBuilder();int i=0;
        while(i<b.length){int type=b[i++]&255;
            if(type==0){int start=i;while(i<b.length&&b[i]!=0)i++;
                if(s.length()>0)s.append(" | ");s.append(new String(b,start,i-start,java.nio.charset.StandardCharsets.ISO_8859_1));i++;
            }else if(type==1||type==7)i+=4;else if(type==6)i+=8;else if(type==4||type==5||type==8)i++;else if(type==9)i+=2;
            else if(type!=2&&type!=3){s.append(" [unknown Push type ").append(type).append(']');break;}
        }return s.toString();
    }
    private static Map<String,Object> timeline(Timeline t){
        List<Object> frames=new ArrayList<Object>();
        for(int i=0;i<t.frames.size();i++){
            List<Object> commands=new ArrayList<Object>();
            for(Command c:t.frames.get(i).commands){
                if(c instanceof Place){Place p=(Place)c;commands.add(map("op","place","depth",p.depth,"character",p.characterId,"move",p.move,
                    "matrix",p.matrix==null?null:matrix(p.matrix),"name",p.name,"ratio",p.ratio,"clipDepth",p.clipDepth));}
                else if(c instanceof Remove)commands.add(map("op","remove","depth",((Remove)c).depth));
                else if(c instanceof Background)commands.add(map("op","background","argb",Integer.toHexString(((Background)c).color)));
                else if(c instanceof ActionBlock){ActionBlock a=(ActionBlock)c;List<Object> operations=new ArrayList<Object>();
                    for(Action action:a.actions)operations.add(map("opcode",action.code,"name",SwfActions.name(action.code),"offset",action.offset,"payloadHex",hex(action.payload()),"pushStrings",pushStrings(action)));
                    commands.add(map("op","actions","offset",a.offset,"context",a.context,"executed",false,"operations",operations));}
            }
            SwfTimeline.Snapshot snapshot=SwfTimeline.sample(t,i);List<Object> display=new ArrayList<Object>();
            for(SwfTimeline.Instance instance:snapshot.displayList.values())display.add(map("depth",instance.depth,"character",instance.characterId,
                "name",instance.name,"placedAt",instance.placedAt,"matrix",matrix(instance.matrix)));
            frames.add(map("index",i,"commands",commands,"declarativeDisplayList",display,"limitations",snapshot.limitations));
        }
        return map("id",t.id,"declaredFrames",t.declaredFrames,"frames",frames,"labels",t.labels);
    }
    public static void main(String[] args)throws Exception {
        Path root=Paths.get(args[0]),out=Paths.get(args[1]);Files.createDirectories(out);
        List<Path> files=new ArrayList<Path>();
        try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.filter(p->p.toString().endsWith(".swf")&&!p.getFileName().toString().startsWith("._")).forEach(files::add);}
        Collections.sort(files);List<Object> movies=new ArrayList<Object>();
        for(Path file:files){
            byte[] original=Files.readAllBytes(file);SwfMovie movie=SwfParser.parse(original);
            String name=file.getFileName().toString();Path folder=out.resolve(name);Files.createDirectories(folder);
            List<Object> symbols=new ArrayList<Object>(),tags=new ArrayList<Object>(),issues=new ArrayList<Object>();
            Map<Integer,Integer> tagCounts=new TreeMap<Integer,Integer>();
            for(Tag t:movie.tags){tags.add(map("code",t.code,"offset",t.offset,"length",t.length,"timeline",t.timelineId,"frame",t.frame));
                tagCounts.put(t.code,tagCounts.getOrDefault(t.code,0)+1);}
            for(Issue i:movie.issues)issues.add(map("feature",i.feature,"detail",i.detail,"offset",i.offset,"tag",i.tagCode,"timeline",i.timelineId,"frame",i.frame));
            int edges=0,open=0;
            for(Symbol s:movie.symbols.values()){
                Map<String,Object> entry=map("id",s.id,"tag",s.tagCode,"type",s.getClass().getSimpleName());
                if(s instanceof BitmapSymbol){BitmapSymbol b=(BitmapSymbol)s;int[] pixels=b.pixels();
                    BufferedImage image=new BufferedImage(b.width,b.height,BufferedImage.TYPE_INT_ARGB);image.setRGB(0,0,b.width,b.height,pixels,0,b.width);
                    String png="bitmap-"+b.id+".png";ImageIO.write(image,"PNG",folder.resolve(png).toFile());
                    entry.putAll(map("width",b.width,"height",b.height,"format",b.format,"straightArgbSha256",sha(pixelBytes(pixels)),"png",name+"/"+png));
                }else if(s instanceof Shape){Shape shape=(Shape)s;List<Object> fills=new ArrayList<Object>(),records=new ArrayList<Object>();
                    for(int i=0;i<shape.fills.size();i++){Fill fill=shape.fills.get(i);List<Object> stops=new ArrayList<Object>();
                        for(Stop stop:fill.stops)stops.add(map("ratio",stop.ratio,"argb",Integer.toHexString(stop.color)));
                        int contours=0,unclosed=0;for(SwfPaths.Contour c:SwfPaths.fill(shape,i+1)){contours++;if(!c.closed){unclosed++;open++;}}
                        fills.add(map("type",fill.type,"argb",Integer.toHexString(fill.color),"bitmap",fill.bitmapId,"matrix",matrix(fill.matrix),"stops",stops,
                            "spread",fill.spreadMode,"interpolation",fill.interpolationMode,"contours",contours,"openContours",unclosed));}
                    for(Edge e:shape.edges)records.add(Arrays.asList(e.x0,e.y0,e.cx,e.cy,e.x1,e.y1,e.curved?1:0,e.fill0,e.fill1,e.line));
                    entry.putAll(map("bounds",Arrays.asList(shape.bounds.xMin,shape.bounds.xMax,shape.bounds.yMin,shape.bounds.yMax),
                        "fills",fills,"lineStyles",shape.lines.size(),"edgeCount",shape.edges.size(),"edgeRecords",records));edges+=shape.edges.size();
                }else if(s instanceof Sprite)entry.put("timeline",timeline(((Sprite)s).timeline));
                else entry.put("unsupportedReason",((UnsupportedSymbol)s).reason);
                symbols.add(entry);
            }
            movies.add(map("source",root.relativize(file).toString().replace('\\','/'),"sha256",sha(original),"bytes",original.length,
                "version",movie.version,"boundsTwips",Arrays.asList(movie.bounds.xMin,movie.bounds.xMax,movie.bounds.yMin,movie.bounds.yMax),
                "fps",movie.framesPerSecond,"hasActions",movie.hasActions(),"root",timeline(movie.root),"recursiveTagCounts",tagCounts,
                "tags",tags,"symbols",symbols,"issues",issues,"shapeEdges",edges,"openFillContours",open,
                "fidelityComplete",false,"reason","Actions are inventoried, not executed; native Canvas output has no original-device pixel comparison"));
            System.out.println(name+": "+movie.bounds.widthPixels()+"x"+movie.bounds.heightPixels()+", "+movie.root.frames.size()+
                " root frames, "+movie.symbols.size()+" symbols, "+edges+" edges, "+open+" open contours, "+movie.issues.size()+" explicit limitations");
        }
        Files.write(out.resolve("inventory.json"),json(map("schema",1,"reference","https://open-flash.github.io/mirrors/swf-spec-19.pdf","movies",movies)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
