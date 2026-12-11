package dev.k770.nativeui.swf;

import java.util.*;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Declarative display list only. Frame numbers are zero based; script control is never inferred. */
public final class SwfTimeline {
    private SwfTimeline(){}
    public static final class Instance {
        public final int depth,characterId,ratio,clipDepth,placedAt;
        public final Matrix matrix;
        public final ColorTransform color;
        public final String name;
        Instance(Place p,Instance previous,int frame){
            depth=p.depth;
            characterId=p.characterId>=0?p.characterId:previous.characterId;
            matrix=p.matrix!=null?p.matrix:previous!=null?previous.matrix:Matrix.IDENTITY;
            color=p.color!=null?p.color:previous!=null?previous.color:ColorTransform.IDENTITY;
            ratio=p.ratio>=0?p.ratio:previous!=null?previous.ratio:0;
            name=p.name!=null?p.name:previous!=null?previous.name:null;
            clipDepth=p.clipDepth>=0?p.clipDepth:previous!=null?previous.clipDepth:0;
            placedAt=previous==null||p.characterId>=0?frame:previous.placedAt;
        }
    }
    public static final class Snapshot {
        public final Map<Integer,Instance> displayList;
        public final int background;
        public final List<String> limitations;
        Snapshot(Map<Integer,Instance> list,int background,List<String> limitations){
            displayList=Collections.unmodifiableMap(new TreeMap<Integer,Instance>(list));
            this.background=background;this.limitations=frozen(limitations);
        }
    }
    public static Snapshot sample(Timeline timeline,int frame){
        if(frame<0||frame>=timeline.frames.size())throw new IllegalArgumentException("Frame outside original timeline: "+frame);
        Map<Integer,Instance> display=new TreeMap<Integer,Instance>();List<String> limitations=new ArrayList<String>();
        int background=0;
        for(int i=0;i<=frame;i++)for(Command command:timeline.frames.get(i).commands){
            if(command instanceof Place){
                Place p=(Place)command;Instance previous=p.move?display.get(p.depth):null;
                if(p.move&&previous==null){limitations.add("Move at empty depth "+p.depth+" frame "+i);continue;}
                if(p.characterId<0&&previous==null){limitations.add("Place without character at depth "+p.depth);continue;}
                display.put(p.depth,new Instance(p,previous,i));
            }else if(command instanceof Remove)display.remove(((Remove)command).depth);
            else if(command instanceof Background)background=((Background)command).color;
            else if(command instanceof ActionBlock){
                ActionBlock a=(ActionBlock)command;
                if(!a.actions.isEmpty())limitations.add("ActionScript not executed at "+a.offset+" ("+a.context+")");
            }
        }
        return new Snapshot(display,background,limitations);
    }
}
