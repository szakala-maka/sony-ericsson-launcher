package dev.k770.nativeui.keypad;

public final class KeyGuardTest {
    private static int checked;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checked++;
    }
    public static void main(String[] args){
        KeyGuard g=new KeyGuard();
        g.update(true,false,0);g.update(true,false,60000);
        check(!g.locked(),"default off");
        g.update(true,true,70000);g.update(true,true,96499);
        check(!g.locked(),"before timeout");
        g.update(false,true,96500);g.update(true,true,100000);
        check(!g.locked(),"background does not count");
        g.update(true,true,126500);
        check(g.locked()&&g.notice(126500)&&!g.notice(128150),"automatic and notice timeout");
        for(int i=0;i<100;i++){
            long now=200000+i*20000L;
            g.press(false,true,now);check(g.locked(),"no star");
            g.press(true,false,now+1);
            check(g.prompt(now+1)&&g.prompt(now+3000),"prompt visible");
            g.press(false,true,now+3001);check(g.locked(),"expired prompt");
            g.press(true,false,now+3500);
            g.press(false,false,now+3600);
            g.press(false,true,now+3700);check(g.locked(),"intervening key");
            g.press(true,false,now+4000);g.interrupt();g.press(false,true,now+4100);
            check(g.locked()&&!g.prompt(now+4100),"focus loss");
            g.press(true,false,now+4500);g.restore(true);
            g.press(false,true,now+4600);check(g.locked(),"restore cancels prompt");
            g.press(true,false,now+5000);g.press(false,true,now+5500);
            check(!g.locked(),"unlock");
            g.lock(now+6000);check(g.notice(now+6000),"manual lock");
        }
        System.out.println("PASS "+checked+" foreground keypad checks");
    }
}
