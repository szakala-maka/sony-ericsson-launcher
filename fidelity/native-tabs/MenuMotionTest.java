package dev.k770.nativeui;

/** No Android dependencies. Check sampled geometry independently of the rasterizer. */
public final class MenuMotionTest {
    private static int checks;
    private static void check(boolean value,String label){
        if(!value)throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args){
        MenuMotion m=new MenuMotion();
        MenuMotion.Grid grid=m.grid;
        for(int i=0;i<12;i++){
            m.reset();m.begin(0);grid.sample(i);
            check(m.animating()&&grid.alpha<1&&grid.spread<1,"entry");
            m.begin(340);grid.sample(i);
            check(!m.animating()&&grid.alpha==1&&grid.spread==1,"settled");
            for(int j=0;j<4;j++){
                m.begin(1220+1580*j);grid.sample(i);
                check(m.animating()&&Math.round(91*grid.focusScale)==61,"pulse");
                m.begin(1400+1580*j);grid.sample(i);
                check(!m.animating()&&grid.focusScale==1,"pulse ends");
            }
            int next=(i+1)%12;
            m.begin(7000);grid.sample(next);
            check(grid.previous==i&&grid.blend==0,"switch");
            m.begin(7080);grid.sample(next);
            float mid=grid.x;
            check(mid!=75*(i%3)&&mid!=75*(next%3),"focus moves");
            m.begin(7090);grid.sample(i);
            check(grid.x==mid,"repeat");
            m.begin(7300);grid.sample(i);
            check(grid.x==75*(i%3)&&grid.y==56+55*(i/3),"refocus");
        }
        m.reset();MenuMotion.Rows r=m.list;
        m.begin(0);r.sample("Settings",0,5,97,6);
        check(r.alpha(0)>r.alpha(1)&&r.rise(1)>0&&r.tabAlpha(1)==0,"cascade");
        m.begin(160);r.sample("Settings",0,5,97,6);
        check(r.alpha(0)==255&&r.tabAlpha(1)==0,"rows precede inactive tabs");
        m.begin(240);r.sample("Settings",0,5,97,6);
        check(r.tabAlpha(1)>r.tabAlpha(2)&&r.tabAlpha(3)==0,"tab icon stagger");
        m.begin(500);r.sample("Settings",0,5,97,6);
        check(r.alpha(5)==255&&r.rise(5)==0&&!m.animating(),"rows settled");
        int time=600;
        int[][] tabs={{2,1},{1,-1},{0,-1},{4,-1},{0,1}};
        for(int[] step:tabs){
            m.begin(time);r.sample("Settings",step[0],5,97,6);
            check(r.slide==step[1]*222,"tab direction");
            m.begin(time+260);r.sample("Settings",step[0],5,97,6);
            check(r.slide==0&&r.alpha(0)==255,"tab settled");
            time+=300;
        }
        m.begin(time);r.sample("Settings",0,5,128,6);
        m.begin(time+95);r.sample("Settings",0,5,128,6);
        check(r.y>97&&r.y<128,"highlight");
        m.begin(-1);check(!m.enabled()&&!m.animating(),"settled capture");
        m.begin(time+190);r.sample("Settings",0,5,128,6);
        check(r.y==128&&!m.animating(),"capture does not interrupt motion");
        m.begin(2500);m.panel.sample("popup",0,1,86,0);
        check(m.panel.dividerY()==-1,"delayed divider");
        m.begin(2800);m.panel.sample("popup",0,1,86,0);
        check(m.panel.dividerY()==214,"divider begins");
        m.begin(2930);m.panel.sample("popup",0,1,86,0);
        check(m.panel.dividerY()==226&&!m.animating(),"divider settled");
        int[] times={0,999,1200,1400,2100,2300,2600};
        int[] offsets={0,0,10,20,20,15,0};
        for(int i=0;i<times.length;i++){
            m.begin(4000+times[i]);r.sample("Long",0,1,190,7);
            check(r.pan(6,"label",20)==offsets[i],"pan "+times[i]);
        }
        m.begin(7800);r.sample("Long",0,1,190,7);
        check(r.pan(7,"label",20)==0,"scrolled index resets hold");
        m.begin(9000);r.sample("Long",0,1,190,7);
        check(r.pan(7,"short",-1)==0&&!m.animating(),"short text does not animate");
        m.reset();m.begin(0);
        check(m.more.scale()==.55f,"More anchor");
        m.begin(47);check(Math.abs(m.more.scale()-.77f)<.03,"More grow");
        m.begin(172);check(m.more.scale()==1f&&!m.animating(),"More settled");
        m.begin(200);m.begin(250);check(m.more.scale()==.55f,"More opens again after Back");
        m.begin(-1);check(m.more.scale()==1f,"More disabled");
        System.out.println("PASS "+checks+" motion checks");
    }
}
