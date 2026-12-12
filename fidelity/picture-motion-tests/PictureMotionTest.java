package dev.k770.nativeui.files;

public final class PictureMotionTest {
    private static int checks;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }

    public static void main(String[] args){
        Object listing=new Object();
        PictureMotion m=new PictureMotion();
        check(m.grid(listing,0,4,0)==4,"initial caption");
        check(!m.visible(4,3,119),"empty outline before first decode");
        check(m.visible(4,3,120),"selected first");
        check(!m.visible(1,0,120),"first other cell waits");
        check(m.visible(1,0,185),"reading order resumes");
        check(!m.visible(3,2,250)&&m.visible(2,1,250),"stagger");
        check(m.visible(3,2,315)&&!m.visible(5,4,315),"skip selected");
        check(m.visible(5,4,380),"after selected");
        check(m.grid(listing,0,5,400)==4,"keep old caption");
        check(m.grid(listing,0,5,447)==4,"files16 focus sample");
        check(m.grid(listing,0,5,-1)==5&&m.visible(5,4,-1),"settled comparison");
        m.viewer(-1);
        check(m.grid(listing,0,6,475)==4,"rapid second press and frozen draw");
        check(m.grid(listing,0,6,595)==6,"latest caption only");
        check(m.grid(listing,9,10,600)==10&&!m.visible(10,1,600),"next page");
        check(m.grid(new Object(),9,11,1000)==11&&!m.visible(11,2,1000),"new listing");
        m.viewer(1100);
        check(m.grid(listing,0,1,2000)==1&&!m.visible(1,0,2000),"back to grid");
        check(m.grid(listing,0,2,10)==2&&!m.visible(2,1,10),"rewound clock");
        check(PictureMotion.sizeIcon(176,144)==60415,"step 031");
        check(PictureMotion.sizeIcon(240,320)==60411,"step 032");
        check(PictureMotion.sizeIcon(320,240)==60411,"rotated dimensions");
        check(PictureMotion.sizeIcon(0,0)==60415,"unknown size");
        System.out.println("PASS "+checks+" picture motion checks");
    }
}
