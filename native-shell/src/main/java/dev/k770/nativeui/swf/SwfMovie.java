package dev.k770.nativeui.swf;

import java.util.*;

/** Immutable original SWF data, in twips. This model does not execute ActionScript. */
public final class SwfMovie {
    static <T> List<T> frozen(List<T> value) {
        return Collections.unmodifiableList(new ArrayList<T>(value));
    }
    public final int version, declaredFrames;
    public final double framesPerSecond;
    public final Rect bounds;
    public final Timeline root;
    public final Map<Integer, Symbol> symbols;
    public final List<Tag> tags;
    public final List<Issue> issues;
    SwfMovie(int version, int frames, double fps, Rect bounds, Timeline root,
             Map<Integer, Symbol> symbols, List<Tag> tags, List<Issue> issues) {
        this.version=version; this.declaredFrames=frames; this.framesPerSecond=fps;
        this.bounds=bounds; this.root=root;
        this.symbols=Collections.unmodifiableMap(new LinkedHashMap<Integer, Symbol>(symbols));
        this.tags=frozen(tags); this.issues=frozen(issues);
    }
    public boolean hasActions() {
        for(Tag t:tags) if(t.code==12) return true;
        for(Issue i:issues) if(i.feature.equals("ActionScript")) return true;
        return false;
    }
    public static final class Rect {
        public final int xMin,xMax,yMin,yMax;
        Rect(int a,int b,int c,int d){xMin=a;xMax=b;yMin=c;yMax=d;}
        public float widthPixels(){return (xMax-xMin)/20f;}
        public float heightPixels(){return (yMax-yMin)/20f;}
    }
    public static final class Matrix {
        public static final Matrix IDENTITY=new Matrix(1,0,0,1,0,0);
        public final double a,b,c,d,tx,ty;
        Matrix(double a,double b,double c,double d,double tx,double ty){
            this.a=a;this.b=b;this.c=c;this.d=d;this.tx=tx;this.ty=ty;
        }
    }
    public static final class ColorTransform {
        public static final ColorTransform IDENTITY=new ColorTransform(256,256,256,256,0,0,0,0);
        public final int rm,gm,bm,am,ra,ga,ba,aa;
        ColorTransform(int rm,int gm,int bm,int am,int ra,int ga,int ba,int aa){
            this.rm=rm;this.gm=gm;this.bm=bm;this.am=am;
            this.ra=ra;this.ga=ga;this.ba=ba;this.aa=aa;
        }
        private static int clamp(int x){return Math.max(0,Math.min(255,x));}
        public int apply(int argb){
            return clamp(((argb>>>24)*am)/256+aa)<<24 |
                clamp(((argb>>>16&255)*rm)/256+ra)<<16 |
                clamp(((argb>>>8&255)*gm)/256+ga)<<8 | clamp(((argb&255)*bm)/256+ba);
        }
    }
    public static final class Issue {
        public final String feature,detail;
        public final int offset,tagCode,timelineId,frame;
        Issue(String feature,String detail,int offset,int code,int timeline,int frame){
            this.feature=feature;this.detail=detail;this.offset=offset;tagCode=code;
            timelineId=timeline;this.frame=frame;
        }
        @Override public String toString(){return feature+" at "+offset+" (tag "+tagCode+
            ", timeline "+timelineId+", frame "+frame+"): "+detail;}
    }
    public static final class Tag {
        public final int code,offset,length,timelineId,frame;
        private final byte[] original;
        Tag(int code,int offset,int length,int timeline,int frame,byte[] original){
            this.code=code;this.offset=offset;this.length=length;timelineId=timeline;this.frame=frame;
            this.original=original.clone();
        }
        public byte[] payload(){return original.clone();}
    }
    public abstract static class Symbol {
        public final int id,tagCode;
        Symbol(int id,int code){this.id=id;tagCode=code;}
    }
    public static final class Shape extends Symbol {
        public final Rect bounds;
        public final List<Fill> fills;
        public final List<Line> lines;
        public final List<Edge> edges;
        Shape(int id,int code,Rect bounds,List<Fill> fills,List<Line> lines,List<Edge> edges){
            super(id,code);this.bounds=bounds;this.fills=frozen(fills);this.lines=frozen(lines);this.edges=frozen(edges);
        }
    }
    public static final class Fill {
        public final int type,color,bitmapId,spreadMode,interpolationMode;
        public final Matrix matrix;
        public final List<Stop> stops;
        Fill(int type,int color,int bitmapId,Matrix matrix,List<Stop> stops,int spread,int interpolation){
            this.type=type;this.color=color;this.bitmapId=bitmapId;this.matrix=matrix;
            this.stops=frozen(stops);spreadMode=spread;interpolationMode=interpolation;
        }
    }
    public static final class Stop {
        public final int ratio,color;
        Stop(int ratio,int color){this.ratio=ratio;this.color=color;}
    }
    public static final class Line {
        public final int width,color;
        Line(int width,int color){this.width=width;this.color=color;}
    }
    public static final class Edge {
        public final int x0,y0,cx,cy,x1,y1,fill0,fill1,line;
        public final boolean curved;
        Edge(int x0,int y0,int cx,int cy,int x1,int y1,boolean curved,int f0,int f1,int line){
            this.x0=x0;this.y0=y0;this.cx=cx;this.cy=cy;this.x1=x1;this.y1=y1;
            this.curved=curved;fill0=f0;fill1=f1;this.line=line;
        }
        public Edge reverse(){return new Edge(x1,y1,cx,cy,x0,y0,curved,fill1,fill0,line);}
    }
    /** Pixels are straight (unpremultiplied) ARGB; Android handles premultiplication. */
    public static final class BitmapSymbol extends Symbol {
        public final int width,height,format;
        private final int[] argb;
        BitmapSymbol(int id,int tag,int width,int height,int format,int[] argb){
            super(id,tag);this.width=width;this.height=height;this.format=format;this.argb=argb.clone();
        }
        public int[] pixels(){return argb.clone();}
    }
    public static final class Sprite extends Symbol {
        public final Timeline timeline;
        Sprite(int id,Timeline timeline){super(id,39);this.timeline=timeline;}
    }
    public static final class UnsupportedSymbol extends Symbol {
        public final String reason;
        private final byte[] original;
        UnsupportedSymbol(int id,int code,String reason,byte[] original){
            super(id,code);this.reason=reason;this.original=original.clone();
        }
        public byte[] originalBytes(){return original.clone();}
    }
    public static final class Timeline {
        public final int id,declaredFrames;
        public final List<Frame> frames;
        public final Map<String,Integer> labels;
        Timeline(int id,int count,List<Frame> frames,Map<String,Integer> labels){
            this.id=id;declaredFrames=count;this.frames=frozen(frames);
            this.labels=Collections.unmodifiableMap(new LinkedHashMap<String,Integer>(labels));
        }
    }
    public static final class Frame {
        public final List<Command> commands;
        Frame(List<Command> commands){this.commands=frozen(commands);}
    }
    public interface Command {}
    public static final class Background implements Command {
        public final int color;
        Background(int color){this.color=color;}
    }
    public static final class Place implements Command {
        public final int depth,characterId,ratio,clipDepth;
        public final boolean move;
        public final Matrix matrix;
        public final ColorTransform color;
        public final String name;
        Place(int depth,int id,boolean move,Matrix matrix,ColorTransform color,int ratio,String name,int clipDepth){
            this.depth=depth;characterId=id;this.move=move;this.matrix=matrix;this.color=color;
            this.ratio=ratio;this.name=name;this.clipDepth=clipDepth;
        }
    }
    public static final class Remove implements Command {
        public final int depth;
        Remove(int depth){this.depth=depth;}
    }
    public static final class ActionBlock implements Command {
        public final int offset;
        public final String context;
        public final List<Action> actions;
        ActionBlock(int offset,String context,List<Action> actions){
            this.offset=offset;this.context=context;this.actions=frozen(actions);
        }
    }
    public static final class Action {
        public final int code,offset;
        private final byte[] payload;
        Action(int code,int offset,byte[] payload){this.code=code;this.offset=offset;this.payload=payload.clone();}
        public byte[] payload(){return payload.clone();}
    }
}
