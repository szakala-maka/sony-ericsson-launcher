package dev.k770.nativeui;

/** LCD motion state, sampled once per composed frame. All time values are monotonic milliseconds. */
public final class MenuMotion {
    private long now=-1, frame;
    private boolean fast;
    private long waitMillis;
    final Grid grid=new Grid(),apps=new Grid();
    final Rows list=new Rows(), panel=new Rows();

    void begin(long time){
        now=time;
        fast=false;
        // A quiet screen still samples the Android status strip once a second.
        waitMillis=1000;
        if(time>=0)frame++;
    }
    long time(){return now;}
    boolean enabled(){return now>=0;}
    boolean animating(){return fast;}
    long nextFrameDelay(boolean continuous){
        return Math.min(waitMillis,continuous?50:1000);
    }
    private void wakeAfter(long delay){waitMillis=Math.min(waitMillis,delay);}
    void reset(){frame+=2;begin(-1);}
    private static float unit(float x){return Math.max(0,Math.min(1,x));}
    private static float ease(float x){float u=1-unit(x);return 1-u*u;}
    private static float mix(float from,float to,float p){return from+(to-from)*p;}

    /** The File manager More panel grows from the bottom right. Back removes
     * it in one frame. Key input always uses the final panel coordinates. */
    final Corner more=new Corner();
    final class Corner {
        private long seen=-1,opened;
        float scale(){
            if(!enabled())return 1;
            if(seen!=frame-1)opened=now;
            seen=frame;
            long age=now-opened;
            fast|=age<172;
            return .55f+.45f*ease(age/172f);
        }
    }

    final class Grid {
        private long seen=-1,opened,changed;
        private int index=-1;
        private float startX,startY;
        float x,y,spread,alpha,focusScale,iconScale,blend;
        int previous;
        void sample(int selected){
            boolean entry=seen!=frame-1;
            seen=frame;
            int left=75*(selected%3),top=56+55*(selected/3);
            if(entry){
                opened=changed=now;
                previous=-1;index=selected;
                startX=left;startY=top;
            }else if(index!=selected){
                previous=index;index=selected;changed=now;
                startX=x;startY=y;
            }
            long age=now-opened,held=now-changed;
            float t=unit(age/340f);
            // The other cells approach their destinations rapidly, then ease out.
            spread=t==1?1:1-.32f*(1-t)*(1-t)*(1-t);
            alpha=unit(.08f+age/80f);
            float travel=ease(held/165f);
            x=mix(startX,left,travel);y=mix(startY,top,travel);
            blend=previous<0?1:unit(held/180f);
            // Periodic contraction of the corner frame and selected bitmap.
            long phase=held-(previous<0?1050:1220);
            if(phase>=0)phase%=1580;
            float pulse=phase<=0||phase>=340?0:(float)Math.pow(Math.sin(Math.PI*phase/340),2);
            focusScale=1-.33f*pulse;
            iconScale=1-.17f*pulse;
            fast|=age<340||blend<1||(phase>=-40&&phase<340);
            if(phase < -40)wakeAfter(-40-phase);
            else if(phase>=340)wakeAfter(1580-phase);
        }
    }

    public final class Rows {
        private long seen=-1,opened,changed;
        private Object group;
        private int tab,fromY,targetY,direction;
        private boolean reveal;
        public int y,slide;
        float opacity;
        // The group is the menu occurrence, or the tab container shared by siblings.
        void sample(Object owner,int tabIndex,int tabCount,int selectedY,int visible){
            boolean entry=seen!=frame-1||!owner.equals(group);
            boolean switching=!entry&&tabIndex!=tab;
            seen=frame;group=owner;
            if(entry||switching){
                opened=changed=now;
                direction=0;
                if(switching){
                    int delta=tabIndex-tab;
                    // Include direct taps across several tabs and the two D-pad wrap cases.
                    direction=delta==1-tabCount||delta>0&&delta!=tabCount-1?1:-1;
                }
                tab=tabIndex;
                targetY=fromY=selectedY;
                reveal=true;
            }else if(targetY!=selectedY){
                fromY=y;targetY=selectedY;changed=now;
                reveal=false;
            }
            float t=unit((now-changed)/190f);
            float progress=t*t*(3-2*t);
            y=Math.round(mix(fromY,targetY,progress));
            long age=now-opened;
            float offset=1-ease(age/260f);
            slide=reveal?Math.round(direction*222*offset):0;
            opacity=slide==0?1:unit(.15f+age/180f);
            fast|=(fromY!=targetY&&t<1)||(reveal&&age<(direction==0?visible*50+150:260));
        }
        private long labelStart,labelFrame=-1;
        private String label;
        private int labelIndex;
        // Hold both readable endpoints. Restart even if a scrolled list keeps the same y.
        public int pan(int index,String value,float overflow){
            if(overflow<=0||!enabled())return 0;
            if(labelFrame!=frame-1||labelIndex!=index||!value.equals(label)||changed==now){
                labelStart=now;label=value;labelIndex=index;
            }
            labelFrame=frame;
            int distance=(int)Math.ceil(overflow);
            long travel=distance*20L;
            long phase=(now-labelStart)%(1800+2*travel);
            if(phase<1000){wakeAfter(1000-phase);return 0;}
            phase-=1000;
            if(phase<travel){fast=true;return (int)(phase/20);}
            if(phase<travel+800){wakeAfter(travel+800-phase);return distance;}
            fast=true;
            return distance-(int)((phase-travel-800)/20);
        }
        public int alpha(int row){
            if(!reveal)return 255;
            float fade=direction==0?unit((now-opened-50*row+15)/155f):opacity;
            return Math.round(255*fade);
        }
        public int rise(int row){return direction==0?Math.round((255-alpha(row))*10f/255):0;}
        int dividerY(){
            long age=now-opened;
            fast|=age<425;
            return age<295?-1:213+Math.round(13*unit((age-295)/130f));
        }
        public int tabAlpha(int distance){
            if(!reveal||direction!=0||distance==0)return 255;
            // In General the first neighboring icon appears after the first several labels.
            float progress=unit((now-opened-130-50*distance)/110f);
            fast|=progress<1;
            return Math.round(255*progress);
        }
    }
}
