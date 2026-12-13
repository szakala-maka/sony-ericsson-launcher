package dev.k770.nativeui.media;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Worker-confined queue order. Explicit next escapes repeat-one; natural end honors it. */
public final class PlaybackOrder {
    public static final int REPEAT_OFF=0, REPEAT_ALL=1, REPEAT_ONE=2;
    private final Random random;
    private final List<Integer> history=new ArrayList<>(),bag=new ArrayList<>();
    private int count,index=-1,repeat;
    private boolean shuffle;
    public PlaybackOrder(){this(new Random());}
    public PlaybackOrder(Random random){this.random=random;}
    /** Bound a large library to a contiguous queue around the requested track. */
    static int queueStart(int count,int selected){
        int limit=MediaStateCodec.MAX_TRACKS;
        return Math.max(0,Math.min(count-limit,selected-limit/2));
    }
    public int current(){return index;}
    public boolean shuffle(){return shuffle;}
    public int repeat(){return repeat;}
    /** Restoring traversal settings does not select or play media. */
    public void restore(int count,int index,boolean shuffle,int repeat){
        this.shuffle=shuffle;this.repeat=repeat>=REPEAT_OFF&&repeat<=REPEAT_ONE?repeat:REPEAT_OFF;reset(count,index);
    }
    public void reset(int count,int index){
        this.count=Math.max(0,count);this.index=count==0?-1:Math.max(0,Math.min(count-1,index));history.clear();refill();
    }
    private void refill(){bag.clear();for(int i=0;i<count;i++)if(i!=index)bag.add(i);}
    public void toggleShuffle(){shuffle=!shuffle;history.clear();refill();}
    static int toggleLoop(int mode){return mode==REPEAT_OFF?REPEAT_ALL:REPEAT_OFF;}
    public void toggleLoop(){repeat=toggleLoop(repeat);}
    public void cycleRepeat(){repeat=(repeat+1)%3;}
    public int next(boolean completed){
        if(index<0)return -1;
        if(completed&&repeat==REPEAT_ONE)return index;
        int next;
        if(shuffle){
            if(bag.isEmpty()){if(repeat==REPEAT_OFF&&completed)return -1;refill();}
            next=bag.isEmpty()?index:bag.remove(random.nextInt(bag.size()));
        }else{next=index+1;if(next>=count){if(repeat==REPEAT_OFF&&completed)return -1;next=0;}}
        if(shuffle){if(history.size()>=Math.max(1,count*2))history.remove(0);history.add(index);}index=next;return index;
    }
    public int previous(){
        if(index<0)return -1;
        if(shuffle&&!history.isEmpty()){
            if(!bag.contains(index))bag.add(index);index=history.remove(history.size()-1);bag.remove(Integer.valueOf(index));
        }else if(!shuffle)index=(index+count-1)%count;
        return index;
    }
}
