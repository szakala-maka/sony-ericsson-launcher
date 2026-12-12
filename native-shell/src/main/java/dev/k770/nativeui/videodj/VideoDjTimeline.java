package dev.k770.nativeui.videodj;

import java.util.*;

/** Deterministic silent native timeline. Export frame boundaries are exact rational 15 fps. */
public final class VideoDjTimeline {
    public static final int FPS=15, WIDTH=176, HEIGHT=144, MAX_CLIPS=64, MAX_SECONDS=300;
    public enum Kind { PICTURE, TEXT, VIDEO }
    public enum Background { COLOUR, PICTURE, PREVIOUS_VIDEO, NEXT_VIDEO }
    public static final class Clip {
        public final Kind kind;
        public final String source,text,backgroundPicture;
        public final int frames,foreground,colour;
        public final Background background;
        public Clip(Kind kind,String source,String text,int frames,int foreground,int colour,Background background,String picture){
            if(kind==null||background==null||frames<1||frames>MAX_SECONDS*FPS)throw new IllegalArgumentException("Invalid clip bounds");
            this.kind=kind;this.source=source==null?"":source;this.text=text==null?"":text;
            this.backgroundPicture=picture==null?"":picture;this.background=background;this.frames=frames;
            this.foreground=foreground|0xff000000;this.colour=colour|0xff000000;
            if(this.text.length()>500)throw new IllegalArgumentException("Text is too long");
            for(int i=0;i<this.text.length();i++){char ch=this.text.charAt(i);if(Character.isHighSurrogate(ch)){if(++i>=this.text.length()||!Character.isLowSurrogate(this.text.charAt(i)))throw new IllegalArgumentException("Malformed text");}else if(Character.isLowSurrogate(ch)||ch==0)throw new IllegalArgumentException("Malformed text");}
            if(kind==Kind.TEXT){if(this.text.isEmpty()||!this.source.isEmpty())throw new IllegalArgumentException("Invalid text clip");}
            else if(!validSource(this.source))throw new IllegalArgumentException("Invalid media reference");
            if(kind==Kind.PICTURE&&!this.source.endsWith(".pic")||kind==Kind.VIDEO&&!this.source.endsWith(".vid"))throw new IllegalArgumentException("Media reference type mismatch");
            if(!this.backgroundPicture.isEmpty()&&!validSource(this.backgroundPicture))throw new IllegalArgumentException("Invalid picture reference");
            if(background==Background.PICTURE&&this.backgroundPicture.isEmpty())throw new IllegalArgumentException("Missing background picture");
            if(!this.backgroundPicture.isEmpty()&&!this.backgroundPicture.endsWith(".pic"))throw new IllegalArgumentException("Invalid background picture type");
        }
        public static Clip text(String text){return new Clip(Kind.TEXT,"",text,4*FPS,0xffffffff,0xff000000,Background.COLOUR,"");}
        public static Clip picture(String source){return new Clip(Kind.PICTURE,source,"",4*FPS,0xffffffff,0xff000000,Background.COLOUR,"");}
        public static Clip video(String source,long durationUs){
            if(durationUs<1||durationUs>MAX_SECONDS*1000000L)throw new IllegalArgumentException("Video duration exceeds five minutes");
            return new Clip(Kind.VIDEO,source,"",(int)((durationUs*FPS+999999)/1000000),-1,0xff000000,Background.COLOUR,"");
        }
        public Clip duration(int seconds){if(kind==Kind.VIDEO||seconds<1||seconds>60)throw new IllegalArgumentException("Invalid still duration");return new Clip(kind,source,text,seconds*FPS,foreground,colour,background,backgroundPicture);}
        public Clip withText(String value){return new Clip(kind,source,value,frames,foreground,colour,background,backgroundPicture);}
        public Clip colours(int foreground,int colour,Background background,String picture){return new Clip(kind,source,text,frames,foreground,colour,background,picture);}
    }
    private final List<Clip> clips;
    public VideoDjTimeline(){clips=Collections.emptyList();}
    public VideoDjTimeline(List<Clip> values){
        if(values==null||values.size()>MAX_CLIPS)throw new IllegalArgumentException("Timeline is full");
        long frames=0;for(Clip c:values){if(c==null)throw new IllegalArgumentException("Missing clip");frames+=c.frames;}
        if(frames>MAX_SECONDS*FPS)throw new IllegalArgumentException("Video exceeds five minutes");
        clips=Collections.unmodifiableList(new ArrayList<>(values));
    }
    public List<Clip> clips(){return clips;}
    public int size(){return clips.size();}
    public int frames(){int total=0;for(Clip c:clips)total+=c.frames;return total;}
    public long durationUs(){return timestampUs(frames());}
    public static long timestampUs(int frame){if(frame<0)throw new IllegalArgumentException("Negative frame");return frame*1000000L/FPS;}
    public static boolean validSource(String value){return value!=null&&value.matches("[a-f0-9]{32}\\.(pic|vid)");}
    public VideoDjTimeline insert(int at,List<Clip> added){if(at<0||at>size())throw new IllegalArgumentException("Invalid insertion");List<Clip> next=new ArrayList<>(clips);next.addAll(at,added);return new VideoDjTimeline(next);}
    public VideoDjTimeline replace(int at,Clip value){List<Clip> next=new ArrayList<>(clips);next.set(at,value);return new VideoDjTimeline(next);}
    public VideoDjTimeline delete(int at){List<Clip> next=new ArrayList<>(clips);next.remove(at);return new VideoDjTimeline(next);}
    /** Destination is a gap in the original sequence; cancelling never mutates this value. */
    public VideoDjTimeline move(int from,int gap){if(from<0||from>=size()||gap<0||gap>size())throw new IllegalArgumentException("Invalid move");List<Clip> next=new ArrayList<>(clips);Clip item=next.remove(from);next.add(gap>from?gap-1:gap,item);return new VideoDjTimeline(next);}
    public int clipAt(int frame){if(frame<0||frame>=frames())throw new IllegalArgumentException("Frame outside video");for(int i=0;i<size();i++){if(frame<clips.get(i).frames)return i;frame-=clips.get(i).frames;}throw new AssertionError();}
    public int firstFrame(int clip){if(clip<0||clip>=size())throw new IllegalArgumentException("No clip");int result=0;for(int i=0;i<clip;i++)result+=clips.get(i).frames;return result;}
    public static String time(int frames){int seconds=(frames+FPS-1)/FPS;return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);}
    /** Letterbox geometry shared by preview, still images and the video encoder. */
    public static int[] fit(int width,int height,int targetWidth,int targetHeight){
        if(width<1||height<1||targetWidth<1||targetHeight<1||width>16384||height>16384)throw new IllegalArgumentException("Invalid pixel bounds");
        int w=targetWidth,h=targetHeight;
        if((long)width*targetHeight>(long)height*targetWidth)h=Math.max(1,(int)((long)height*targetWidth/width));else w=Math.max(1,(int)((long)width*targetHeight/height));
        int x=(targetWidth-w)/2,y=(targetHeight-h)/2;return new int[]{x,y,x+w,y+h};
    }
}
