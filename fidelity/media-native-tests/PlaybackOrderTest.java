package dev.k770.nativeui.media;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Host tests of queue behavior, including natural completion versus an explicit skip. */
public final class PlaybackOrderTest {
    private static int checks;
    private static void equal(int expected,int actual){checks++;if(expected!=actual)throw new AssertionError("Expected "+expected+", got "+actual);}
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Queue invariant failed");}
    public static void main(String[] args){
        equal(0,PlaybackOrder.queueStart(2000,1999));
        equal(1,PlaybackOrder.queueStart(2001,2000));
        equal(0,PlaybackOrder.queueStart(30000,0));
        equal(14000,PlaybackOrder.queueStart(30000,15000));
        equal(28000,PlaybackOrder.queueStart(30000,29999));
        PlaybackOrder order=new PlaybackOrder(new Random(770));
        order.reset(0,0);equal(-1,order.current());equal(-1,order.next(true));equal(-1,order.previous());
        order.reset(3,-100);equal(0,order.current());equal(1,order.next(true));equal(2,order.next(true));equal(-1,order.next(true));
        // Natural end retains the last item for manual replay; an explicit skip wraps.
        equal(2,order.current());equal(0,order.next(false));equal(2,order.previous());
        order.reset(3,100);equal(2,order.current());order.cycleRepeat();equal(PlaybackOrder.REPEAT_ALL,order.repeat());equal(0,order.next(true));
        order.cycleRepeat();equal(PlaybackOrder.REPEAT_ONE,order.repeat());equal(0,order.next(true));equal(1,order.next(false));
        order.toggleLoop();equal(PlaybackOrder.REPEAT_OFF,order.repeat());
        order.toggleLoop();equal(PlaybackOrder.REPEAT_ALL,order.repeat());
        order.toggleLoop();equal(PlaybackOrder.REPEAT_OFF,order.repeat());
        for(int count=1;count<=100;count++){
            PlaybackOrder shuffle=new PlaybackOrder(new Random(count));shuffle.toggleShuffle();shuffle.reset(count,0);
            Set<Integer> heard=new HashSet<>();heard.add(0);
            for(int i=1;i<count;i++){int next=shuffle.next(true);check(next>=0&&next<count);check(heard.add(next));}
            equal(count,heard.size());equal(-1,shuffle.next(true));
            if(count>1){int last=shuffle.current();int previous=shuffle.previous();check(previous!=last);check(previous>=0&&previous<count);}
        }
        order=new PlaybackOrder(new Random(10));order.toggleShuffle();order.reset(20,7);int next=order.next(false);check(next!=7);equal(7,order.previous());
        order.reset(1,0);equal(-1,order.next(true));order.cycleRepeat();equal(0,order.next(true));order.cycleRepeat();equal(0,order.next(true));
        order.toggleShuffle();check(!order.shuffle());order.reset(2,1);equal(0,order.next(false));
        System.out.println("PlaybackOrderTest passed: "+checks+" checks");
    }
}
