package dev.k770.nativeui.swf;

import java.util.*;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Joins directed fill edges by exact twip endpoints, including disconnected contours and holes. */
public final class SwfPaths {
    private SwfPaths(){}
    public static final class Contour {
        public final List<Edge> edges;
        public final boolean closed;
        Contour(List<Edge> edges,boolean closed){this.edges=frozen(edges);this.closed=closed;}
    }
    private static long key(int x,int y){return ((long)x<<32)|(y&0xffffffffL);}
    public static List<Contour> fill(Shape shape,int style){
        if(style<1||style>shape.fills.size())throw new IllegalArgumentException("Fill style outside shape");
        List<Edge> edges=new ArrayList<Edge>();
        for(Edge e:shape.edges){
            if(e.fill0==style&&e.fill1!=style)edges.add(e);
            if(e.fill1==style&&e.fill0!=style)edges.add(e.reverse());
        }
        return join(edges);
    }
    private static List<Contour> join(List<Edge> edges){
        Map<Long,ArrayDeque<Edge>> starts=new LinkedHashMap<Long,ArrayDeque<Edge>>();
        for(Edge edge:edges){long k=key(edge.x0,edge.y0);ArrayDeque<Edge> list=starts.get(k);
            if(list==null){list=new ArrayDeque<Edge>();starts.put(k,list);}list.add(edge);}
        List<Contour> result=new ArrayList<Contour>();
        while(!starts.isEmpty()){
            List<Edge> contour=new ArrayList<Edge>();long first=starts.keySet().iterator().next(),next=first;
            boolean closed=false;
            while(true){
                ArrayDeque<Edge> queue=starts.get(next);if(queue==null)break;
                Edge edge=queue.removeFirst();if(queue.isEmpty())starts.remove(next);
                contour.add(edge);next=key(edge.x1,edge.y1);
                if(next==first){closed=true;break;}
            }
            result.add(new Contour(contour,closed));
        }
        return frozen(result);
    }
    /** Preserve stroke record order: do not join unrelated branches into an invented stroke. */
    public static List<Contour> line(Shape shape,int style){
        if(style<1||style>shape.lines.size())throw new IllegalArgumentException("Line style outside shape");
        List<Contour> result=new ArrayList<Contour>();List<Edge> current=new ArrayList<Edge>();
        Edge previous=null;
        for(Edge edge:shape.edges){
            if(edge.line!=style){if(!current.isEmpty()){result.add(contour(current));current=new ArrayList<Edge>();}previous=null;continue;}
            if(previous!=null&&(previous.x1!=edge.x0||previous.y1!=edge.y0)){
                result.add(contour(current));current=new ArrayList<Edge>();
            }
            current.add(edge);previous=edge;
        }
        if(!current.isEmpty())result.add(contour(current));return frozen(result);
    }
    private static Contour contour(List<Edge> list){Edge a=list.get(0),b=list.get(list.size()-1);
        return new Contour(list,a.x0==b.x1&&a.y0==b.y1);}
}
